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
