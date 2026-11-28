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
