# Msm TubeMate ProGuard / R8 Rules
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class com.msmmovin.tubemate.data.model.** { *; }
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
