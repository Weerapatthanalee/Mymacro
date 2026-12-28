package m;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.*;
import java.io.*;

public class MacroService extends AccessibilityService {
    static class Step { float x1, y1, x2, y2, x3, y3, x4, y4; long wait, dur; boolean two; }
    static class Img { int x, y, tx, ty; Bitmap b; }
    int hits = 0;
    final List<Step> steps = new ArrayList<>();
    final Handler h = new Handler(Looper.getMainLooper());
    WindowManager wm;
    View panel, layer;
    WindowManager.LayoutParams layerLp;
    Img start, stop;
    final List<Img> taps = new ArrayList<>();
    int run = 0;
    long last;

    public void onAccessibilityEvent(AccessibilityEvent e) {}
    public void onInterrupt() {}

    protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        showPanel();
        load(prefs().getInt("last", 1));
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
        add(body, "💾", this::slots);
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

    void save(int slot) {
        try (DataOutputStream o = new DataOutputStream(openFileOutput(file(slot), MODE_PRIVATE))) {
            o.writeInt(steps.size());
            for (Step t : steps) {
                o.writeFloat(t.x1); o.writeFloat(t.y1); o.writeFloat(t.x2); o.writeFloat(t.y2);
                o.writeLong(t.wait); o.writeLong(t.dur);
                o.writeBoolean(t.two);
                o.writeFloat(t.x3); o.writeFloat(t.y3); o.writeFloat(t.x4); o.writeFloat(t.y4);
            }
            writeImg(o, start);
            writeImg(o, stop);
            o.writeInt(taps.size());
            for (Img i : taps) writeImg(o, i);
            toast("บันทึกแล้ว");
        } catch (IOException e) { toast("บันทึกไม่สำเร็จ"); }
    }

    void writeImg(DataOutputStream o, Img i) throws IOException {
        o.writeBoolean(i != null);
        if (i == null) return;
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        i.b.compress(Bitmap.CompressFormat.PNG, 100, png);
        o.writeInt(i.x); o.writeInt(i.y); o.writeInt(i.tx); o.writeInt(i.ty); o.writeInt(png.size());
        png.writeTo(o);
    }

    Img readImg(DataInputStream in) throws IOException {
        if (!in.readBoolean()) return null;
        Img i = new Img();
        i.x = in.readInt(); i.y = in.readInt(); i.tx = in.readInt(); i.ty = in.readInt();
        byte[] data = new byte[in.readInt()];
        in.readFully(data);
        i.b = BitmapFactory.decodeByteArray(data, 0, data.length);
        return i;
    }

    void load(int slot) {
        try (DataInputStream in = new DataInputStream(openFileInput(file(slot)))) {
            steps.clear();
            taps.clear();
            for (int n = in.readInt(); n > 0; n--) {
                Step t = new Step();
                t.x1 = in.readFloat(); t.y1 = in.readFloat(); t.x2 = in.readFloat(); t.y2 = in.readFloat();
                t.wait = in.readLong(); t.dur = in.readLong();
                t.two = in.readBoolean();
                t.x3 = in.readFloat(); t.y3 = in.readFloat(); t.x4 = in.readFloat(); t.y4 = in.readFloat();
                steps.add(t);
            }
            start = readImg(in);
            stop = readImg(in);
            for (int n = in.readInt(); n > 0; n--) taps.add(readImg(in));
        } catch (FileNotFoundException e) {
            // ยังไม่เคยบันทึก
        } catch (IOException e) { toast("โหลดค่าเดิมไม่สำเร็จ"); }
    }

    android.content.SharedPreferences prefs() { return getSharedPreferences("slots", MODE_PRIVATE); }

    // ช่อง 1 ใช้ไฟล์เดิม
    String file(int slot) { return slot == 1 ? "macro.dat" : "macro" + slot + ".dat"; }

