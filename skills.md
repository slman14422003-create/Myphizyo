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
