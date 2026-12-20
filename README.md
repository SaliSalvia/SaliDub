# SalviaDub

استودیوی حرفه‌ای ترجمه، گویندگی و صداگذاری روی ویدیو — **۱۰۰٪ آفلاین و بومی اندروید (Kotlin + Jetpack Compose)**.

## ویژگی‌های کلیدی
- **کاملاً آفلاین و بدون بک‌اند:** تمام پردازش‌ها، ذخیره‌سازی و خروجی روی خود گوشی انجام می‌شود.
- **موتور ویدیو/صوت بومی و سبک (بهینه برای Redmi Note 9S):** استفاده از `MediaExtractor` / `MediaCodec` / `MediaMuxer` با کپی بی‌افت تصویر (`-c:v copy`) و پردازش قطعه‌ای (Chunk-Based) برای مصرف رم حداقلی.
- **ضبط حرفه‌ای با Pause/Resume و بازیابی پس از خرابی (Crash Recovery):** ذخیرهٔ پیوستهٔ chunkهای صوتی روی حافظه + چک‌پوینت هر ۲.۵ ثانیه در Room (و هنگام Pause).
- **دو نوار موج هم‌تراز:** نمایش هم‌زمان امواج اصلی ویدیو (فیروزه‌ای) و امواج زندهٔ میکروفون (مرجانی) با پخش بی‌صدا برای لب‌خوانی دقیق.
- **زنجیرهٔ ووکال استودیویی آفلاین:** پروفایل نویز + Noise-Gate، فیلتر High-Pass (~85Hz)، De-Esser (~6.2kHz)، کمپرسور ووکال (۳.۵:۱) و Presence EQ با پیش‌نمایش «قبل / بعد».
- **میکس چندلایه و مسترینگ استاندارد:** اسلایدر ولوم مستقل ۰–۱۵۰٪، نرمال‌سازی EBU R128 / ITU-R BS.1770 (پیش‌فرض `-14 LUFS`) و لیمیتر پیک واقعی (`-1 dBTP`).
- **رابط کاربری فارسی راست‌به‌چپ (RTL)** با فونت محلی `Vazirmatn` و `JetBrains Mono`.
- **بستهٔ اختیاری DeepFilterNet** در تنظیمات (قابل دانلود/ویرایش URL یا حذف، بدون نیاز به اینترنت برای عملکرد پایه).

## بیلد خودکار APK با GitHub Actions
پس از Push کردن پروژه به شاخهٔ `main` (یا `master`)، فایل `.github/workflows/build-android.yml` به‌صورت خودکار:
1. JDK 21 و Android SDK را آماده می‌کند.
2. `debug.keystore` را از `debug.keystore.base64` می‌سازد (در صورت نبود، یک keystore استاندارد می‌سازد).
3. تست‌های واحد (`:app:testDebugUnitTest`) را اجرا می‌کند.
4. APK نهایی (`:app:assembleDebug`) را می‌سازد و در بخش **Artifacts** با نام `SalviaDub-debug-apk` آپلود می‌کند.

## بیلد محلی
```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
خروجی در مسیر `app/build/outputs/apk/debug/app-debug.apk` ساخته می‌شود.
