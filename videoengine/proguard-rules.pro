# youtubedl-android dùng reflection/Jackson và native payload; giữ nguyên API thư viện.
# Apache Commons Compress khởi tạo ZipExtraField bằng reflection: R8 rename/
# abstract hoá các class này làm YoutubeDL.init() chết
# ExceptionInInitializerError ở bản release, nên phải keep toàn bộ các
# thư viện phụ thuộc của youtubedl-android, không chỉ com.yausername.
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.tukaani.xz.** { *; }

-dontwarn com.yausername.**
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.**
-dontwarn org.tukaani.xz.**

-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes Exceptions

# Native payload (Python/FFmpeg) nạp qua JNI.
-keepclasseswithmembernames class * {
    native <methods>;
}
