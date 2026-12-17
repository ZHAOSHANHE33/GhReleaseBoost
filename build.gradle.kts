plugins {
    // 对齐 COUI-Kit 17.0.1 基线：AGP 9.4.1 built-in Kotlin（不再需要 kotlin.android 插件）。
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.20" apply false
}
