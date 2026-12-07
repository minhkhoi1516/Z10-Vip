-dontwarn io.github.libxposed.**
-dontwarn org.luckypray.dexkit.**
-dontwarn com.materialkolor.**

-adaptresourcefilecontents META-INF/xposed/java_init.list

-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-keep class com.z10cam.xposed.camera.** { *; }
-keep class com.z10cam.core.model.** { *; }
-keep class com.z10cam.app.provider.CameraTelemetryProvider { *; }
-keep class io.github.libxposed.** { *; }
-keep class org.luckypray.dexkit.** { *; }

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep kotlinx.serialization generated serializers
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    public static kotlinx.serialization.KSerializer serializer(...);
}
