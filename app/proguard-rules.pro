# Msm TubeMate ProGuard / R8 Rules
-keepattributes *Annotation*,EnclosingMethod,Signature,InnerClasses,JavascriptInterface
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keep class org.apache.commons.** { *; }
-dontwarn org.apache.commons.**
-keep class com.msmmovin.tubemate.data.model.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.JsonProperty <fields>;
    @com.fasterxml.jackson.annotation.JsonProperty <methods>;
    @com.fasterxml.jackson.annotation.JsonCreator <methods>;
}
