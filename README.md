# رسالة · Risala

تطبيق رسائل نصية لأندرويد: مرتب، سريع، ولا يملك إذن الإنترنت أصلًا.

## المزايا

- **كل رسائلك في مكان واحد**: الصفحة الأولى فيها كل شيء، الأحدث فوق. وبعدها الرموز لحالها، والشركات مجمّعة (بنوك، توصيل، جهات حكومية، فواتير واتصالات)، والإعلانات. الترتيب يتم داخل الهاتف وقت وصول الرسالة، والمحادثات مع الأشخاص بضغطة من التصفية.
- **حذف تلقائي (اختياري)**: رموز التحقق بعد ٢٤ ساعة، والإعلانات بعد ٧ أيام، أو المدة التي تختارها. مطفأ من الأساس، وتختاره أنت في أول تشغيل أو من الإعدادات. يشمل ما يصل بعد تشغيله فقط، ولا يحذف إلا ما كان واضحًا، ولا يمس ما ميّزته بنجمة.
- **تنظيف القديم**: تُجمع الرموز أو الإعلانات القديمة في قائمة واحدة محددة كلها، تستثني منها ما تريد وتحذف الباقي.
- **بحث** في كل الرسائل باسم أو كلمة أو رقم أو تاريخ أو نوع، ويفهم اختلاف كتابة الهمزات والتشكيل. وبحث داخل المحادثة نفسها.
- **رسالة جديدة** بنفس شكل صفحة الإضافة في تطبيق أهلّة، مع اختيار الشريحة باسم الشركة، والإرسال لاحقًا بالتاريخ الهجري أو الميلادي. الرسالة المنتظرة تظهر أعلى المحادثات، وتستطيع إرسالها الآن أو إلغاءها.
- **التاريخ كما تحب**: هجري، أو ميلادي، أو الاثنان معًا، في القائمة وداخل المحادثات.
- **تنبيه من الاحتيال**: الرسالة المشبوهة تصل بلا رابط يُفتح بلمسة، مع سبب التنبيه.
- **المحادثات الخاصة** (اختيارية ومطفأة): تُشفّر داخل الهاتف وتُفتح بالبصمة. الشرح وطريقة التفعيل في الدليل داخل التطبيق. التشفير يحمي ما هو محفوظ في الهاتف، أما الرسالة النصية نفسها فتمر بشبكة شركة الاتصالات بلا تشفير.
- **رسائل الصور (MMS)**: إرسال صورة مع نص، واستقبال الصور والفيديو والصوت والملفات، وحفظ الصورة في الاستوديو.
- **نسخة احتياطية** للنصوص في ملف واحد مقفل بكلمة مرور.
- عربي وإنجليزي، فاتح وداكن، ومن الهاتف الصغير إلى القابل للطي والتابلت: عمودان على الشاشة الكبيرة، ولا شيء فوق المفصل، ولا يضيع ما كتبته عند فتح الجهاز أو ثنيه.

## In English

An Android text-messages app that is tidy, fast, and does not have the internet permission at all.

- Every message is on the first page, newest first; then codes alone, companies in groups (banks, deliveries, government, bills), and ads. The sorting happens on the phone. People have a filter of their own.
- Optional automatic deletion, off until you turn it on in the first run or in Settings: codes after 24 hours and ads after 7 days, or the time you choose. Only ones that arrive after you turn it on, only clear ones, and never starred ones.
- Clean-up gathers old codes or ads in one list, all selected; take out what you want to keep and delete the rest.
- Search everywhere or inside a chat. Choose the SIM by its company name. Send later by Hijri or Gregorian date; a waiting message shows above the chats and can be sent now or cancelled.
- Dates in Hijri, Gregorian or both, in the lists and inside chats.
- Suspicious messages say why and their links do not open with one tap.
- Private chats are optional and off: encrypted on the phone, opened with a fingerprint. This protects what is stored; a text message itself still crosses the carrier's network unencrypted.
- Picture messages (MMS): send a picture with text; receive pictures, video, sound and files; save a picture to the gallery.
- Password-locked backup file for texts. Arabic and English, light and dark, small phones to foldables and tablets.

## Build

```bash
gradle :app:assembleRelease
```

Every push to `main` builds the APK and publishes it under [Releases](../../releases) as `Risala.apk`. Android 8 or later.
