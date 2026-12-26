# ===== قواعد R8 لتطبيق My Phizyo =====

# أرقام الأسطر في تقارير الأعطال (يُرفع ملف mapping.txt مع كل إصدار)
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# PDFBox-Android: يحمّل الخطوط والفلاتر والموارد بالاسم ديناميكيًا
-keep class com.tom_roush.pdfbox.android.** { *; }
-keepclassmembers class com.tom_roush.pdfbox.** { <init>(...); }
-keepclassmembers class com.tom_roush.harmony.** { <init>(...); }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.** { *; }
-keep class com.tom_roush.pdfbox.filter.** { *; }
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.pdfbox.cos.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**
-dontwarn javax.xml.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# commons-compress: كلاسات اختيارية (ضغط/تشفير) غير مستخدمة هنا
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**

# ===== Hardening (ownership protection) =====
# IntegrityGuard/IntegrityRules/Ownership are deliberately NOT kept: R8 shrinks, optimizes and renames them.
# Only the Activity classes named in AndroidManifest.xml are kept automatically by AGP.

# strip verbose logging from release builds (needs proguard-android-optimize.txt, already used)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ===== Size and speed =====
# let R8 widen access and flatten packages: smaller dex, faster class loading
-allowaccessmodification
-repackageclasses ''
-dontwarn java.lang.invoke.StringConcatFactory

# release builds do not need warning/verbose logs either
-assumenosideeffects class android.util.Log {
    public static int w(...);
}

# enum values()/valueOf() are used by name by the platform
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# ===== Stronger obfuscation (free, R8 built-in) =====
# confusing names for classes/members/packages make decompiled code much harder to read
-obfuscationdictionary obfuscation-dictionary.txt
-classobfuscationdictionary obfuscation-dictionary.txt
-packageobfuscationdictionary obfuscation-dictionary.txt

-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**
-keep class com.tom_roush.pdfbox.pdmodel.graphics.image.** { *; }

# ===== ML Kit Translate (تنزيل نماذج الترجمة) =====
# ML Kit يسجّل مديري النماذج عبر ComponentRegistrar ويبحث عنها بمفتاح الكلاس (getClass) والأسماء من الـ manifest؛
# أي إعادة تسمية أو دمج للكلاسات من R8 يجعل المدير null فيظهر "Attempt to invoke virtual method ... on a null object reference"
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_translate.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_language_id_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class com.google.android.gms.tasks.** { *; }
-dontwarn com.google.mlkit.**
