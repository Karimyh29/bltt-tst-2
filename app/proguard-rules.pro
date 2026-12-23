# قواعد ProGuard المخصصة للمشروع
# تم تعطيل التصغير (minifyEnabled false) في build.gradle حالياً
# هذا الملف يبقى جاهزاً لأي تعديل مستقبلي

-keepattributes *Annotation*
-keep class com.karimyh29.bltttst2.** { *; }