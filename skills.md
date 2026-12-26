# My Phizyo - سجل المهمة (ترجمة وتصحيحات)

## تم
- values-tr: terms_ui.xml وreport_ui.xml مترجمان للتركية + مفاتيح strings_ui (desc اللغات، pal_*).
- values-fa: إنشاء terms_ui.xml وreport_ui.xml بالفارسية + تصحيح نفس مفاتيح strings_ui.
- assets/user_guide_fa.json وuser_guide_tr.json: 21 قسمًا و131 عنصرًا مطابقة لبنية user_guide.json.
- DataManager.getGeneralSafetyNote: النصوص الأربعة داخل Tr.s + ترجماتها في Tr.java.
- الجنس (ذكر/أنثى) يُعرض عبر Tr.s في PatientDetailActivity وPatientsActivity وReportPdf (مع ترجمتيهما في Tr.java).
- إزالة خيار اللغة التلقائي: LocaleManager وClinicalMasterApp وSettingsActivity وOnboardingActivity، وحذف مفتاحي ui_language_system و_desc من الأربع لغات، وتحديث نص الإعدادات في الأدلة الأربعة.
- إضافة مفاتيح التنسيق المحايدة الناقصة (fmt_join_dot، cal_month_*، pt_sched_none، sched_day_title، vs_speed_fmt) إلى en/fa/tr، ووسم app_name وai_assistant_name بـ translatable=false.

## فحص التطابق
- كل مفاتيح values موجودة في en/fa/tr، وعدد %s و%d و%1$s يطابق الأصل.

## ملاحظات للمتابعة
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug للتأكد.
- القيمة الافتراضية للغة عند أول تشغيل: لغة الجهاز إن كانت مدعومة وإلا الإنجليزية، دون خيار ظاهر.

## تحديث: القائمة والأيقونات
- MainActivity.showAddChooser: خيار ثالث لإضافة مريض (ic_user_plus جديدة) + ترجمته في Tr.java.
- أيقونات drawable/ic_*: نمط duotone عصري (خط 1.75 + تعبئة شفافة 20%) للأيقونات الرئيسية (sliders, folder, users, calendar, clipboard, pdf, search, lock, shield, bell, book, bookmark, bulb, cloud, edit, trash, globe, help, info, alert, ban, message) وتحويل الباقي المغلق تلقائيًا.

## تحديث: قارئ PDF (تحديد النص والترجمة)
- حذف القراءة بصوت عالٍ بالكامل وتنظيف PdfViewerActivity وPdfPagesView.
- تحديد النص بالضغط المطول (مقبضان، اتجاه RTL، تمديد بالسحب) وشريط إجراءات عائم: نسخ، ترجمة، بحث.
- PdfTranslator وPdfSelectionUi وتخطيطات جديدة وملف pdf_selection.xml بأربع لغات وإذن INTERNET.
- تحديث نصوص الخصوصية وعن التطبيق والترحيب وأقسام الدليل 0 و11 و16 بأربع لغات.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: قارئ PDF (القسم 1 من 2)
- PdfViewerActivity: إعادة كتابة بلا تعليقات ولا نصوص عربية؛ كل نصوص Tr.s صارت موارد pdfv_* (ar/en/fa/tr) في pdf_viewer.xml.
- الدوران، التقليب الأفقي، العرض المزدوج (smallestScreenWidthDp ≥ 600)، القص التلقائي (contentBounds على 8 صفحات مصغّرة)؛ الدوران والقص لكل مستند في prefs pdf_reader.
- الروابط (PdfStructure على executor منفصل): داخلي ينتقل للصفحة، خارجي بتأكيد وhttp/https/mailto فقط.
- الفهرس والمصغّرات (PdfPanels، من القائمة ومن نقر nav_label)، طباعة/مشاركة مدى صفحات، معلومات المستند، الملفات الأخيرة.
- أخطاء ودّية: تالف، فارغ، ضخم (>250MB)، OutOfMemoryError (تحميل، رسم، بحث، فهرس، تصدير)، نفاد المساحة.
- popup_pdf_more_menu.xml: صفوف جديدة + أيقونات duotone جديدة (ic_rotate, ic_paged, ic_spread, ic_crop, ic_list, ic_grid, ic_printer).
- لم يُبنَ المشروع هنا (لا Android SDK)؛ فُحصت صياغة Java وXML وتطابق strings بين اللغات الأربع، ولا أخطاء بناء ظاهرة في الكود الحالي. يلزم assembleDebug.
- إصلاح خطأ بناء CI: Intent.setClipData ترجع void فلا يصح تسلسلها مع addFlags في shareFile.

## تحديث: إصلاح الاستيراد وتنزيل نموذج OCR
- LocalFileStore.importUri: كان يعتمد على الرابط الرمزي لمسار حقيقي فقط ويفشل مع Downloads/الوسائط/Drive؛ أُضيف نسخ احتياطي عبر المحتوى (copyIn بملف .tmp ثم rename)، ودعم وحدات التخزين الخارجية في sourceFile.
- OcrModels: الإلغاء يقطع الاتصال فورًا ويحدّث الواجهة، 4 محاولات مع استئناف (اثنتان للمصدر الأصلي واثنتان لمرآة hf-mirror.com)، كشف التنزيل المبتور؛ التحقق بـ SHA-256 يبقى كما هو.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار على الجهاز.

## تحديث: الشريط العائم في الشاشة الرئيسية (القسم 1 من 2)
- MainActivity: ربط FloatingNavBar عبر BottomNavigator.attach مع تبويب Home كقاعدة (TAB_HOME=0، المرضى 1، البروتوكولات 2، البرامج 3)؛ فتح تبويب من Home يبدأ النشاط دون إنهاء الشاشة الرئيسية فتعود بحالتها، والرجوع إلى Home من أي تبويب بـ CLEAR_TOP|SINGLE_TOP مع Motion.forward/back.
- الشارة: عدد جلسات اليوم المتبقية على تبويب المرضى، تُحدَّث في onResume لكل شاشة.
- الإخفاء مع التمرير: الشريط مربوط بـ ScrollView الرئيسية؛ شريط البحث السفلي مع زر الإضافة (bottom_dock) تابع للشريط ويختفي ويظهر معه؛ يُخفى الشريط عند تركيز حقل البحث.
- activity_main.xml: حشوة سفلية 96dp لمحتوى التمرير، وحذف شريحتي المرضى وبرامج العلاج من الوصول السريع (الإبقاء على الجدول وحالاتي والمفضلة وقارئ PDF).
- nav_max_width صار 420dp؛ إضافة ic_nav_home ومفتاح nav_tab_home بالعربية والإنجليزية والفارسية والتركية.
- حذف التعليقات من MainActivity وactivity_main.xml.
- فحص: مفاتيح values وen وfa وtr متطابقة بلا نقص ولا اختلاف في معاملات التنسيق.

## تحديث: الشريط العائم (القسم 2 من 2)
- BottomNavigator: حفظ آخر تبويب في prefs باسم nav_state (remember وlastTab)، ولا تُعاد حركة الانزلاق إلا إذا طابق التبويب المحفوظ تبويب المصدر، فلا تتكرر بعد موت العملية أو إعادة الإنشاء.
- MainActivity: تسجيل Home في onResume، وإخفاء الشريط عند ظهور لوحة المفاتيح (WindowInsetsCompat ime) وإظهاره عند إغلاقها مع إزالة التركيز من حقل البحث.
- PatientsActivity: تحديث الشارة داخل reload فتُحدَّث بعد حفظ جلسة من SchedulePanel وفي onResume؛ PatientDetailActivity تحدّثها عند الرجوع عبر onResume للشاشة الأم.
- SessionReminder.patientsToday يستثني من سُجّلت له جلسة اليوم، فالشارة تمثل الجلسات المتبقية فقط.
- الفحص: توازن الأقواس في الملفات المعدلة، تحليل XML سليم، مفاتيح الأربع لغات متطابقة، ولا بقايا لـ btn_patients أو btn_treatment_programs.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار الدوران والتابلت على جهاز.

