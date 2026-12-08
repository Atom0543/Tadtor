# Tadtor (ตัดต่อ)

แอปตัดต่อวิดีโอ เสียง และรูปภาพในตัวเดียว สำหรับ Windows และ Android ใช้งานง่ายสำหรับคนที่ไม่ใช่มืออาชีพ

One app for everyday video, audio and picture editing on Windows and Android.

<p>
  <img src="docs/desktop.png" alt="Tadtor บน Windows" width="68%">
  <img src="docs/phone.png" alt="Tadtor บน Android" width="24%">
</p>

## ดาวน์โหลด / Download

**[⬇ ดาวน์โหลดเวอร์ชันล่าสุด (Latest release)](https://github.com/Atom0543/Tadtor/releases/latest)**

| ระบบ | ไฟล์ | หมายเหตุ |
|---|---|---|
| Windows 10/11 (64-bit) | [Tadtor-0.2.24.msi](https://github.com/Atom0543/Tadtor/releases/download/v0.2.24/Tadtor-0.2.24.msi) | ต้องมี FFmpeg (ดูด้านล่าง) |
| Android 8.0 ขึ้นไป | [Tadtor-0.2.24.apk](https://github.com/Atom0543/Tadtor/releases/download/v0.2.24/Tadtor-0.2.24.apk) | มี FFmpeg ในตัวแล้ว |

### ติดตั้งบน Windows

1. ติดตั้ง FFmpeg: เปิด PowerShell แล้วพิมพ์ `winget install ffmpeg` (แอปจะหา FFmpeg ให้เอง หรือชี้ที่อยู่ได้ในหน้าตั้งค่า)
2. ดาวน์โหลดไฟล์ `.msi` แล้วดับเบิลคลิกเพื่อติดตั้ง

### ติดตั้งบน Android

1. ดาวน์โหลดไฟล์ `.apk` ในมือถือ แล้วแตะเพื่อติดตั้ง
2. ถ้าเครื่องถาม ให้อนุญาตการติดตั้งแอปจากแหล่งนี้ (แอปไม่ได้อยู่ใน Play Store)

## ทำอะไรได้บ้าง

- **วิดีโอ:** ตัด แบ่ง ต่อคลิป ปรับความเร็ว (รวมแบบเส้นโค้ง) เล่นย้อนกลับ แยกเสียงจากวิดีโอ ลบพื้นหลังด้วย AI ในเครื่อง ทรานซิชั่นระหว่างคลิป
- **ข้อความ ไอคอน รูปซ้อน:** ย้าย ย่อขยาย หมุน ทำคีย์เฟรม ท่าเข้า-ออก 14 แบบ ท่าวนซ้ำ 16 แบบ
- **แสงและสี:** ฟิลเตอร์สำเร็จรูป ปรับความสว่าง คอนทราสต์ ความอิ่มสี อุณหภูมิสี และอื่นๆ
- **ซับไตเติล:** พิมพ์เอง สร้างอัตโนมัติจากเสียง บันทึกเป็น SRT
- **ส่งออก:** MP4 720p ถึง 4K, 16:9 / 9:16 / 1:1
- **เสียงและรูปภาพ:** โปรเจกต์เสียงและโปรเจกต์รูปของตัวเอง เอารูปที่ทำไว้มาวางในวิดีโอได้
- **ใส่ปกเพลง:** หาปกให้ไฟล์ MP3 / M4A แล้วเขียนลงไฟล์โดยไม่ทำให้ไฟล์เสีย
- ภาษาไทยและอังกฤษ สลับได้ ย้อนกลับ/ทำซ้ำได้ทุกที่

## สร้างเอง / Build from source

ต้องใช้ JDK 17

```
./gradlew packageMsi      # Windows installer
./gradlew assembleDebug   # Android APK
```
