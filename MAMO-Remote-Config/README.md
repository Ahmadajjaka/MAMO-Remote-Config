# MAMO-Remote-Config (GitHub Pages)

مستودع الإعدادات والموارد العامة عن بُعد لتطبيق **متجر خردوات المامو — إدارة أحمد نوار المامو**.

## البنية المطلوبة
- `config.json`: ملف الإعدادات المعتمد للتطبيق (`config_version`, `theme`, `branding`, `occasion`, `announcements`, `sections`, `ui`).
- `assets/logo/`: شعار المتجر (PNG/JPG/WEBP).
- `assets/themes/`: صور وأصول الثيمات الموسمية (رمضان / العيد).
- `assets/banners/`: صور البانرات والترحيب.
- `assets/images/`: الصور الترويجية العامة.

## خطوات النشر المجاني عبر GitHub Pages
1. أنشئ مستودعاً عاماً باسم `MAMO-Remote-Config` على GitHub وارفع محتويات هذا المجلد إليه.
2. من إعدادات المستودع `Settings -> Pages` فعّل النشر من الفرع `main` والمجلد `/ (root)`.
3. سيكون رابط الإعدادات المباشر:
   `https://<github-username>.github.io/MAMO-Remote-Config/config.json`
4. ضع الرابط في `BuildConfig.REMOTE_CONFIG_URL` أو حدّثه مباشرة من شاشة **إعدادات الإدارة** داخل التطبيق.

## مثال تفعيل ثيم رمضان
غيّر في `config.json`:
- ارفع قيمة `config_version` (مثلاً من `2` إلى `3`).
- عيّن `"theme": { "mode": "ramadan", "primary_hex": "#0D4A3A", "secondary_hex": "#D4AF37", "accent_hex": "#D4AF37" }`.
- فعّل `"occasion": { "enabled": true, "title": "رمضان كريم", "message": "كل عام وأنتم بخير — متجر خردوات المامو", "badge_text": "ثيم رمضان" }`.

## قيود الأمان الإلزامية
- لا ترفع أي بيانات عملاء أو فواتير أو أسرار إلى هذا المستودع العام.
- استخدم روابط HTTPS فقط ضمن نطاق `github.io` أو `raw.githubusercontent.com`.
- لا ترفع أي ملفات تنفيذية (`.dex`, `.jar`, `.apk`, `.so`, `.js`).