## تحديث: مراجعة الشريط العائم والشاشة الرئيسية
- مراجعة المتطلبات الثمانية على المشروع: الشريط مربوط بـ MainActivity عبر BottomNavigator (حواف آمنة، أقصى عرض 420dp ومتوسّط، RTL، تابلت)، تبويبات المرضى والبروتوكولات وبرامج العلاج بانتقالات Motion، شارة جلسات اليوم المتبقية تُحدَّث في onResume وبعد تغيّر الجلسات، إخفاء/إظهار مع التمرير مع bottom_dock وزر الإضافة، حشوة سفلية 96dp، حذف شريحتي المرضى وبرامج العلاج، حفظ التبويب في prefs nav_state.
- حذف التعليقات من PatientsActivity وMyCasesActivity وTreatmentProgramsActivity.
- الفحص: كل مراجع R.* و@ في Java وXML موجودة، تحليل XML سليم، مفاتيح values وen وfa وtr متطابقة ومعاملات التنسيق متطابقة (opt_outcomes مصطلحات لاتينية ثابتة فلا ترجمة)، وصياغة Java سليمة بلا أخطاء نحوية.
- لم يُبنَ المشروع هنا (لا Android SDK)؛ يلزم assembleDebug واختبار الدوران والتابلت على جهاز.

## تحديث: التركيز على البحث، الأيقونات، السبلاش، شارة المدة
- MainActivity: لم يعد حقل البحث يأخذ التركيز عند الرجوع للرئيسية (جذر activity_main قابل للتركيز، clearFocus في onResume، وwindowSoftInputMode=stateAlwaysHidden|adjustResize في المانيفست).
- أيقونات: ic_settings جديدة (ترس بأسنان مدورة بأسلوب duotone) بدل ic_sliders في الشاشة الرئيسية وشاشة الملفات ومشاهد الدليل؛ ic_share وic_share_out بأسلوب الصندوق والسهم؛ ic_arrow_back شيفرون ناعم؛ ic_more_vert بنقاط أصغر مع Phizyo.OverflowButton كنمط زر القائمة في الثيمين الفاتح والداكن.
- شاشة المريض: أزرار الاتصال والرسالة وواتساب بعرض متساوٍ (weight) فلا ينقطع الأخير.
- item_session_row: شارة المدة (مثل 90 دقيقة) في سطر مستقل مع الأجرة، سطر واحد بحد أدنى للعرض، فلا تنكسر على ثلاثة أسطر ولا تتداخل مع الوقت.
- السبلاش: حذف سطر PT Slman المكرر وبقاء سطر © All rights reserved - PT Slman مرة واحدة.
- الفحص: مراجع الموارد وXML ومفاتيح اللغات الأربع وصياغة Java سليمة. لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: استعادة النسخة الاحتياطية ضمن الإعداد وتنظيف عام
- المشكلة: شاشة RestoreActivity كانت تُفتح تلقائيًا فوق الإعداد في أول تثبيت بتصميم خام.
- OnboardingActivity: حُذف الفتح التلقائي؛ خطوة استعادة PAGE_RESTORE تدخل بعد اللغة بنفس تصميم الخطوات (هالة وأيقونة وبطاقات) ولا تظهر إلا عند وجود فشل سابق (أثر انهيار في CrashHandler) أو نسخة احتياطية على الجهاز، وتُحفظ في حالة الشاشة فلا تتبدل الخطوات عند تغيير اللغة، وتُعاد بناؤها عند منح صلاحية الملفات؛ زر التالي يتابع بدون استعادة.
- RestoreKit جديد: شرط الظهور، صفوف البطاقات (السماح بالوصول، النسخ المتاحة بتاريخها، اختيار ملف)، حوار تأكيد ClaudeDialog، والاستعادة ثم إعادة التشغيل مع وسم الاستعادة وحذف أثر الانهيار.
- RestoreActivity: أعيد تصميمها (activity_restore.xml بشريط علوي وخلفية التطبيق وبطاقات) وتُفتح من شاشة الانهيار فقط؛ زر الاستعادة في CrashActivity صار عنصرًا منسقًا في activity_crash.xml بدل زر عائم.
- نصوص جديدة بالأربع لغات: rs_sub وrs_allow_sub وrs_pick_sub وrs_restore وob_restore_hint.
- تنظيف عام: حذف كل التعليقات من ملفات Java وXML وحذف الاستيرادات غير المستخدمة.
- الفحص: مراجع الموارد وXML ومفاتيح اللغات الأربع وصياغة Java سليمة. لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: إعادة تصميم الإعدادات والانتقالات والأمان
- الإعدادات: أقسام بعناوين (عام، الخصوصية والأمان، البيانات، الملفات، حول)، أيقونة ألوان جديدة، حذف فاصل زائد، ودخول متدرج للعناصر (Motion.staggerIn).
- IllustrationView: ترس جديد متشابك فعليًا (نسب أسنان صحيحة، دوران عكسي، حلقة سلسة بلا قفزة).
- الانتقالات: حركة أنعم (انزلاق + تكبير خفيف + تعتيم) مع نسخ معكوسة للغات RTL في res/anim-ldrtl.
- الأداء: تخزين مؤقت لفحص ANIMATOR_DURATION_SCALE بدل قراءته في كل استدعاء.
- النصوص: textDirection صار locale في أنماط الإعدادات (كان rtl ثابتًا ويكسر الإنجليزية/التركية).
- الأمان: file_paths بلا cache كامل، حدود حجم وعدد للاستعادة (ضد zip bomb)، إخفاء معاينة آخر التطبيقات وإخفاء المحتوى قبل فتح القفل، توثيق الجهاز قبل تعطيل قفل التطبيق، حذف ملفات النسخ المشترك المؤقتة عند التشغيل.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار على جهاز.

## تحديث: الجزء الثاني (RTL وتشفير النسخ)
- اتجاه الواجهة: الثيمات (فاتح/داكن/Splash/الحوار) وأنماط النصوص وملفات layout صارت layoutDirection/textDirection = locale بدل rtl ثابت، فالإنجليزية والتركية تظهر LTR والعربية والفارسية RTL.
- BackupCrypto: تشفير اختياري للنسخ (PBKDF2 + AES-256-GCM على دفعات 64KB، كشف كلمة سر خاطئة والملفات المبتورة)؛ اختُبر round-trip خارج أندرويد.
- التصدير والمشاركة: حوار كلمة سر اختياري (6 أحرف+)؛ الاستعادة من الإعدادات ومن RestoreKit تطلب كلمة السر للنسخ المشفّرة (.mpze).
- RestoreKit.restore صار على خيط خلفي بدل خيط الواجهة.
- النسخ التلقائي اليومي بقي غير مشفّر عمدًا (لا يمكن طلب كلمة سر دون تدخل).
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار على جهاز.

## تحديث: انهيار أول تشغيل بعد التثبيت (Samsung A20)
- المشكلة: شاشة "حدث خطأ غير متوقع" ظهرت مرة واحدة عند أول تشغيل بعد التثبيت (أثناء إنشاء Activity على الخيط الرئيسي، نسخة release مُصغّرة بـ R8)، ولم يظهر رأس الأثر في اللقطة.
- CrashHandler: رأس مختصر في أول الأثر (ROOT CAUSE وأول إطار من التطبيق والخيط والجهاز والإصدار والذاكرة) فيظهر السبب في أول سطر دون تمرير.
- ClinicalMasterApp: كل خطّاف إقلاع داخل guard منفصل فلا يُسقط فشل واحد التشغيل كله؛ CrashHandler يُثبَّت أولًا.
- SelectionBar: لم يعد يستدعي getDecorView() داخل onActivityCreated (قبل setContentView)؛ يُربط عند onActivityStarted عبر peekDecorView.
- AutoBackup.runDaily: لا يعمل قبل اكتمال الإعداد الأولي (يخفف حمل أول تشغيل)، ويلتقط Throwable بدل Exception.
- لم يُبنَ المشروع هنا (لا Android SDK)؛ يلزم assembleRelease واختبار أول تثبيت على الجهاز.

