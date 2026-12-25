plugins {
    // AGP 9.1.1: R8 9.1.x đọc được metadata Kotlin 2.4 (hết cảnh báo R8 của AGP 8.13),
    // hỗ trợ chính thức compileSdk 37. Kotlin do AGP tích hợp (built-in Kotlin):
    // KHÔNG áp plugin org.jetbrains.kotlin.android nữa; plugin compose 2.4.10
    // ở đây đồng thời chốt phiên bản Kotlin của toàn bộ build.
    id("com.android.application") version "9.1.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    // Lời bài hát Fluid Cloud: @Serializable trong lõi Color-lyric (cùng phiên bản Kotlin 2.4.10).
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.10" apply false
    // 0.9.4 lỗi BaseExtension với AGP 9; 0.10.1 là bản tương thích AGP 9/Gradle 9.
    id("com.google.protobuf") version "0.10.1" apply false
}
