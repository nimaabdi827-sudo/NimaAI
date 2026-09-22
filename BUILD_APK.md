# ساخت فایل نصب Nima AI

## روش Android Studio

1. پوشه `NimaAI` را در Android Studio باز کنید.
2. JDK 17 و Android SDK 35 را نصب/انتخاب کنید.
3. منتظر پایان Gradle Sync بمانید.
4. از منوی `Build > Build APK(s)` استفاده کنید.
5. خروجی در `app/build/outputs/apk/debug/app-debug.apk` ساخته می‌شود.

## روش ساخت خودکار

پروژه دارای گردش‌کار `.github/workflows/android-debug-apk.yml` است. پس از قرار دادن محتوای پوشه `NimaAI` در یک مخزن GitHub:

1. وارد بخش Actions شوید.
2. گردش‌کار **Build Nima AI APK** را انتخاب کنید.
3. گزینه **Run workflow** را بزنید.
4. پس از پایان، فایل `NimaAI-v0.2-debug` را از بخش Artifacts دانلود کنید.

فایل debug برای نصب آزمایشی است. برای انتشار عمومی باید نسخه release با کلید امضای اختصاصی ساخته شود؛ کلید امضا نباید در مخزن قرار بگیرد.