## تحديث: السبب الفعلي لانهيار MainActivity (InflateException)
- الأثر الكامل: bg_hero_halo.xml يحوي gradient من نوع radial مع startColor="?attr/cmPrimarySoft"؛ عند applyTheme في أندرويد 10/11 يضيع gradientRadius فيرمي XmlPullParserException ويفشل تضخيم الشاشة (يظهر أول مرة فقط بسبب كاش الرسومات).
- الإصلاح: startColor صار @color/glass_highlight ثابتًا بدون سمة، فلا يُستدعى applyTheme على التدرج الدائري.

## تحديث: الشاشة الرئيسية، الشريط السفلي، السبلاش
- SplashActivity: لون شريط الحالة وشريط التنقل صار بنفس لون خلفية السبلاش المتأثر بلون التطبيق، مع ضبط أيقونات الشريط الفاتحة أو الداكنة حسب سطوع اللون.
- زر الإضافة في FloatingNavBar: داخل الكبسولة بحجم 52dp بلا رفع ولا حلقة سميكة (nav_action_lift=0، حذف stroke من bg_nav_action، ظل أخف)، فلا يُقص من الأعلى.
- BottomNavigator: حجز المساحة أسفل شريط البحث صار عبر syncDock مع سقف 160dp وتجاهل القياس قبل تخطيط الكبسولة، فلا يتضخم الهامش ولا يضغط محتوى الرئيسية.
- MainActivity: عند ظهور لوحة المفاتيح أو تركيز البحث تُحجب مساحة الشريط فيلتصق حقل البحث باللوحة بلا فجوة؛ showSmooth يُعيد الشفافية إلى 1 إن بقي المحتوى مرئيًا بشفافية 0 بعد التلاشي.
- activity_main.xml: حذف الخط الفاصل الصلب فوق حقل البحث وإضافة حشوة علوية 8dp.
- ملاحظة: لقطتا الشاشة تُظهران مخطط نبض (ECG) وبطاقة المرضى غير موجودين في الكود المرفق؛ يلزم التأكد أن الزيب هو آخر نسخة.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار البحث ولوحة المفاتيح على جهاز.

## تحديث: بقاء الشاشة الرئيسية سوداء بعد إعادة فتح التطبيق
- activity_main.xml: bottom_dock (شريط البحث) نُقل من تدفق LinearLayout الرأسي إلى طبقة فوق إطار المحتوى بـ layout_gravity=bottom، فلا يستطيع هامشه ضغط المحتوى ولا الصعود إلى أعلى الشاشة؛ حشوة سفلية 176dp للتمرير ولقائمة النتائج.
- MainActivity.onResume: عند فراغ البحث تُفرض الرئيسية ظاهرة بشفافية 1 وإخفاء النتائج وإعادة حجز مساحة الشريط.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار: فتح البحث، إغلاق التطبيق، إعادة الفتح.

## تحديث: تفكيك اعتماد الشاشة الرئيسية على أوزان LinearLayout
- activity_main.xml: الجذر صار FrameLayout؛ إطار المحتوى match_parent بحشوة علوية 60dp، والهيدر مثبت أعلى الإطار، وشريط البحث مثبت أسفل إطار المحتوى. لم يعد ارتفاع المحتوى يُحسب بالوزن، فلا ينهار إلى صفر ولا يصعد الشريط إلى أعلى.
- ملاحظة: لافتة النبض (IllustrationView) تُحقن وقت التشغيل من Motion.injectBanner داخل أول ScrollView، لذلك لا تظهر في XML.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug. إن استمر الخلل فالمطلوب مقطع logcat عند الفتح.

## تحديث: إعادة تصميم الشاشة الرئيسية ودمج البحث في الهيدر
- activity_main.xml أُعيد بناؤه: جذر FrameLayout، محتوى بحشوة علوية 64dp، هيدر مثبت أعلاه فيه وضعان: header_normal (شعار، عنوان، بحث، ملفات، إعدادات) وheader_search (رجوع، حقل بحث بشكل حبة، زر مسح).
- حذف شريط البحث السفلي (bottom_dock) وزر fab_add وكل آلية الطي والتمدد (searchPill/searchTap/animateSearch) وحجز المساحة syncDock من MainActivity.
- MainActivity: openSearch/closeSearch مع تلاشٍ سريع، زر الرجوع في النظام يغلق وضع البحث أولًا، الشريط السفلي العائم يختفي أثناء الكتابة ويعود عند الإغلاق، وشرائح البحث الأخيرة تفتح البحث.
- restoreHomeChildren في onResume يعيد شفافية عناصر الرئيسية إلى 1 بعد 900ms إن علقت حركة الدخول.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار: فتح البحث، الرجوع، النتائج، إعادة فتح التطبيق.

## Motion, home redesign, schedule and calendar pass
- Ui.java: reduceMotion, stagger, countUp, slideSwap.
- Motion.java: forward/back use screen_enter/screen_exit; new tab() fade-through; MainActivity skips the generic entrance.
- BottomNavigator.java: tab switches use Motion.tab.
- res/anim: screen_enter, screen_exit, tab_fade_in, tab_fade_out; themes (values, values-night): style Anim.Screen set as windowAnimationStyle.
- HomeSuggestions.java (pure rules) and HomeSuggestionsTest.java (10 cases).
- MainActivity.java, activity_main.xml, item_home_chip.xml: greeting/date header, next-session hero or empty state, suggestion chips, today summary, 3 upcoming sessions, restyled quick access.
- PatientDetailActivity.java: open_tab extra, month slide, summary read from calendar view data.
- SchedulePanel.java, item_agenda_entry.xml, layout_schedule_panel.xml: timeline rows, header add button, swipe to mark done with undo, long-press menu, day slide.
- SessionCalendarView.java: single RTL setting, soft circles, today ring, month counts from view data.
- IllustrationView.java: scrolling ECG (startScroll/stopScroll from MainActivity onResume/onPause).
- New resources: values*/home_ui.xml (ar/en/fa/tr), colors state_done/state_warn, drawables bg_card_elevated, bg_hero, bg_hero_pill, bg_hero_btn_filled, bg_hero_btn_outline, bg_suggestion_chip, bg_dot_done/accent/warn, bg_swipe_done, ids tag_count_to/tag_count_anim/tag_slide_busy.

## UI foundation + day strip + nav
- values and values-night colors.xml: surface_0..3, stroke_soft, stroke_strong, state_danger (dark values in values-night, light equivalents in values); state_done and state_warn kept as they were (names already existed).
- values and values-night nav_colors.xml: nav_bar_top, nav_bar_bottom, nav_bar_shadow. nav_dimens.xml: side margin 16dp, bottom margin 12dp.
- Drawables: bg_card_elevated, bg_hero, bg_suggestion_chip, bg_dot_accent rewritten; bg_dot_on_accent, bg_nav_bar, bg_nav_add, bg_nav_pill new; bg_day_cell_selected, bg_day_cell_today rewritten; bg_day_cell corners 16dp. New res/color/nav_pill_tint.xml.
- layout_schedule_panel.xml: day_strip wrapped in a FrameLayout with the day_selector view behind it.
- SchedulePanel.java: renderStrip rebuilt (2dp gaps, 5dp dot, INVISIBLE when empty, month name on day 1, tnum bold numbers, 48dp cells); tap moves the selector with SpringAnimation (translationX and width) and only recolors text; RTL uses the cell's real left; first layout snaps without animation.
- Fmt.java: monthShort. Tr.java: short month entries (en, fa, tr).
- view_floating_nav.xml, item_floating_nav_tab.xml: bg_nav_bar, bg_nav_pill, bg_nav_add (52dp, 6dp side margins, 28dp icon); label wrapped in nav_tab_label_box.
- FloatingNavBar.java: label only on selected tab (height, alpha, scaleX 250ms), selected icon scale 1.12, CLOCK_TICK haptic on user tab change, pill alpha 16%.
- Not built: no Android SDK here; run assembleDebug.

