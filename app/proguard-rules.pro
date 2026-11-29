# kotlinx.serialization keeps its generated serializers by reflection from the @Serializable
# class's Companion, so R8 must not rename or strip either.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.hued.**$$serializer { *; }
-keepclassmembers class com.example.hued.models.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.hued.models.** {
    kotlinx.serialization.KSerializer serializer(...);
}