    void slots() {
        halt();
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int n = 1; n <= 3; n++) {
            final int slot = n;
            boolean used = getFileStreamPath(file(slot)).exists();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            EditText name = new EditText(this);
            name.setText(prefs().getString("name" + slot, ""));
            name.setHint("ช่อง " + slot + (used ? " (ชื่อแมพ)" : " (ว่าง)"));
            name.setTextColor(Color.WHITE);
            name.setHintTextColor(Color.GRAY);
            name.setSingleLine();
            name.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            row.addView(name, new LinearLayout.LayoutParams(500, -2));
            Button keep = new Button(this);
            keep.setText("เซฟ");
            boolean[] sure = {!used};
            keep.setOnClickListener(v -> {
                if (!sure[0]) { sure[0] = true; keep.setText("กดอีกทีเพื่อทับ"); return; }
                prefs().edit().putString("name" + slot, name.getText().toString()).putInt("last", slot).apply();
                save(slot);
                halt();
            });
            row.addView(keep);
            Button open = new Button(this);
            open.setText("โหลด");
            open.setEnabled(used);
            open.setOnClickListener(v -> {
                load(slot);
                prefs().edit().putInt("last", slot).apply();
                halt();
                toast("โหลดช่อง " + slot + " " + name.getText());
            });
            row.addView(open);
            list.addView(row);
        }
        Button close = new Button(this);
        close.setText("ปิด");
        close.setOnClickListener(v -> halt());
        list.addView(close, new LinearLayout.LayoutParams(-2, -2));
        cover(list, 0xEE000000);
        layerLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        wm.updateViewLayout(layer, layerLp);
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
            Rect box = new Rect();
            Paint pen = new Paint();
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(5);
            pen.setColor(Color.RED);
            View v = new View(this) {
                protected void onDraw(Canvas c) { c.drawRect(box, pen); }
            };
            int[] from = new int[2];
            v.setOnTouchListener((view, e) -> {
                int x = Math.max(0, Math.min((int) e.getRawX(), full.getWidth()));
                int y = Math.max(0, Math.min((int) e.getRawY(), full.getHeight()));
                if (e.getAction() == MotionEvent.ACTION_DOWN) { from[0] = x; from[1] = y; }
                box.set(Math.min(x, from[0]), Math.min(y, from[1]), Math.max(x, from[0]), Math.max(y, from[1]));
                view.invalidate();
                if (e.getAction() != MotionEvent.ACTION_UP) return true;
                if (box.width() < 20 || box.height() < 20) { toast("กรอบเล็กไป ลากใหม่"); return true; }
                Img i = new Img();
                i.x = box.left;
                i.y = box.top;
                i.b = Bitmap.createBitmap(full, box.left, box.top, box.width(), box.height());
                choose(i);
                return true;
            });
            cover(v, 0x22FFFF00);
            toast("ลากกรอบครอบจุดที่จะให้จำ");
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
        choice(box, "Retry", () -> {
            i.tx = i.x + i.b.getWidth() / 2;
            i.ty = i.y + i.b.getHeight() / 2;
            taps.clear();
            taps.add(i);
        });
        cover(box, 0xAA000000);
    }

    void choice(LinearLayout box, String text, Runnable save) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> {
            wm.removeView(layer);
            layer = null;
            toast("บันทึกรูป " + text);
            save.run();
        });
        box.addView(b);
    }

    void record() {
        halt();
        steps.clear();
        last = SystemClock.uptimeMillis();
        View v = new View(this);
        Step[] s = new Step[1];
        int[] id = new int[2];
        v.setOnTouchListener((view, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                s[0] = new Step();
                id[0] = e.getPointerId(0);
                s[0].x1 = e.getRawX(); s[0].y1 = e.getRawY();
                s[0].wait = e.getDownTime() - last;
                return true;
            }
            Step t = s[0];
            if (t == null) return true;
            if (action == MotionEvent.ACTION_POINTER_DOWN && !t.two) {
                int k = e.getActionIndex();
                t.two = true;
                id[1] = e.getPointerId(k);
                t.x3 = e.getRawX(k); t.y3 = e.getRawY(k);
            }
            if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP) {
                int k = e.findPointerIndex(id[0]);
                if (k >= 0 && (action == MotionEvent.ACTION_UP || e.getActionIndex() == k)) {
                    t.x2 = e.getRawX(k); t.y2 = e.getRawY(k);
                }
                int m = t.two ? e.findPointerIndex(id[1]) : -1;
                if (m >= 0 && (action == MotionEvent.ACTION_UP || e.getActionIndex() == m)) {
                    t.x4 = e.getRawX(m); t.y4 = e.getRawY(m);
                }
                // ยกนิ้วแรกของคู่ ให้จำตำแหน่งอีกนิ้วตอนนั้นด้วย
                if (action == MotionEvent.ACTION_POINTER_UP && t.two) {
                    int a0 = e.findPointerIndex(id[0]), a1 = e.findPointerIndex(id[1]);
                    if (a0 >= 0 && a1 >= 0) {
                        t.x2 = e.getRawX(a0); t.y2 = e.getRawY(a0);
                        t.x4 = e.getRawX(a1); t.y4 = e.getRawY(a1);
                    }
                }
            }
            if (action == MotionEvent.ACTION_UP) {
                t.dur = Math.max(t.two ? 300 : 50, e.getEventTime() - e.getDownTime());
                steps.add(t);
                s[0] = null;
                pass(t);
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
        GestureDescription.Builder g = new GestureDescription.Builder();
        stroke(g, s.x1, s.y1, s.x2, s.y2, s.dur);
        if (s.two) stroke(g, s.x3, s.y3, s.x4, s.y4, s.dur);
        dispatchGesture(g.build(), null, null);
    }

    void stroke(GestureDescription.Builder g, float ax, float ay, float bx, float by, long dur) {
        Path p = new Path();
        p.moveTo(Math.max(0, ax), Math.max(0, ay));
        p.lineTo(Math.max(0, bx), Math.max(0, by));
        g.addStroke(new GestureDescription.StrokeDescription(p, 0, dur));
    }

    // เทียบทุกพิกเซลทั้งสีและตัวอักษร ยอมให้ต่างได้ไม่เกิน 4%
    boolean sees(Bitmap full, Img i) {
        if (full == null) return false;
        int w = i.b.getWidth(), ht = i.b.getHeight();
        if (i.x + w > full.getWidth() || i.y + ht > full.getHeight()) return false;
        int[] now = new int[w * ht], saved = new int[w * ht];
        full.getPixels(now, 0, w, i.x, i.y, w, ht);
        i.b.getPixels(saved, 0, w, 0, 0, w, ht);
        int bad = 0, max = w * ht / 25;
        for (int k = 0; k < now.length; k++) {
            int a = now[k], b = saved[k];
            if (Math.abs(Color.red(a) - Color.red(b)) > 30
                    || Math.abs(Color.green(a) - Color.green(b)) > 30
                    || Math.abs(Color.blue(a) - Color.blue(b)) > 30) {
                if (++bad > max) return false;
            }
        }
        return true;
    }

    void play() {
        halt();
        hits = 0;
        if (start == null || steps.isEmpty()) { toast("ต้องมีรูปเริ่ม และอัดก่อน"); return; }
        toast("รอเห็นรูปเริ่ม...");
        waitStart(run);
    }

    Img found(Bitmap full) {
        for (Img i : taps) if (sees(full, i)) return i;
        return null;
    }

    // รอรูป Start ระหว่างนั้นถ้าเห็นรูป Retry ก็กดปุ่มนั้น
    void waitStart(int id) {
        if (id != run) return;
        shot(full -> {
            if (id != run) return;
            if (sees(full, start)) { hits = 0; next(id, 0); watchStop(id); return; }
            Img i = found(full);
            hits = i != null ? hits + 1 : 0;
            if (hits >= 2) {
                Step t = new Step();
                t.x1 = t.x2 = i.tx;
                t.y1 = t.y2 = i.ty;
                t.dur = 80;
                gesture(t);
            }
            h.postDelayed(() -> waitStart(id), 1500);
        });
    }

    void watchStop(int id) {
        if (id != run || (stop == null && taps.isEmpty())) return;
        h.postDelayed(() -> shot(full -> {
            if (id != run) return;
            hits = (stop != null && sees(full, stop)) || found(full) != null ? hits + 1 : 0;
            if (hits >= 2) {
                hits = 0;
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
            if (n + 1 < steps.size()) h.postDelayed(() -> next(id, n + 1), s.dur);
        }, Math.max(200, s.wait));
    }
}
