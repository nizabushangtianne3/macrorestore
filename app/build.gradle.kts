plugins {
    // AGP 9 自带 Kotlin 支持（built-in Kotlin），不再单独应用 kotlin-android；Compose 编译器与序列化插件仍要显式声明。
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.niza.macrorestore"
    // 37.1：Compose 1.13 要求至少 37.1；compileSdkMinor 是 AGP 9 表示小版本的方式。
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "dev.niza.macrorestore"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 不上架商店：release 也用 debug 钥匙签名，产物可直接安装。
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric 运行时自己下 android-all 镜像：本机指向阿里云，CI 用默认的 Maven Central；本机走代理时把代理参数转给测试 JVM。
        unitTests.all { test ->
            if (System.getenv("CI") != "true") test.systemProperty("robolectric.dependency.repo.url", "https://maven.aliyun.com/repository/public")
            listOf("https.proxyHost", "https.proxyPort", "http.proxyHost", "http.proxyPort").forEach { key ->
                System.getProperty(key)?.let { test.systemProperty(key, it) }
            }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

dependencies {
    val compose = platform(libs.compose.bom)
    implementation(compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.play.services.location)
    implementation(libs.play.services.wearable)
    implementation(libs.coroutines.play.services)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.beanshell)
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
