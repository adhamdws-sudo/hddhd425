# Video Plus – فيديو بلس

تطبيق أندرويد لمشاركة ومشاهدة الفيديوهات الطويلة والقصيرة (Shorts) عبر السحابة، مبني بلغة **Kotlin** وواجهة **Jetpack Compose (Material 3)** مع دعم كامل للغة العربية (RTL) والإنجليزية (LTR)، والوضع الليلي/النهاري، ومشغل **Media3 ExoPlayer** مع التحكم بدقة التشغيل وتوفير البيانات، وتسجيل الفيديو عبر **CameraX**، وإشعارات **FCM** بنغمة وأيقونة مخصصة.

## معرفات المشروع
- **Application ID:** `com.aistudio.videoplus.adhmxk`
- **Namespace:** `com.example`
- **Firebase Project ID:** `gen-lang-client-0247376986`
- **Firestore Database ID:** `ai-studio-android-videoplu-55242e8a-262d-498a-ad56-5de918ffecc0`
- 

## المميزات الأساسية. 
- **النشر السحابي للجميع (عام / غير مدرج / خاص):**
  - نشر مجاني 100% عبر **رابط سحابي مباشر (HTTPS)** يُحفظ في Cloud Firestore ليظهر فوراً لجميع المستخدمين (`publishCloudUrlVideo`).
  - أو رفع مباشر من الهاتف/الكاميرا عبر Firebase Storage (`uploadAndPublishVideo`).
  - حفظ تلقائي للمسودات واختيار الدقة (`1080p`, `480p`, `360p`, `Data Saver`).
- **تجربة المشاهدة:** الرئيسية، Shorts عمودية، البحث والتصنيفات، التعليقات، الإعجابات، الاشتراكات، والمكتبة (المحفوظات وسجل المشاهدة).
- **نظام الأرباح والمحفظة:** نقاط ومكافآت للمشاهدين وصنّاع المحتوى مع لوحة تحكم للإدارة وتوزيع النسب وطلبات السحب.
- **الإشعارات والأذونات:** قناة إشعارات مخصصة مع أيقونة التطبيق (`ic_stat_video_plus`) ونغمة تنبيه خاصة (`video_plus_notify.wav`) وإدارة أذونات الكاميرا والميكروفون والموقع والإشعارات.

## إعداد Firebase
1. **Cloud Firestore & Google Sign-In:**
   - قاعدة البيانات مهيأة في `app/google-services.json` و`app/src/main/res/values/firebase_applet_config.xml`.
   - قواعد الأمان في `firestore.rules` (تتطلب إضافة بصمة **SHA-1** و**SHA-256** لشهادة توقيع الـ APK في Firebase Console ليعمل تسجيل الدخول بحساب Google).
2. **Firebase Storage (اختياري للرفع المباشر من الهاتف):**
   - افتح **Storage -> Get started** في Firebase Console لمشروع `gen-lang-client-0247376986`.
   - الصق محتوى ملف `storage.rules` في تبويب **Rules** واضغط **Publish**.
3. **Cloud Functions (اختياري لإشعارات المشتركين):**
   - داخل مجلد `functions/`:
     ```bash
     npm install
     firebase deploy --only functions
     ```

## بناء وتحويل المشروع إلى APK
1. **من Google AI Studio:**
   - من قائمة الإعدادات في الأعلى اختر **Generate APK** (أو **AAB**).
2. **عبر GitHub Actions (تلقائياً):**
   - عند رفع المشروع إلى GitHub على فرع `main` أو `master` يعمل ملف `.github/workflows/build-apk.yml` تلقائياً وينتج ملف `Video-Plus-debug-apk` داخل تبويب **Actions -> Artifacts**.
3. **عبر Gradle / Android Studio:**
   - لبناء نسخة Debug:
     ```bash
     gradle :app:assembleDebug
     ```
     مسار الناتج: `app/build/outputs/apk/debug/app-debug.apk`.
   - لبناء نسخة Release موقعة (بعد ضبط `KEYSTORE_PATH` و`STORE_PASSWORD` و`KEY_PASSWORD`):
     ```bash
     gradle :app:assembleRelease
     ```

## صلاحيات المسؤول (Admin)
- تدار صلاحيات لوحة الإدارة على الخادم عبر `firestore.rules` للحساب الموثّق `adhamdws@gmail.com` أو لأي معرف مستخدم مضاف في مجموعة `/admins/{uid}`.
