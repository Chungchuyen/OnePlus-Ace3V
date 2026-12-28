plugins {
    id("com.android.application")
    // Kotlin tích hợp sẵn trong AGP 9; chỉ cần plugin Compose compiler.
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.protobuf")
}

// Version lấy từ module.prop (nguồn duy nhất, giống VideoEngine):
// trước đây versionCode/versionName ghi cứng 70/1.6.9 nên APK chính
// không tăng version dù tag Release đã lên. Đọc thủ công bằng readText:
// trong Kotlin DSL, `java` là accessor của Java plugin nên
// `java.util.Properties()` không nhận diện được.
val modulePropLines = file("src/main/assets/scripts/module.prop").readText().lines()
fun propValue(key: String, default: String): String =
    modulePropLines.firstOrNull { it.startsWith("$key=") }?.substringAfter("=")?.trim() ?: default
val appVersionName = propValue("version", "v1.7.2").removePrefix("v")
val appVersionCode = propValue("versionCode", "73").toInt()

android {
    namespace = "com.quicktoolbox.kt"
    compileSdk = 37            // libxposed api 102 + COUI (ColorTweaks) yêu cầu minCompileSdk 37 (AGP 9.1 hỗ trợ chính thức)

    defaultConfig {
        applicationId = "com.oneplus.ace3v"
        minSdk = 31             // OnePlus Guard cần Android 12+
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        // Coogle gộp trong app: phiên bản upstream + revision module phụ trợ
        // (companionRevision trong version.properties của zopulus/coogle).
        buildConfigField("String", "COOGLE_VERSION", "\"1.6.1\"")
        buildConfigField("int", "COMPANION_REVISION", "15")
        // Máy ColorOS đều arm64: chỉ đóng gói libdexkit.so arm64-v8a,
        // bỏ armeabi-v7a/x86/x86_64 (~0,8 MB) khỏi APK.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        // Khoá ký cố định (PKCS12) để các lần build sau cài đè được lên nhau.
        create("qt") {
            storeFile = file("keystore/qt.p12")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("KEY_ALIAS") ?: ""
            keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true        // R8 thu gọn mã Compose/icons/thư viện
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("qt")
        }
        debug {
            signingConfig = signingConfigs.getByName("qt")
        }
    }

    lint {
        // Bật lint cho bản release nhưng không để cảnh báo cũ làm đỏ build:
        // checkReleaseBuilds=true đưa lintVital vào assembleRelease,
        // abortOnError=false + warningsAsErrors=false nên warning/error
        // thường chỉ nằm trong báo cáo lint. Rủi ro còn lại: lỗi lint mức
        // fatal (vd thiếu class) vẫn có thể làm lintVital đỏ ở lần CI đầu
        // và CI chậm hơn; đổi lại lỗi nghiêm trọng không lọt im lặng.
        checkReleaseBuilds = true
        abortOnError = false
        warningsAsErrors = false
        checkDependencies = false
    }

    buildFeatures {
        buildConfig = true
        compose = true
        prefab = true  // Dobby prefab cho companion Zygisk chặn quảng cáo
    }
    // Companion Zygisk chặn quảng cáo (cơ chế ReMinMinGuard, GPL-3.0):
    // native LSPlant đóng trong APK, app tự cài thành module root khi bấm.
    ndkVersion = "30.0.16248370"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }
    defaultConfig {
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++23", "-Os", "-ffunction-sections", "-fdata-sections")
                cFlags += listOf("-Os", "-ffunction-sections", "-fdata-sections")
                arguments += "-DANDROID_STL=c++_static"
            }
        }
    }
    androidResources {
        localeFilters += listOf("vi")  // app chỉ giữ tiếng Việt (2026-12-27); values/ mặc định làm fallback
        noCompress += "zip"  // assets/coogle-companion.zip: module phụ trợ KernelSU của Coogle
    }
    packaging {
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module", "/META-INF/proguard/**") }
        // Không giải nén .so khi cài: nạp trực tiếp từ APK, cài/mở nhanh hơn.
        jniLibs { useLegacyPackaging = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // AGP 9 built-in Kotlin: jvmTarget theo compileOptions ở trên (17).
}

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:3.25.5" }
    generateProtoTasks {
        all().forEach { task -> task.builtins { register("java") { option("lite") } } }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")  // BOM Compose dùng chung toàn app
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.12.3")  // theo Coogle

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    // Không còn Material 3: Guard/Fluid/FCMfix và component nền đều dùng
    // component COUI gốc (Text/Icon/Surface/Scaffold/Checkbox...).
    // Chỉ material-icons-core (0,8 MB) thay cho material-icons-extended (35,7 MB,
    // hơn 11.000 icon): 35 icon Rounded dùng thật đã chép vào
    // guard/ui/icons (Apache-2.0), phần còn lại nằm sẵn trong core.
    implementation("androidx.compose.material:material-icons-core")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("com.github.topjohnwu.libsu:core:6.0.0")

    // OnePlus Guard: OTA query & payload extraction
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.protobuf:protobuf-javalite:3.25.5")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("org.brotli:dec:0.1.2")

    // Module LSPosed gộp (FCMfix + ColorTweaks): API do LSPosed cấp lúc chạy.
    // ColorTweaks cần libxposed API 102 nên nâng cả bộ lên 102.
    compileOnly("io.github.libxposed:api:102.0.0")
    compileOnly("io.github.libxposed:annotation:1.0.0")
    implementation("io.github.libxposed:interface:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")

    // ColorTweaks + Coogle: COUI Compose + DexKit (tìm class/method trong ROM lúc chạy).
    // v1.3.9 nâng COUI 2.0.0 -> 2.3.0 (kiểu tối/vật liệu ColorOS 17, icon vẽ lại,
    // hiệu ứng nén); Kotlin 2.4.10 của project khớp badge thư viện, coui-blur
    // minSdk 33 đã có tools:overrideLibrary trong Manifest. DexKit giữ 2.3.0.
    implementation("org.luckypray:dexkit:2.3.0")
    implementation("io.github.suqi8.coui.kmp:coui-ui-android:2.3.0")
    implementation("io.github.suqi8.coui.kmp:coui-preference-android:2.3.0")
    implementation("io.github.suqi8.coui.kmp:coui-blur-android:2.3.0")
    implementation("io.github.suqi8.coui.kmp:coui-icons-android:2.3.0")

    // Lời bài hát Fluid Cloud (port từ Oneplus Guard v1.3.0, đúng version mẫu):
    // lõi Color-lyric + Lyricon + SuperLyric. DexKit giữ 2.3.0 của Coogle
    // (mẫu 2.2.0), OkHttp giữ 4.12 (mẫu 5.3.2, đã vá body!!/initialize).
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.0")
    implementation("io.github.proify.lyricon.lyric:model:0.1.70")
    implementation("io.github.proify.lyricon:subscriber:0.1.70")
    implementation("io.github.proify.lyricon:provider:0.1.70")
    implementation("com.github.HChenX:SuperLyricApi:4.0")  // jitpack đã có trong settings

    // Chặn quảng cáo: Dobby (prefab) + libc++ compileOnly theo bản gốc.
    implementation("io.github.vvb2060.ndk:dobby:1.2")
    compileOnly("org.lsposed.libcxx:libcxx-full:30.0.16248370")

    // Unit test logic thuần (trước đây có file test nhưng thiếu junit nên
    // testDebugUnitTest không biên dịch được). org.json thật thay stub
    // Android để test được JSONObject trên JVM.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