## Schedule strip, floating nav bar and hero card fixes
- SchedulePanel.moveSelector: selector height now follows the selected cell (layout_schedule_panel.xml day_selector height 0dp); applied in both animated and snap paths, only when it differs.
- FloatingNavBar: scrim as the bar background (bg_nav_scrim, colors set from android:colorBackground in refreshScrim), top fade padding, bottom margin raised to 16dp when the bottom inset is under 24dp, capsule colors opaque (nav_colors in values and values-night), label alpha = fraction squared with scaleX fixed at 1 and INVISIBLE at 0, INDICATOR_ALPHA 64, add button uses cmPrimaryContainer with cmOnPrimaryContainer icon tint.
- BottomNavigator.attach takes extra padded views; reserveSpace sets bottom padding to occupied height + nav_content_gap (16dp) on top of the layout base padding, which is now 0dp in activity_main, activity_patients, activity_my_cases, activity_treatment_programs and layout_schedule_panel. MainActivity passes home_scroll_content and results_list; PatientsActivity passes agenda_container; MyCasesActivity passes the list.
- Nav bar drawables and dimens: single-shape bg_nav_bar with 1dp stroke_soft, elevation 8dp with outlineProvider background, nav_height 60dp, nav_indicator_height 48dp, badge margins -4dp/-8dp.
- Hero card: new attrs cmHeroStart, cmHeroEnd, cmOnHero, cmOnHeroMuted, cmHeroButtonBg, cmOnHeroButton in theme_attrs.xml; defined for every Pal.* style in values and values-night, base themes, and Pal.Device in values-v31 and values-night-v31 (color-night-v31/hero_muted_device.xml). Fixed palettes were darkened until every text/background pair is at least 4.6:1.
- bg_hero, bg_hero_pill, bg_hero_btn_filled, bg_hero_btn_outline use the new attrs and color selectors hero_pill_fill, hero_pill_stroke, hero_outline_fill, hero_outline_stroke, hero_outline_ripple, hero_filled_ripple. Home empty card action uses bg_hero_action. Selected day cell uses cmHeroStart/cmHeroEnd with cmOnHero text.
- Home date line: wrap_content, single line with ellipsis, 8dp top margin.
- Not built here (no Android SDK): run assembleDebug and check the Device palette on a real device, since system accent values vary.

## تحديث: حذف باقة الجلسات، السبلاش، شاشات الإضافة، الدليل
- حذف باقة الجلسات بالكامل: PatientTools (العنصر والرسالة)، Patient (packageTotal/packageStart والدوال)، ومفاتيح Tr الخاصة بها؛ النسخ الاحتياطية القديمة تُقرأ بلا مشكلة (الحقول تُتجاهل).
- السبلاش: كتلة سفلية جديدة (خط تمييز بلون الثيم، PT Slman بخط serif متباعد الأحرف، ثم © All rights reserved) بحركة متتابعة؛ مفتاح rights_splash_name جديد وrights_splash بلا الاسم في اللغات الأربع.
- شاشات إضافة مريض/حالة/برنامج: بطاقة تعريف موحّدة (view_form_hero) وعناوين أقسام بأيقونات (item_form_section) وشريط حفظ/إلغاء ثابت أسفل الشاشة؛ حذف الرسوم الكبيرة من FormKit؛ مفتاح patient_form_intro جديد.
- الإعدادات: صف دليل الاستخدام انتقل إلى قسم «الملفات والدليل» بعد ملفاتي.
- الدليل (ar/en/fa/tr): أُعيدت كتابته مختصرًا في 16 قسمًا تغطي التطبيق كله مع إبقاء المشاهد المتحركة، وصُحّحت خطوات الشاشة الرئيسية (الوصول السريع صار 4 عناصر).
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: تناسق ألوان الأسطح والشريط السفلي مع الثيم + حركة عامة
- ألوان البطاقات والحدود والشريط السفلي كانت ثابتة بدرجات زرقاء داكنة (surface_1..3 وnav_bar_top/bottom) ولا تتبع الثيم؛ صارت سمات theme_attrs: cmSurface1/2/3 وcmStroke وcmStrokeSoft وcmNavTop وcmNavBottom، معرّفة في كل ثيم (Terracotta وOcean وEmerald وViolet وRose وGraphite) فاتحًا وداكنًا، ومشتقة من لون الثيم (مزج 2-12% فوق الرمادي المحايد)، ولثيم Device من ألوان النظام (v31).
- افتراضات احتياطية للسمات في Theme.ClinicalMaster وTheme.ClinicalMaster.Splash (فاتح وداكن).
- 48 ملف drawable وlayout وثلاثة أنماط تستخدم الآن ?attr/cm... بدل glass_fill_strong وglass_fill_soft وglass_border وglass_border_soft وsurface_* وstroke_soft وnav_*؛ واستخدامات Java (MainActivity وWeeklyScheduleView وOnboardingActivity وRecurringSessions وPatientDialogs وIllustrationView وPainTrendView وDropMenu وPdfPanels وClaudeDialog) صارت Ui.attr.
- PressFx جديد: ضغط بالحجم على كل عنصر قابل للنقر على مستوى النافذة (يشمل العناصر المضافة ديناميكيًا والحوارات وأوراق PdfPanels)، يتخطى العناصر المعالجة سابقًا (tag_motion وtag_press_fx) والحقول والتمرير والعناصر الكبيرة؛ يُحرَّر عند تجاوز مسافة اللمس أو تعدد الأصابع؛ مثبّت من Motion.install عند onActivityResumed ويحترم تقليل الحركة.
- Ui.applyPressFeedback يستخدم نفس PressFx.down/up لتوحيد التوقيت والمنحنى (120ms نزول، 260ms رجوع بارتداد خفيف).
- Motion.smoothLayout: انتقال سلس لظهور البطاقات وإخفائها وتغيّر الأحجام في الشاشة الرئيسية (home_content) بعد انتهاء الدخول الأولي.
- لم يُبنَ المشروع هنا (لا Android SDK)؛ فُحصت صياغة XML وتوازن الأقواس وتطابق السمات. يلزم assembleDebug.

## تحديث: إزالة الرسوم المتحركة من الرئيسية والإعدادات + حركات إضافية
- Motion.bannerScene: حُذف مخطط النبض (PULSE) من MainActivity والترس (GEARS) من SettingsActivity؛ بقية اللافتات في الشاشات الأخرى كما هي.
- Motion.revealOnScroll: عناصر الشاشات الطويلة تحت حدود الشاشة تظهر بتلاشٍ وانزلاق عند وصول التمرير إليها (تستثني الرئيسية والإعدادات والمرضى والبرامج لأن لها دخولًا متدرجًا خاصًا).
- RecyclerView: دخول ناعم للعناصر التي تظهر أثناء التمرير (تلاشٍ وانزلاق 16dp) مع إعادة ضبط عند إعادة التدوير، وزيادة ذاكرة العناصر المخبأة إلى 12 لتقليل التقطيع.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: قائمة PDF منسدلة من الزر
- popup_pdf_more_menu.xml (ورقة سفلية) حُذف؛ showMoreMenu في PdfViewerActivity يعرض DropMenu.showDownPaged منسدلة من زر النقاط الثلاث.
- المستوى الأول: بحث، فهرس، الصفحات، إشارة مرجعية، انتقال إلى صفحة، وضع الصفحة، المزيد.
- المزيد (في نفس النافذة مع انزلاق وتلاشٍ وصف رجوع): قائمة الإشارات، تدوير، تقليب أفقي، عرض مزدوج، قص تلقائي، طباعة، مشاركة، حفظ نسخة، فتح في تطبيق آخر، معلومات، الأخيرة، فتح ملف آخر.
- DropMenu.Paged: تموضع من الزر بحسب الجهة (RTL)، ارتفاع محدود مع تمرير، دخول بتدرج من الزر وخروج قبل تنفيذ الخيار.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: تقليل حجم التطبيق (R8 كان مفعّلًا أصلًا)
- R8 وتقليص الموارد كانا مفعّلين في release؛ الحجم الكبير سببه مكتبات native (ML Kit للـ OCR والترجمة وتحديد اللغة، Tesseract) بمعماريتين، وقاعدة keep تحمي كل PDFBox.
- build.gradle.kts: حُذف abiFilters واستُبدل بـ splits.abi (arm64-v8a وarmeabi-v7a مع universal)، فيخرج APK لكل معمارية؛ أصغرها arm64-v8a. jniLibs.useLegacyPackaging=true لضغط المكتبات داخل APK (تنزيل أصغر، مساحة تثبيت أكبر قليلًا). حُذفت ملفات META-INF وkotlin غير اللازمة.
- proguard-rules.pro: استُبدل keep الشامل لـ PDFBox بقواعد أضيق (android، المُنشئات، encryption، filter، font، cos، graphics.image لأن OcrEngine يستدعي getImage بالانعكاس) مع dontwarn إضافية.
- CI يرفع *.apk فيشمل كل الملفات الناتجة. لم يُبنَ المشروع هنا؛ يلزم assembleRelease ثم اختبار فتح PDF والبحث والتصدير وOCR وملف محمي بكلمة مرور على الجهاز.

