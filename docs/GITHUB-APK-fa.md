# ساخت APK آپدیت‌بان با GitHub Actions

Android Studio برای ساخت این نسخه لازم نیست. workflow دستی **Build ReleaseWatch APK** در شاخهٔ پیش‌فرض main قرار می‌گیرد و برای ساخت عین سورس بررسی‌شده، commit پیش‌انتشار ۱٫۰ را با شناسهٔ ثابت می‌خواند.

- بخش **Actions → Build ReleaseWatch APK → Run workflow**: اگر `signed_release` خاموش باشد، Artifacts فقط **CI-TEST** دارد. این APK با شناسهٔ جدا و کلید موقتِ همان اجراست؛ برای انتشار عمومی یا ارتقای نصب‌های قبلی استفاده نشود.
- برای ساخت نسخهٔ **رسمی** ابتدا یک بار روی یک سیستم مطمئن که **JDK** دارد (نه لزوماً Android Studio) با `keytool` کلید اختصاصی بساز؛ اگر از قبل کلید رسمی همین شناسه را داری، کلید جدید نساز.

## فقط اولین بار؛ روی سیستم خودت

```powershell
keytool -genkeypair -keystore "$HOME\releasewatch-release.jks" -storetype PKCS12 -alias releasewatch -keyalg RSA -keysize 2048 -validity 10000
keytool -list -v -keystore "$HOME\releasewatch-release.jks" -alias releasewatch
```

این دو دستور رمز را تعاملی می‌پرسند. برای PKCS12 معمولاً همان رمز مخزن، رمز کلید هم هست. فایل را بیرون پروژه نگه دار و از آن یک نسخهٔ پشتیبان رمزگذاری‌شده داشته باش. اثرانگشت عمومی SHA-256 در خروجی دستور دوم است؛ آن را با هش خود فایل یا SHA-1 اشتباه نگیر.

در GitHub، **Settings → Environments → New environment** با نام `release-signing` بساز. در **Deployment branches and tags** فقط شاخهٔ `main` را مجاز کن. در خود همان محیط این موارد را تنظیم کن:

- Secret ‌`RELEASEWATCH_KEYSTORE_B64`: Base64 فایل کلید. Base64 رمزنگاری نیست؛ مثل خود کلید محرمانه است. فقط مستقیماً در GitHub Secret قرارش بده، نه چت یا سورس. در PowerShell می‌توانی مستقیم به Clipboard بفرستی: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\releasewatch-release.jks")) | Set-Clipboard`. بعد از ثبت، Clipboard را پاک کن؛ روی دستگاه عمومی یا با Clipboard همگام‌شده این کار را انجام نده.
- Secret ‌`RELEASEWATCH_KEY_ALIAS`: `releasewatch`
- Secret ‌`RELEASEWATCH_STOREPASS`: رمز مخزن
- Secret ‌`RELEASEWATCH_KEYPASS`: رمز کلید
- Variable ‌`RELEASEWATCH_CERT_SHA256`: اثرانگشت عمومی گواهی، با یا بدون دونقطه.

دوباره Run workflow را بزن و این بار `signed_release` را روشن کن. خروجی در **Artifacts** است، نه Releases. پس از تست فایل امضاشده روی گوشی، APK و `SHA256SUMS.txt` را می‌توانیم جداگانه در GitHub Releases منتشر کنیم. Play Protect را خاموش نکن.

ریپوهای عمومی: فقط افراد مورد اعتماد باید بتوانند فایل‌های workflow را تغییر دهند. این workflow خودکار انتشار نمی‌دهد و دسترسی نوشتن توکن GitHub ندارد. کلید یا رمز را در چت نفرست.
