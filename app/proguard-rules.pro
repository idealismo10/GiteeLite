# GiteeLite 混淆规则
# kotlinx.serialization 仅用 JsonElement API，无需保留 @Serializable 类。
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# AndroidSVG 通过反射访问部分内部结构，保持类不被裁剪。
-keep class com.caverock.androidsvg.** { *; }