## تحديث: تشخيص فشل تنزيل نماذج الترجمة دون اتصال
- MlKitTranslate.download كان يبتلع الاستثناء فلا يظهر السبب؛ صار يحفظ رمز MlKitException ورسالته (وسبب الاستثناء الداخلي) لكل لغة، ويعرضه TranslationModels.error في صف اللغة الفاشلة داخل OcrTranslateSettings تحت سطر «فشل التنزيل».
- المطلوب: تثبيت النسخة الجديدة، محاولة التنزيل، ثم قراءة النص الظاهر لتحديد السبب (شبكة/مساحة/خدمات جوجل/DownloadManager معطّل/حجب dl.google.com).
- لم يُبنَ المشروع هنا.

## تحديث: تقوية الأمان
- SecureStore وLocalIo: تشفير patients/treatment_programs/custom_cases بمفتاح Android Keystore مع ترحيل تلقائي للملفات القديمة.
- BackupCrypto: PBKDF2 بـ 600 ألف تكرار مخزّنة في الترويسة مع ربط الترويسة بـ AAD (الصيغ القديمة ما زالت تُقرأ).
- كلمة سر النسخ إلزامية (10 أحرف)، والنسخ التلقائي مشفّر وافتراضيًا مُطفأ وداخل التطبيق فقط ولا يعمل أثناء القفل.
- قفل التطبيق: لا فتح تلقائي عند غياب قفل الجهاز، وFLAG_SECURE افتراضيًا.
- PdfViewerActivity: رفض file://، قصر pdf_path على مجلدات التطبيق، التحقق من ترويسة PDF.
- حذف MANAGE_EXTERNAL_STORAGE وFileProvider الخارجي والروابط الرمزية (النسخ بدل الربط).
- الإشعارات VISIBILITY_PRIVATE مع نسخة عامة، CSV يحيّد الصيغ، الاستعادة بـ staging والتحقق والتراجع، موافقة قبل الترجمة عبر الإنترنت وPOST دائمًا.
- networkSecurityConfig وdataExtractionRules، حصر JitPack بمجموعة tesseract4android فقط، storepass:env، retention لـ mapping، lint للإصدار.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug.

## تحديث: تأثيرات اللمس العامة
- TapFx: موجة لمس بلون الثيم الحالي مع حلقة تتسع من نقطة اللمس داخل حدود العنصر، واهتزاز خفيف، ونبضة لأيقونات الأزرار ومفاتيح التبديل وCheckBox.
- تُفعَّل لكل الشاشات والحوارات والنوافذ السفلية عبر PressFx (نافذة واحدة بدون تكرار)، وتشمل عناصر القوائم ذات OnItemClickListener.
- تحترم وضع تقليل الحركة وإعدادات النظام لإيقاف الحركة، ولا تعمل على الحقول النصية ولا أشرطة التمرير.

## تحديث: فحص توافق أندرويد الأحدث
- tools/check_elf_alignment.py وخطوة CI: تطبع المكتبات الأصلية (arm64-v8a وx86_64) غير المحاذية لـ 16 KB (PT_LOAD وRELRO) في ملخص تشغيل GitHub Actions.

## تحديث: إصلاح بطء اللمس
- TapFx: الموجة ترسم داخل العنصر المضغوط فقط بدل كل الشاشة، بدون اهتزاز مكرر، وتتجاهل الشريط السفلي، وبحد أدنى بين موجتين وأقصى مساحة 35%.
- PressFx: اختبار لمس واحد لكل ضغطة يُستخدم للضغط وللموجة.

## تحديث: الشريط السفلي الحي
- NavLive: شريط اقتراح حي فوق الشريط (من منطق HomeSuggestions نفسه) يتبدّل كل 5 ثوانٍ ويُخفى في الرئيسية وبزر إغلاق، ومعاينة بالضغط المطوّل على أي تبويب مع السحب لتبديل التبويب.
- FloatingNavBar: واجهة OnPeekListener وتتبّع اللمس بعد الضغط المطوّل.
- النصوص في strings_nav_live.xml بالأربع لغات.

## تحديث: تصميم الشريط السفلي الجديد
- FloatingNavBar: مؤشر التبويب النشط خط صغير متوهج (NavIndicatorDrawable جديد) بدل الـ pill، ويبقى ينزلق بالـ spring.
- تأثير اللمس: حذف الـ ripple؛ pill شبحي بلون الـ accent يظهر تحت التبويب المضغوط (StateListDrawable) وتصغير الأيقونة 0.9 مع رجوع spring؛ زر + يصغر 0.92 عند اللمس.
- الأسماء ظاهرة تحت كل الأيقونات (كانت للتبويب النشط فقط).
- زر الإضافة: مربع مدوّر 58dp بارز فوق الشريط وحوله حلقة بلون الخلفية، وظل بلون الـ accent، وأيقونته بلون الخلفية.
- الأبعاد: nav_height 68dp، زوايا الشريط 34dp، nav_scrim_fade 32dp (لمنطقة لمس الزر البارز)، nav_content_gap 36dp.
- حذف bg_nav_pill.xml وbg_nav_tab.xml.
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug واختبار على الجهاز (الوضع الفاتح والداكن وRTL).

## تحديث: زر + والقائمة وحركة الرجوع
- زر + أنزل: 58dp مع lift -15dp، والحلقة صارت View مستقلة (nav_action_ring) خلفه فيبقى الزر نفسه هو عنصر الـ container transform.
- زر +: تصغير 0.92 عند اللمس ورجوع spring (SpringAnimation) بدل الدوران عند النقر؛ الدوران 45° يتولاه DropMenu.showUp.
- DropMenu.showUp: أول 4 عناصر ببلاطات كبيرة بعمودين (الأولى مميزة بلون الـ accent) ثم صفوف مدمجة؛ تظهر القائمة فوق الزر مباشرة بحركة نمو من الزر وتتابع للعناصر.
- عند اختيار عنصر: الزر يرجع لـ + قبل بدء الانتقال فلا يُلتقط وهو مائل.
- ContainerTransition: شكل البداية للزر مدوّر 20dp وينتهي بمستطيل (والعكس عند الرجوع)، ومدة الرجوع أقصر بمنحنى SMOOTH؛ وعند اكتمال الرجوع يعمل الزر pulse (FloatingNavBar.pulseAction).
- لم يُبنَ المشروع هنا؛ يلزم assembleDebug وتجربة على الجهاز.

