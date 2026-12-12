# Keep gomobile / libv2ray JNI bindings intact
-keep class libv2ray.** { *; }
-keep class go.** { *; }

# Keep hev-socks5-tunnel JNI class if enabled
-keep class com.v2camel.android.service.TProxyService {
    native <methods>;
}

# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.v2camel.android.**$$serializer { *; }
-keepclassmembers class com.v2camel.android.** {
    *** Companion;
}
-keepclasseswithmembers class com.v2camel.android.** {
    kotlinx.serialization.KSerializer serializer(...);
}
