# kotlinx.serialization 的 DTO 通过反射访问构造器，保留其序列化器。
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.whale.releaseboost.**$$serializer { *; }
-keepclassmembers class com.whale.releaseboost.** {
    *** Companion;
}
-keepclasseswithmembers class com.whale.releaseboost.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# COUI-Kit：Compose 编译器生成的实现与主题反射不能裁剪，否则运行时 NoClassDefFoundError 闪退。
-keep class com.itos.coui.** { *; }
-keep class ** extends com.itos.coui.** { *; }
-dontwarn com.itos.coui.**

# OkHttp 的可选依赖
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