## تحديث: إعادة تصميم واجهات المكتبة بنظام الأفرع الموحّد
- مكوّنات مشتركة جديدة: TreeKit (كبسولات وأقراص وعدادات وأسهم وأزرار إجراء بنفس هوية شجرة المكتبة)، BranchList (قائمة أفرع متحركة: جذر + أغصان تُرسم تدريجيًا، ظهور وإخفاء متدرج للصفوف، فتح وطي بالأنيميشن، توهّج وتدفق على الفرع المضغوط، حلقة تقدم على الجذر عند الانشغال).
- البحث الشامل: SearchStageView + activity_unified_search.xml؛ زر البحث دائري وسط الشاشة وتحته الشريط، عند الضغط يتحرك الزر للأعلى ويتمدد الشريط بحركة واحدة وتظهر عمليات البحث السابقة كأفرع، وأثناء الكتابة تظهر النتائج كأفرع مجمّعة حسب النوع (قابلة للطي مع «عرض الكل»)؛ الرجوع يطوي الشريط أولًا. أزرار المرادفات وإعادة الفهرسة صارت كبسولات تحت الشريط وحالة الفهرسة سطر تحته. windowSoftInputMode صار adjustResize.
- رفوف الكتب: ShelvesActivity + ShelfGridView + BookCoverView + BookCovers؛ كل رف قسم قابل للطي بعنوان كبسولة، الكتب شبكة 3/4/5 أعمدة بغلاف من أول صفحة PDF (مخزّن مؤقتًا) أو غلاف مولَّد، لوح رف تحت كل صف والاسم تحته، ظهور متدرج، قسم «غير مصنّفة»، شريط سفلي عائم (إضافة كتاب / إدارة الرفوف). لا يُعاد البناء إذا لم تتغير البيانات.
- الفهرس الموحّد: BookIndexActivity على activity_tree_screen.xml؛ كتب كفروع قابلة للفتح وتحتها العناوين والإشارات (وعناوين PDF بعمق شجري عند الفهرس الفردي)، مفتاح إظهار فهارس PDF كفرع، بحث مباشر يفتح الفروع المطابقة، وحد 250 صفًا مع «عرض الكل».
- قارئ PDF: شاشة الاختيار صارت شجرة: الجذر يفتح الملف، فرع «فتح ملف» وفرع «الملفات الأخيرة» وتحته الملفات بمصغّراتها.
- ملفاتي: LocalFilesActivity كشجرة: استيراد (ملفات/مجلد)، ملفاتي (ترتيب + ملفات؛ ⋮ يفتح شريط إجراءات: فتح، تسمية، مشاركة، حفظ نسخة، حذف)، تصدير (تصدير كل الملفات إلى مجلد عبر LocalFileStore.exportAll)؛ حلقة تقدم دوّارة على الجذر أثناء العمليات.
- نصوص جديدة في values/tree_ui.xml بالعربية والإنجليزية والفارسية والتركية؛ حذف activity_local_files.xml وitem_local_file.xml.
- لم يُبنَ المشروع هنا (لا Android SDK)؛ فُحص توازن الأقواس وتحليل XML وتطابق المفاتيح والأيقونات والمعرّفات. يلزم assembleDebug واختبار على الجهاز (خصوصًا حركة شريط البحث مع لوحة المفاتيح وRTL).
- لم تُغيَّر بعد: ContinueReadingActivity وPatientSheetsActivity (ما زالتا على activity_book_list وBookRows).

## تحديث 2: توحيد بقية الشاشات وتطوير شجرة المكتبة
- ملفاتي: فرعا الاستيراد والتصدير مطويان افتراضيًا، وفرع الملفات وحده مفتوح.
- المفضلة، متابعة القراءة، أوراق المرضى، الملاحظات: صارت كلها على activity_tree_screen.xml مع BranchList (جذر بأيقونة الشاشة، كل عنصر فرع كبسولة بزر جانبي: نجمة/إغلاق/حذف). الملاحظات تحتفظ بلون كل ملاحظة كأيقونة وبمصغّرة الصورة، وشريط البحث العلوي كما هو. أوراق المرضى والملاحظات لهما زر سفلي ممتلئ (ورقة/ملاحظة جديدة) داخل tree_dock. حُذفت activity_book_list وBookRows وactivity_notes وactivity_favorites.
- شجرة المكتبة (LibraryTreeView): حجم العناصر والخطوط يتحدد تلقائيًا من عرض الشاشة (مقياس من 0.86 إلى 1.3 بالنسبة لعرض 390dp)، وحُذف سطر «قيد التطوير». أُصلح قص حلقة الجذر النابضة عند حافة الشاشة بإضافة حشوة داخلية للمكوّن. صار المكوّن يقبل أكثر من فرع علوي (heroes) مع تتابع ظهور لكل فرع.
- الفرع الخامس: «البحث العلمي» (ResearchActivity) — انظر التحديث 3.
- نصوص جديدة في values/tree_ui.xml بالأربع لغات: lib_web وweb_hint وweb_type_first وfav_*.

## تحديث 3: وضع «البحث العلمي» (الفرع الخامس) بأسلوب محادثة
- الفكرة: واجهة محادثة داخل التطبيق شبيهة بوضع الذكاء الاصطناعي في البحث، لكن مخرجاتها مراجع علمية مباشرة. كل سؤال فرع ممتلئ، وتحته مراجعه كأفرع؛ الضغط على مرجع يفتح ملخصه وأزرار الإجراءات (تنزيل/فتح PDF، فتح الصفحة، نسخ الاقتباس).
- المصادر (مجانية وبلا مفاتيح): Europe PMC (تغطي PubMed/MEDLINE) وOpenAlex، تُدمج النتائج بالتناوب وتُزال المكررات بالـDOI أو العنوان (ScholarClient.merge).
- السؤال بأي لغة: إن احتوى حروفًا غير لاتينية يُترجم للإنجليزية عبر نقطة translate.googleapis.com (gtx) ويظهر نص البحث المترجم تحت السؤال؛ ثم تُستخرج الكلمات المفتاحية بحذف كلمات الوقف، وإن لم تظهر نتائج يُعاد البحث بأول 3 كلمات.
- الفلاتر (شرائح فوق صندوق الكتابة): مفتوح الوصول فقط، آخر 5 سنوات، ترتيب (الأكثر صلة/استشهادًا/الأحدث)، ومحادثة جديدة. تغيير فلتر يعيد آخر سؤال فورًا. زر «مراجع أكثر» يجلب الصفحة التالية.
- تنزيل PDF: ScholarClient.downloadPdf يتبع التحويلات يدويًا ويرفع http إلى https، ويتحقق من ترويسة %PDF قبل الحفظ، ويحفظ في «ملفاتي» (LocalFileStore) ثم يفتحه في قارئ التطبيق؛ إن لم يكن الرابط PDF فعليًا تُفتح صفحة المقال بدلًا منه.
- ما لم يُنفَّذ بعد: ملخص نصي مولَّد بنموذج لغوي مع الاستشهادات (يحتاج مزوّد نماذج ومفتاحًا)، حفظ سجل المحادثات بين الجلسات، وإضافة المرجع إلى رف الكتب أو الملاحظات.
- نصوص جديدة res_* وlib_research في values/tree_ui.xml بالأربع لغات؛ أُزيلت lib_web وweb_* وحُذف WebSearchActivity.

## إصلاح بناء (GitHub Actions)
- فشل البناء بسبب فاصلة عليا غير مهرّبة داخل نصوص res_error وres_pdf_fail (الإنجليزية) وres_welcome وres_pdf_saved (التركية)؛ هُرّبت كلها بـ \\'. عند كتابة أي نص جديد يجب تهريب ' و" و& في ملفات values.
- الملف القديم WebSearchActivity.java ظل في المستودع لأن الحزمة لا تحذف الملفات، فاستُبدل بصنف فارغ يرث ResearchActivity ليُبنى بلا أخطاء؛ يمكن حذفه بأمان مع BookRows.java وactivity_book_list.xml وactivity_notes.xml وactivity_favorites.xml وactivity_local_files.xml وitem_local_file.xml.

