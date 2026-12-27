package m;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.*;

public class MacroService extends AccessibilityService {
    static class Step { float x1, y1, x2, y2; long wait, dur; }
    static class Img { int x, y; Bitmap b; }
    final List<Step> steps = new ArrayList<>();
    final Handler h = new Handler(Looper.getMainLooper());
    WindowManager wm;
    View panel, layer;
    WindowManager.LayoutParams layerLp;
    Img start, stop;
    int run = 0;
    long last;

    public void onAccessibilityEvent(AccessibilityEvent e) {}
    public void onInterrupt() {}

    protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        showPanel();
    }

    WindowManager.LayoutParams lp(int w, int ht) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, ht,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = 3;
        return p;
    }

    Button rec;
    boolean recording = false;

    void showPanel() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        Button[] fold = new Button[1];
        fold[0] = add(root, "–", () -> {
            boolean open = body.getVisibility() == View.VISIBLE;
            body.setVisibility(open ? View.GONE : View.VISIBLE);
            fold[0].setText(open ? "≡" : "–");
        });
        add(body, "+", this::pick);
        rec = add(body, "●", () -> {
            if (recording) halt();
            else { record(); recording = true; rec.setText("■"); }
        });
        add(body, "▶", this::play);
        add(body, "✕", this::halt);
        root.addView(body);
        panel = root;
        wm.addView(panel, lp(-2, -2));
    }

    Button add(LinearLayout l, String text, Runnable r) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(20);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(0xCC333333);
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
        b.setOnClickListener(v -> r.run());
        l.addView(b, new LinearLayout.LayoutParams(130, 130));
        return b;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    void halt() {
        run++;
        recording = false;
        if (rec != null) rec.setText("●");
        if (layer != null) { wm.removeView(layer); layer = null; }
        toast("หยุดแล้ว");
    }

    void cover(View v, int color) {
        layer = v;
        v.setBackgroundColor(color);
        layerLp = lp(-1, -1);
        wm.addView(layer, layerLp);
        wm.removeView(panel);
        wm.addView(panel, lp(-2, -2));
    }

    interface Shot { void got(Bitmap b); }

    void shot(Shot s) {
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            public void onSuccess(ScreenshotResult r) {
                Bitmap hw = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                s.got(hw.copy(Bitmap.Config.ARGB_8888, false));
                r.getHardwareBuffer().close();
            }
            public void onFailure(int code) { s.got(null); }
        });
    }

    void pick() {
        halt();
        panel.setVisibility(View.INVISIBLE);
        h.postDelayed(() -> shot(full -> {
            panel.setVisibility(View.VISIBLE);
            if (full == null) { toast("แคปจอไม่ได้ ลองใหม่"); return; }
            View v = new View(this);
            v.setOnTouchListener((view, e) -> {
                if (e.getAction() != MotionEvent.ACTION_UP) return true;
                Img i = new Img();
                i.x = Math.max(0, Math.min((int) e.getRawX() - 60, full.getWidth() - 120));
                i.y = Math.max(0, Math.min((int) e.getRawY() - 60, full.getHeight() - 120));
                i.b = Bitmap.createBitmap(full, i.x, i.y, 120, 120);
                choose(i);
                return true;
            });
            cover(v, 0x22FFFF00);
            toast("แตะตรงจุดที่จะให้จำ");
        }), 300);
    }

    void choose(Img i) {
        wm.removeView(layer);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        ImageView pic = new ImageView(this);
        pic.setImageBitmap(i.b);
        box.addView(pic, new LinearLayout.LayoutParams(240, 240));
        choice(box, "Start", () -> start = i);
        choice(box, "End", () -> stop = i);
        cover(box, 0xAA000000);
    }

    void choice(LinearLayout box, String text, Runnable save) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> {
            save.run();
            wm.removeView(layer);
            layer = null;
            toast("บันทึกรูป " + text);
        });
        box.addView(b);
    }

    void record() {
        halt();
        steps.clear();
        last = SystemClock.uptimeMillis();
        View v = new View(this);
        Step[] s = new Step[1];
        v.setOnTouchListener((view, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                s[0] = new Step();
                s[0].x1 = e.getRawX(); s[0].y1 = e.getRawY();
                s[0].wait = e.getDownTime() - last;
            } else if (e.getAction() == MotionEvent.ACTION_UP && s[0] != null) {
                s[0].x2 = e.getRawX(); s[0].y2 = e.getRawY();
                s[0].dur = Math.max(50, e.getEventTime() - e.getDownTime());
                steps.add(s[0]);
                pass(s[0]);
            }
            return true;
        });
        cover(v, 0x11FF0000);
        toast("กำลังอัด กด ■ เพื่อจบ");
    }

    void touchable(boolean on) {
        if (layer == null) return;
        int f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        layerLp.flags = on ? layerLp.flags & ~f : layerLp.flags | f;
        wm.updateViewLayout(layer, layerLp);
    }

    // ส่งการแตะต่อไปให้เกมระหว่างอัด
    void pass(Step s) {
        touchable(false);
        h.postDelayed(() -> {
            gesture(s);
            h.postDelayed(() -> { touchable(true); last = SystemClock.uptimeMillis(); }, s.dur + 100);
        }, 100);
    }

    void gesture(Step s) {
        Path p = new Path();
        p.moveTo(Math.max(0, s.x1), Math.max(0, s.y1));
        p.lineTo(Math.max(0, s.x2), Math.max(0, s.y2));
        dispatchGesture(new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p, 0, s.dur)).build(), null, null);
    }

    boolean sees(Bitmap full, Img i) {
        if (full == null || i.x + 120 > full.getWidth() || i.y + 120 > full.getHeight()) return false;
        long diff = 0;
        for (int x = 0; x < 120; x += 4)
            for (int y = 0; y < 120; y += 4) {
                int a = full.getPixel(i.x + x, i.y + y), b = i.b.getPixel(x, y);
                diff += Math.abs(Color.red(a) - Color.red(b))
                      + Math.abs(Color.green(a) - Color.green(b))
                      + Math.abs(Color.blue(a) - Color.blue(b));
            }
        return diff / 900 < 40;
    }

    void play() {
        halt();
        if (start == null || steps.isEmpty()) { toast("ต้องมีรูปเริ่ม และอัดก่อน"); return; }
        toast("รอเห็นรูปเริ่ม...");
        waitStart(run);
    }

    void waitStart(int id) {
        if (id != run) return;
        shot(full -> {
            if (id != run) return;
            if (sees(full, start)) { next(id, 0); watchStop(id); }
            else h.postDelayed(() -> waitStart(id), 1000);
        });
    }

    void watchStop(int id) {
        if (id != run || stop == null) return;
        h.postDelayed(() -> shot(full -> {
            if (id != run) return;
            if (sees(full, stop)) {
                run++;
                toast("จบรอบ รอรูป Start ใหม่");
                waitStart(run);
            } else watchStop(id);
        }), 1000);
    }

    void next(int id, int n) {
        Step s = steps.get(n);
        h.postDelayed(() -> {
            if (id != run) return;
            gesture(s);
            h.postDelayed(() -> next(id, (n + 1) % steps.size()), s.dur);
        }, Math.max(200, s.wait));
    }
}
