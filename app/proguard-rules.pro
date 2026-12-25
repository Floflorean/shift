# Keep kotlinx.serialization annotations and generated serializers for R8 release builds
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.floflorean.shift.data.**$$serializer { *; }
-keepclassmembers class com.floflorean.shift.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.floflorean.shift.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep FFmpegKit JNI callbacks and native bridge classes intact under R8 fullMode
-keep class com.arthenica.ffmpegkit.** { *; }
-keep class com.arthenica.smartexception.** { *; }
-dontwarn com.arthenica.ffmpegkit.**
-dontwarn com.arthenica.smartexception.**