## تحديث 4: تقوية البحث العلمي + الأداء + أوراق المرضى السريرية
- البحث العلمي (ScholarClient): ثلاثة مصادر موثوقة بالتوازي: Europe PMC (تشمل PubMed) وOpenAlex (يستبعد الأبحاث المسحوبة is_retracted) وSemantic Scholar؛ كل جلب = صفحتان × 25 نتيجة من كل مصدر ثم دمج وإزالة تكرار بالـDOI/PMID/العنوان. الاستعلام: ترجمة إلى الإنجليزية، كلمات مفتاحية بلا كلمات وقف، مرادفات طبية (TENS، LBP، ACL…) داخل استعلام Europe PMC (حقل العنوان أو الملخص ثم رجوع للبحث العام عند الفراغ). الترتيب المحلي بدرجة صلة: تطابق العنوان والملخص + وجود PMID + نوع الدراسة (مراجعة منهجية/تحليل تلوي/تجربة عشوائية أعلى) + الاستشهادات + تعدد المصادر − غير المحكَّم (preprint).
- أنماط الترتيب (شريحة واحدة تتدوّر): الأكثر صلة، الأقوى (الاستشهادات + الاستشهادات المؤثرة)، الأحدث، القابل للتنزيل أولًا (يجلب مفتوح الوصول فقط ثم يرتب برابط PDF أولًا). فلتر نوع الدراسة: الكل / مراجعات منهجية / تجارب عشوائية / إرشادات سريرية. «عرض المزيد» يكشف 10 من المجمّع ثم يجلب صفحات إضافية.
- ResearchStore: ملفات research_saved.json (المراجع المحفوظة مع ملاحظة شخصية) وresearch_files.json (ملفات PDF المنزّلة) وresearch_chats.json (آخر 25 محادثة، حتى 6 أسئلة بـ60 مرجعًا لكل سؤال).
- واجهة ResearchActivity: شريط فروع علوي من ثلاثة: المحادثة / المحفوظة / الملفات، والمحادثات السابقة فرع في صفحة المحادثة الفارغة. النجمة بجانب كل مرجع للحفظ، وإجراءات المرجع: PDF، الصفحة، ترجمة الملخص إلى لغة التطبيق، نسخ الاقتباس، ملاحظة (للمحفوظ). المحفوظة: نسخ/مشاركة كل الاقتباسات. الملفات: فتح/مشاركة/حذف مع زر «ملفاتي».
- الأداء: حلقة النبض صارت PulseView مستقلة (لا تعيد رسم الشجرة كلها)، والتدفق على الخطوط لا يعمل إلا أثناء الحاجة (وبنصف المعدل في شجرة المكتبة)، وBranchList لا يعيد قياس الصفوف كل إطار، وShelfGridView لا ينشئ Shader لكل إطار، والمصغّرات (ملفات PDF الأخيرة والملاحظات) تُحمَّل في الخلفية بدل خيط الواجهة.
- أوراق المرضى صارت أوراق جمع معلومات سريرية للمعالج (لا نصائح للمريض): PatientSheetActivity بواجهة كاملة وأقسام قابلة للطي: المريض والزيارة، الشكوى والألم (VAS)، التاريخ المرضي وعلامات التحذير وموانع الكهربائيات (منظم قلب، غرسات، حمل، صرع…)، معلومات الطبيب (الاسم، التشخيص، كلامه وتوصياته، القيود)، الأشعة (نوع وتاريخ ونتيجة وصور)، التحاليل (قائمة جاهزة + نتيجة وصور)، الفحص السريري (ROM وMMT واختبارات خاصة)، التقييم والخطة، ومرفقات أخرى. حفظ تلقائي عند الخروج، وتصدير PDF (SheetPdf) يطابق الأقسام. القائمة فيها بحث ونسبة اكتمال الأقسام. الأوراق القديمة تُفتح كما هي (العنوان والنص ومرفقات التمارين تظهر في «ملاحظات ومرفقات أخرى»).
- نصوص جديدة في values*/tree_ui.xml وsheet_ui.xml بالأربع لغات (مع إكمال نصوص sheet_* الناقصة في الفارسية والتركية).

## إصلاح انهيار فتح ورقة مريض جديدة
- السبب: في PatientSheetActivity كان الحقل others يُنشأ عند تعريفه (Strip ينشئ HorizontalScrollView بسياق النشاط قبل أن يُربط بالنظام) فيحدث NullPointerException داخل مُنشئ النشاط. أصبح يُنشأ داخل onCreate بعد super.onCreate. القاعدة: لا تُنشأ أي View في حقول النشاط الأولية.
- مقترحات تحسين الحركة والواجهة (قيد النقاش مع المستخدم، لم تُنفَّذ): انتقالات حاوية موحدة، رجوع تنبؤي، قوائم بحركات ربيعية وإيماءات سحب، شريط سفلي عصري، قياس الأداء بـFrameMetrics.

## تحديث: مرحلة الحركة والأداء (الجولة الأولى)
- المرحلة 0 (القياس): Perf.java جديد يعمل في نسخة debug فقط؛ StrictMode (قراءة/كتابة/شبكة على الخيط الرئيسي) وتسجيل الإطارات البطيئة (أكثر من 24ms) عبر FrameMetrics مع اسم الشاشة في DiagLog. لا توجد أرقام قبل/بعد بعد: تحتاج تشغيل النسخة على Galaxy A16 وقراءة سجل PerfFrames.
- المرحلة 1 (مصدر واحد): كل مدد setDuration الرقمية صارت ثوابت مسمّاة في MotionTokens بنفس القيم (لا تغيّر في الإحساس). حُذف overridePendingTransition من UnlockActivity لصالح Motion.fade. الاهتزاز صار عبر Ui.hapticConfirm/hapticDelete/hapticTick ويحترم تقليل الحركة وإعداد النظام، ومطبّق على حفظ الحالة والمريض والبرنامج والجلسة والحذف وتبديل التبويب.
- لم يُنفَّذ بعد: المراحل 2 و3 و5 كاملة (تعميم انتقال التمدد على القوائم، الرجوع التنبؤي المخصص، الحذف بالسحب مع التراجع، الهياكل والـ Bottom Sheet، نقل تحليل JSON إلى الخلفية). وتمويه الزجاج مستبعد بطلب المستخدم.
- لم يُبنَ المشروع هنا (لا Android SDK). يلزم assembleDebug وassembleRelease قبل التسليم.

## تحديث: سجل الحركات في نسخة debug (للقياس قبل بقية المراحل)
- Perf.java: تسجيل في DiagLog تحت الوسم AnimLog لكل حركة مع الشاشة وموقع الكود (الملف:السطر) والمدة. الأنواع: SPRING (كل Spring.on، بالعنصر ومعرّفه والتأخير والاستجابة) مع END بالزمن الفعلي، SPRING_VALUE (قيم Spring.value وcolors)، ENTER وTRANSITION (انتقالات Motion)، وVA (كل ValueAnimator وObjectAnimator بالاسم: START وEND وCANCEL).
- الإطارات البطيئة (أكثر من 24ms) تُسجَّل تحت الوسم PerfFrames مع اسم الشاشة.
- كل التسجيل مقيّد بـ BuildConfig.DEBUG، ولا يتكلف شيئًا في نسخة الإصدار.
- غير مغطّى بعد: 12 موقعًا لـ View.animate() (ViewPropertyAnimator لا يقبل مراقبة عامة دون تعديل كل سلسلة).
- لم يُبنَ المشروع هنا (لا Android SDK).

