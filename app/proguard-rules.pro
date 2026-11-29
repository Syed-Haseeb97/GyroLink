-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gyrolink.app.data.**$$serializer { *; }
-keepclassmembers class com.gyrolink.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.gyrolink.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
