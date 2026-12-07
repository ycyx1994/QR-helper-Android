import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// ---- P0-2 签名口令外迁 ----
// 为什么：storePassword/keyPassword 曾硬编码在本文件并进入 git 历史，必须外迁并轮换。
// 取值顺序：仓库根 keystore.properties（已 .gitignore，不入库）→ 环境变量；
// 两个来源都缺失时不配置 release 签名，保证构建绝不静默回落到弱口令。
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingSecret(propKey: String, envKey: String): String? =
    keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStorePassword = signingSecret("storePassword", "QRHELPER_STORE_PASSWORD")
val releaseKeyPassword = signingSecret("keyPassword", "QRHELPER_KEY_PASSWORD")
val hasReleaseSigning = releaseStorePassword != null && releaseKeyPassword != null

android {
    namespace = "io.github.ycyx1994.qrhelper"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.ycyx1994.qrhelper"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // P0-2：口令来自 keystore.properties / 环境变量；取不到就不创建 release 签名配置
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file("keystore/qrhelper-release.jks")
                storePassword = releaseStorePassword
                keyAlias = "qrhelper"
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            // P1-10：release 开启 R8 代码压缩与资源收缩
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 仅当取到口令（见文件顶部）才挂签名配置；否则产出未签名包而不是弱口令签名包
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)

    debugImplementation(libs.androidx.ui.tooling)
}
