# Keep Kotlin metadata and serialization descriptors.
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions, RuntimeVisibleAnnotations

# kotlinx.serialization
-keep class kotlinx.serialization.** { *; }
-keep class kotlinx.serialization.internal.** { *; }
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class * {
    public static ** Companion;
}
-keepclassmembers class *$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.voidalliances.** { *; }

# Keep app/render/core models and renderers.
-keep class com.voidalliances.app.** { *; }
-keep class com.voidalliances.core.** { *; }

# Preserve GL shader sources, renderer state and texture providers in release.
-keepclassmembers class com.voidalliances.app.render.** { *; }
-keep class com.voidalliances.app.render.Shaders { *; }
-keepattributes SourceFile,LineNumberTable
