# 🎵 RJ DL v1.4 — Radio Javan Native Player & Android Auto Client

<div align="center">

![Version](https://img.shields.io/badge/Version-1.4-FF5A4E?style=for-the-badge)
![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20Auto-green?style=for-the-badge&logo=android)
![Compose](https://img.shields.io/badge/Jetpack-Compose%20M3-blue?style=for-the-badge&logo=jetpackcompose)
![Media3](https://img.shields.io/badge/AndroidX-Media3%20%2F%20ExoPlayer-purple?style=for-the-badge)
![License](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)

**کلاینت تمام‌نیتیو استریم، دانلود و پخش آفلاین رادیوجوان با طراحی Obsidian Studio و پشتیبانی کامل از اندروید اتو (Android Auto)**

</div>

---

## 🌟 ویژگی‌های نسخه ۱.۴ (What's New in v1.4)

### 🎨 ۱. بازطراحی ۰ تا ۱۰۰ با Jetpack Compose و Material 3
* **حذف کامل WebView:** مهاجرت به رابط کاربری تمام‌نیتیو با تم **Obsidian Vinyl Studio** (دارک سینمایی + حالت روشن استودیویی) و رنگ‌بندی داینامیک استخراج‌شده از کاور آهنگ.
* **فونت فارسی آفلاین (Vazirmatn):** بسته‌بندی محلی فونت وزیرمتن و Space Grotesk بدون وابستگی به CDN اینترنتی، همراه با آیکون اختصاصی Adaptive جدید.
* **چیدمان واکنش‌گرا:** پشتیبانی کامل از گوشی، تبلت و Edge-to-Edge با تغییر خودکار بین `NavigationBar` و `NavigationRail`.

### 🚗 ۲. ادغام کامل و اصلاح‌شده با Android Auto
* **رفع کامل اختلال Next/Prev:** اتصال مستقیم `MediaLibrarySession` به `ExoPlayer` برای عملکرد بی‌وقفه کلیدهای فرمان خودرو، هدفون بلوتوثی و نوتیفیکیشن.
* **درخت مروری ۵ تب در خودرو:** دسترسی مستقیم به داغ‌ترین آهنگ‌ها، جدیدترین پادکست‌ها، آرشیو شوها، **نشان‌شده‌ها** و **فایل‌های دانلودشده آفلاین**.
* **کنترل‌های اختصاصی پادکست و فوکوس صدا:** پرش `-10s` و `+30s`، تنظیم سرعت پخش (`0.75x` تا `2x`)، کاهش هوشمند صدا هنگام مسیریابی و ادامه پخش خودکار (Auto-Resume).

### 📥 ۳. پخش آفلاین واقعی و دانلود گروهی ZIP بومی
* **دیتابیس محلی Room:** ذخیره سریع نشان‌شده‌ها، پلی‌لیست‌های شخصی، تاریخچه پخش و جستجو بدون نیاز به ساخت حساب کاربری.
* **پخش آفلاین واقعی:** فایل‌های MP3 دانلودشده (`128kbps` یا `320kbps`) در `Downloads/RJ_DL` ذخیره شده و بدون مصرف اینترنت مستقیماً از حافظه دستگاه پخش می‌شوند.
* **دانلود گروهی ZIP بومی:** انتخاب چندگانه نتایج جستجو، دیسکوگرافی هنرمند یا پلی‌لیست و ذخیره مستقیم فایل فشرده ZIP در پوشه `Downloads/RJ_DL`.
* **کش صوتی واحد ۵۰۰ مگابایتی LRU:** پخش روان در تونل‌ها و نقاط کور همراه با نمایش و پاک‌سازی کش در تنظیمات.

### 🎚 ۴. امکانات حرفه‌ای صدا و پخش
* **اکولایزر و تقویت بیس بومی (`AudioEffect`):** ۵ پریست آماده (طبیعی، بیس عمیق، پاپ شفاف، حالت خودرو، وکال و پادکست) + اسلایدر Bass Boost.
* **تایمر خواب (Sleep Timer):** شمارش‌معکوس هوشمند داخل سرویس با کاهش ملایم صدا (Fade-out) پیش از توقف.
* **مدیریت صف پخش (Queue)، شافل، تکرار و متن ترانه (Lyrics):** جابه‌جایی و حذف قطعات در صف پخش، نمایش خوانای متن ترانه و اشتراک‌گذاری بومی.

---

## 📱 نصب و فعال‌سازی در Android Auto

1. فایل `.apk` نسخه **1.4** را از بخش [**Releases**](https://github.com/mostafa5804/rjdl-android/releases) دانلود و نصب کنید.
2. برای نمایش در مانیتور خودرو: در گوشی وارد **Settings > Connected devices > Android Auto** شده، ۱۰ بار روی **Version** ضربه بزنید و در **Developer settings** گزینه **Unknown sources** را فعال کنید.

---

## 📄 لایسنس (License)

این پروژه تحت مجوز **MIT License** منتشر شده است.
