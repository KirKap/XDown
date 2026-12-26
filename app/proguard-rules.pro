# Keep kotlinx.serialization serializers for data classes saved to history.json
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.xdown.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.xdown.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
