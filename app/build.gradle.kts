import java.util.Properties

plugins {
    id("com.android.application")
    // AGP 9.4 built-in Kotlin，无需 org.jetbrains.kotlin.android。
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// 自更新目标仓库：CI 用 -PupdateRepo=owner/repo 注入，本地用 gradle.properties 的占位值。
val updateRepo: String = (project.findProperty("updateRepo") as? String)
    ?.takeIf { it.contains("/") && !it.startsWith("OWNER") }
    ?: "ZHAOSHANHE33/GhReleaseBoost"

android {
    namespace = "com.whale.releaseboost"
    // AGP 9 语法：Compose 1.13 / COUI-Kit 要求 compileSdk ≥ 37.1（minorApiLevel 1）。
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.whale.releaseboost"
        // 只支持 Android 16+：Live Update / ProgressStyle 是 API 36 原生能力，不背旧版本兼容包。
        // COUI 凝光视效全部需要 API 33/34+，minSdk 36 天然全开。
        minSdk = 36
        targetSdk = 37
        // CI 用 -PversionName / -PversionCode 注入；本地保留默认值。
        versionCode = (project.findProperty("versionCode") as? String)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("versionName") as? String) ?: "1.0.0"

        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // CI 生成并注入持久化签名密钥，保证每次 Release 签名一致，自更新才能覆盖安装。
    signingConfigs {
        create("release") {
            val f = rootProject.file("app/release-keystore.properties")
            if (f.exists()) {
                val p = Properties().apply { f.inputStream().use { load(it) } }
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // AGP 9 新 DSL：optimization 替代 isMinifyEnabled/isShrinkResources。
            optimization {
                enable = true
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (rootProject.file("app/release-keystore.properties").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    // Compose 1.13 基线（COUI-Kit 要求），BOM 对齐 2026.12.00。
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.9.1")

    // COUI-Kit 17.0.3 正式版（Maven Central）：与财联社电报同款核心库配方（原生 CouiTheme + 悬浮底栏），
    // 不使用 coui-material3 适配层与 Coui.initialize（其在 ColorOS 17 上会导致启动闪退）。
    // coui-icons 与核心库同版本：提供 ColorOS 风格的搜索/扫码/关闭/设置/删除等图标。
    implementation("io.github.itoseo:coui:17.0.3")
    implementation("io.github.itoseo:coui-icons:17.0.3")

    // 网络：OkHttp + kotlinx.serialization，独立客户端，不复用任何其它应用的拦截器。
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // 扫码填链接：CameraX 取帧 + ZXing 解码，比 ML Kit 轻量得多，无需 Google Play 服务。
    val cameraxVersion = "1.3.4"
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("com.google.zxing:core:3.5.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
