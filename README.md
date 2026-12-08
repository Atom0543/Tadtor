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
| Windows 10/11 (64-bit) | [Tadtor-0.2.25.exe](https://github.com/Atom0543/Tadtor/releases/download/v0.2.25/Tadtor-0.2.25.exe) | มี FFmpeg ในตัวแล้ว |
| Android 8.0 ขึ้นไป | [Tadtor-0.2.25.apk](https://github.com/Atom0543/Tadtor/releases/download/v0.2.25/Tadtor-0.2.25.apk) | มี FFmpeg ในตัวแล้ว |

### ติดตั้งบน Windows

1. ดาวน์โหลดไฟล์ `.exe` แล้วดับเบิลคลิกเพื่อติดตั้ง ไม่ต้องลงอะไรเพิ่ม FFmpeg มากับแอปแล้ว
2. ถ้า Windows ขึ้นหน้าจอสีน้ำเงิน "Windows protected your PC" ให้กด "More info" แล้ว "Run anyway" (ตัวติดตั้งยังไม่ได้เซ็นชื่อดิจิทัล)

เครื่องมือลบพื้นหลังด้วย AI ไม่ได้รวมอยู่ในตัวติดตั้ง แอปจะดาวน์โหลดโมเดล (ประมาณ 180 MB) ให้ครั้งแรกที่กด "ลบพื้นหลัง"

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
./gradlew packageExe      # Windows installer (bundles the ffmpeg.exe winget installed, or -PffmpegExe=path)
./gradlew assembleDebug   # Android APK
```