## تحديث: تسجيل الحركات من داخل التطبيق (شاشة الصيانة)
- المسار: الإعدادات ← الصيانة والسجل ← تشغيل الحركات. يعمل في النسخة النهائية والـ debug دون كمبيوتر.
- الحالة محفوظة في perf_prefs (anim_log) وتُقرأ عند بدء التطبيق.
- الملف: files/diag/anim_log.txt، يُدوَّر إلى anim_log.1.txt عند 4MB. الكتابة في خيط خلفي واحد فلا تُسقط الرسائل بحد الـ DiagLog.
- الأسطر: SESSION (بداية/نهاية التسجيل مع الجهاز والإصدار)، SPRING و SPRING_VALUE و ENTER و TRANSITION و START VA/END VA/CANCEL VA و FRAME (الإطارات البطيئة أكثر من 24ms)، وEND لزمن كل حركة Spring.
- مشاركة السجل: تُصدَّر نسخة في cache/reports مع معلومات الجهاز، ثم تُرسل عبر FileProvider. مسح السجل من نفس الشاشة.
- ملاحظة: مستمعو ValueAnimator يُربطون عند إنشاء الحركة، فالحركات التي أُنشئت قبل التفعيل تُسجَّل عند فتح الشاشة مرة أخرى.
- ما زال غير مغطى: 12 موقعًا لـ View.animate() وتحريكات RecyclerView وContainerTransition.
- لم يُبنَ المشروع هنا (لا Android SDK).

## تحديث: نسخة debug من CI
- build-apk.yml يبني release فقط (يُشغَّل عند push إلى main أو master)، كما كان.
- build-debug.yml ملف منفصل يُشغَّل يدويًا فقط من تبويب Actions (Run workflow). يبني assembleDebug ويرفع artifact باسم my-phizyo-debug-apk-<رقم البناء>.
- نسخة debug تُوقَّع بنفس مفتاح release وبنفس applicationId، فتُثبَّت فوق النسخة الحالية دون حذفها.
- IntegrityGuard لا يعمل في debug، وStrictMode وفحص الذاكرة (Perf) يعملان فيها.

## تحديث: الجولة الثانية للأداء (بناءً على سجل debug 1.0.1)
- Perf.site(): لم تعد تتجاوز Motion وUi وPressFx وTapFx، فصار مكان الحركة الحقيقي يظهر بدل SafeLoop. تبقى Spring وPerf فقط مُتجاوزتين.
- IllustrationView: الحركة تبدأ بعد الرسم الأول عبر post، وفقط إذا كانت الرسوم ظاهرة فعلًا (isShown). هذا يقلل حركات الرسوم التي كانت تبدأ أثناء الانتقال ثم تُلغى.
- Motion.staggerIn: أول 7 عناصر فقط تتحرك بتتابع (كان 11). الباقي يبقى ظاهرًا بدون حركة.
- DropMenu.showUp: أول 8 عناصر فقط تتحرك، والباقي يظهر مباشرة.
- UserGuideActivity: تحميل البيانات في خيط خلفي، وبناء الأقسام دفعتين في كل إطار عبر postOnAnimation، بدل بناء كل الدليل في onCreate. يُوقف البناء إذا أُغلقت الشاشة.
- المتوقع: إزالة الإطار الذي استغرق 787ms في دليل الاستخدام، وتقليل الحركات المتزامنة عند الدخول والقائمة.
- لم يُبنَ المشروع هنا (لا Android SDK). يجب تجربة نسخة debug جديدة ومقارنة السجل مع سجل 1.0.1.

## تحديث: إيقاع الحركة الموحد (ضبط مركزي في MotionTokens)
- الهدف: حركات أسرع وأنعم ضمن المعيار: الانتقالات 300 إلى 420ms، والتفاعلات الصغيرة 120 إلى 220ms.
- القيم الجديدة (القديمة بين قوسين): DUR_NORMAL 300 (340)، DUR_SLOW 400 (540)، DUR_TRANSITION 360 (440)، DUR_TRANSITION_EXIT 260 (320)، DUR_TAB_ENTER 300 (340)، DUR_MICRO 220 (260)، DUR_PAGE_INDICATOR 220 (250)، DUR_STEP 360 (480)، DUR_THEME_FADE 380 (560)، DUR_MOVE 420 (620)، DUR_ENTER_LONG 480 (900)، PRESS_UP_MS 260 (400)، STAGGER_STEP 35 (45).
- بقيت دون تغيير عمدًا: شاشة البداية (DUR_SPLASH_*، وتأخيراتها)، وحلقات الرسوم المتكررة (DUR_AMBIENT، DUR_INTRO، DUR_IDLE)، لأنها جزء من الهوية وتوقيت العرض.
- للرجوع إلى الإيقاع القديم: أعد الأرقام الموجودة بين الأقواس أعلاه في MotionTokens.java.
- لم يُبنَ المشروع هنا (لا Android SDK). يجب التحقق بالإحساس على الجهاز ومقارنة السجل.

## Motion phases 2-6 (partial pass, not built: no Android SDK)

### Phase 2, transitions
- Done: container transform for my cases and favorites to case detail, and patient sheets to the sheet editor (reverses on back). BackPreview.java gives an API 34+ scale and offset preview on BaseActivity screens that are not the task root. Patient sheet list loads off the main thread.
- Existing: other screens already use the RTL aware spring slide with fade (Motion.enter).
- Not done: notes open a dialog editor and research references expand inline, so there is no destination screen to transform. PatientSheetActivity still builds its form in onCreate, because deferring it could let an autosave write an unbuilt form.
- Risk: BackPreview takes over the back gesture, so the system cross-activity preview no longer shows on those screens. Container transform screens keep their own back callback and get no preview.

### Phase 3, lists and content
- Done: swipe to delete with Undo (cases, notes, patient sheets), swipe to remove a favorite with Undo, swipe to favorite a case (toward end). DiffUtil gives add, remove and move animation in my cases. Skeleton and empty state fade in my cases. ClaudeDialog is now a draggable bottom sheet.
- Deletion is committed when the Snackbar closes or the screen pauses. Process death before that keeps the item.
- Not done: MaterialAlertDialogBuilder and AlertDialog dialogs are not sheets. Toasts are unchanged. Large collapsing titles and the top bar shadow are not implemented. Skeletons only in my cases. BottomSheet drag uses the Material settle, not Spring.

### Phase 4, bottom bar (checked by reading code)
- Present: two spring indicator with stretch, label on the selected tab, hide on scroll, outside tap closes the menu, content descriptions.
- Added: show at list end, badge pulse on change, new patient sheet and new note entries in the add menu.
- Decision: the menu keeps the earlier actions (7) plus the two new ones instead of only three, so no feature is lost.
- Not done: outline to filled icon swap (tabs have a single icon).

### Phase 5, performance
- Done: notes and patient sheet lists read off the main thread. PulseView, BranchList flow and looping illustrations stop in power saving.
- Not done: PatientSheetActivity, BookStore screens, case detail and other JSON reads are still on the main thread. No overdraw pass. LibraryTreeView and SearchStageView ticks ignore power saving. BranchList still allocates a DashPathEffect while drawing a highlighted branch. No new image cache.

### Phase 6
- Checked: bracket balance, XML parsing, R.string and R.id references, new strings in 4 languages. assembleDebug and assembleRelease were NOT run.
- Older gap found: several usearch_*, note_links_*, sheet_* and read_* strings are missing from values-fa and values-tr.

### Animation sites not in the log
- View.animate(): BranchList, LibraryTreeView, SettingsPages, ShelvesActivity, TreeKit, UnifiedSearchActivity, ValueAnimatorHelper (Spring.java has one internal use).
- RecyclerView ItemAnimator, ItemTouchHelper, ContainerTransition, BottomSheet and Snackbar animations, BackPreview progress.

### Device test steps
1. Build both variants. Install release over the current version.
2. Arabic and Persian: swipe a note toward the start (right), tap Undo, swipe again and wait. English and Turkish: same, mirrored.
3. Cases: swipe both directions; open a case and go back (row transform), also delete from the detail screen.
4. Patient sheets: open, edit, go back; new sheet and new note from the + button.
5. Every delete and input dialog: drag down, keyboard open, dark mode, small screen.
6. Reduce motion and animator scale off: no slides, everything still works.
7. Power saving: pulse rings and looping drawings are still.
8. Android 14+: edge swipe back, then cancel it.
9. Rotate with an open sheet and a visible Undo bar; first launch; resume from background on notes.

## Pulse fix on screen changes
- Removed the 0.97 scale from Motion.enter and the add button pulse on return; the badge pulses only for a change while the screen has focus. Not built.
