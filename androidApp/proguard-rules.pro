# Keep Kotlin serialization metadata and generated serializers.
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keep,includedescriptorclasses class com.voidalliances.** { *; }

# Keep renderers and model classes used by GL/render pipeline.
-keep class com.voidalliances.app.render.** { *; }
-keep class com.voidalliances.app.ota.** { *; }
-keep class com.voidalliances.core.** { *; }
