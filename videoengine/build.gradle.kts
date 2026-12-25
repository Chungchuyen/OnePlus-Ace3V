plugins {
    id("com.android.application")
    // Kotlin tích hợp sẵn trong AGP 9, giống module app chính.
}

// Version đồng bộ theo app chính: nguồn duy nhất là module.prop
// (workflow cũng lấy tag Release từ file này, app chính cũng đồng bộ
// versionCode/versionName với file này). version= có chữ v ở đầu.
// Từ nay mỗi lần bump version app là VideoEngine tự lên theo, không sót.
// Đọc thủ công bằng readText: trong Kotlin DSL, `java` là accessor của
// Java plugin nên `java.util.Properties()` không nhận diện được.
val modulePropLines = file("../app/src/main/assets/scripts/module.prop").readText().lines()
fun propValue(key: String, default: String): String =
    modulePropLines.firstOrNull { it.startsWith("$key=") }?.substringAfter("=")?.trim() ?: default
val appVersionName = propValue("version", "v1.2.0").removePrefix("v")
val appVersionCode = propValue("versionCode", "21").toInt()

android {
    namespace = "com.quicktoolbox.kt.videoengine"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.oneplus.ace3v.videoengine"
        minSdk = 31
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        create("qt") {
            storeFile = file("../app/keystore/qt.p12")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("KEY_ALIAS") ?: ""
            keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("qt")
        }
        debug {
            signingConfig = signingConfigs.getByName("qt")
        }
    }

    lint {
        // Giống app chính: lint release chạy nhưng cảnh báo không làm đỏ
        // build; lỗi fatal của lintVital vẫn có thể đỏ (xem app/build.gradle.kts).
        checkReleaseBuilds = true
        abortOnError = false
        warningsAsErrors = false
        checkDependencies = false
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "vi")
    }

    packaging {
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module", "/META-INF/proguard/**") }
        // youtubedl-android cần giải nén Python/FFmpeg native payload khi cài.
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
}
