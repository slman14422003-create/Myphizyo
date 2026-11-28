# ===== قواعد R8 لتطبيق My Phizyo =====

# أرقام الأسطر في تقارير الأعطال (يُرفع ملف mapping.txt مع كل إصدار)
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# PDFBox-Android: يحمّل الخطوط والفلاتر والموارد بالاسم ديناميكيًا
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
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
