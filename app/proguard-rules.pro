# Keep kotlinx.serialization & companion models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flowbench.companion.data.**$$serializer { *; }
-keepclassmembers class com.flowbench.companion.data.** {
    *** Companion;
}
