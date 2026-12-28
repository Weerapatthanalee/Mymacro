# MyMacro
แอปมาโครสำหรับ Android 11 ขึ้นไป

## สร้าง APK
1. อัปโหลด MacroService.java, AndroidManifest.xml, service.xml, build.gradle, settings.gradle และ README.md ไว้หน้าแรกของ repository
2. Add file > Create new file ตั้งชื่อ `.github/workflows/build.yml` แล้ววางเนื้อหาจาก build.yml
3. แท็บ Actions รอจนเป็นเครื่องหมายถูก แล้วโหลด apk และแตก zip

## เปิดใช้
ติดตั้ง แล้วไปที่ ตั้งค่า > การช่วยการเข้าถึง > MyMacro (ไม่มีไอคอนแอป)
ถ้าเปิดไม่ได้: ข้อมูลแอป > ⋮ > อนุญาตการตั้งค่าที่ถูกจำกัด

## ปุ่ม
- – / ≡ ย่อ/ขยาย
- \+ แคปจอ เลือก Start, End หรือ Retry (เห็นแล้วหยุดมาโครและกดปุ่มนั้นจนเจอ Start)
- ● อัด / ■ หยุดอัด
- ▶ เปิด auto
- ✕ ปิด auto
- 💾 เมนู 3 ช่อง ตั้งชื่อ เซฟ และโหลด

หมายเหตุ: กด 💾 เพื่อเก็บค่าไว้ การลบแอปจะลบค่าที่บันทึกด้วย
