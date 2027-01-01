-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.gbz.spycamera.domain.** { *; }
-keep class com.gbz.spycamera.streaming.** { *; }
-dontwarn com.google.zxing.**
