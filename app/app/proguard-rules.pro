# Keep kotlinx.serialization serializers for Gemini DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class to.volpa.youtubetldw.**$$serializer { *; }
-keepclassmembers class to.volpa.youtubetldw.** {
    *** Companion;
}
-keepclasseswithmembers class to.volpa.youtubetldw.** {
    kotlinx.serialization.KSerializer serializer(...);
}
