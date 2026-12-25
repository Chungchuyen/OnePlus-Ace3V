# Giữ thông tin cần cho reflection/generics + stack trace dễ đọc
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,Exceptions
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# AGP 9.1/R8 mặc định dồn class về package gốc (repackage): tắt để tên class
# hook LSPosed + các class tham chiếu bằng chuỗi giữ nguyên như các bản trước.
-dontrepackage

# Chỉ giữ nguyên tên các class được mở/tham chiếu bằng chuỗi (Bridge dùng
# setClassName); activity/service/receiver trong manifest đã được AGP tự giữ.
# Phần còn lại của app (Guard UI/OTA...) để R8 thu gọn/đổi tên như thư viện.
-keep class com.quicktoolbox.kt.guard.GuardActivity { *; }
-keep class com.kooritea.fcmfix.MainActivity { *; }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# libsu (root shell)
-keep class com.topjohnwu.superuser.** { *; }

# Protobuf lite: tìm field theo tên bằng reflection
-keep class chromeos_update_engine.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }

# Enum dùng valueOf()/values()
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }

# Thư viện nén có phụ thuộc tuỳ chọn không đi kèm
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.osgi.**
-dontwarn javax.annotation.**
-dontwarn org.tukaani.xz.**
-dontwarn org.brotli.dec.**

# FCMfix ColorOS: code hook chạy trong system_server và com.oplus.battery, giữ nguyên
# tên/không xoá để hành vi hook và log module giống bản debug (rule gốc của upstream).
-keep class com.kooritea.fcmfix.XposedMain { *; }
-keep class com.kooritea.fcmfix.xposed.** { *; }
-keep class com.kooritea.fcmfix.libxposed.** { *; }
-keep class com.kooritea.fcmfix.util.** { *; }
-keep class io.github.libxposed.** { *; }
-dontwarn io.github.libxposed.api.**

# ColorTweaks: entry hook + class được tham chiếu bằng tên chuỗi (EmbeddedActivityHost)
-dontwarn io.github.libxposed.annotation.**
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-keep class net.rainview.colortweaks.MainActivity { *; }
-keep class net.rainview.colortweaks.ui.screens.HomeScreenKt { *; }
-keep class net.rainview.colortweaks.ui.CouiPageKt { *; }
-keep class net.rainview.colortweaks.ui.FeatureRegistry { *; }
-keep class net.rainview.colortweaks.xposed.** { *; }
-keep class org.luckypray.dexkit.** { *; }

# Coogle: entry hook thứ ba + toàn bộ package hook/UI giữ nguyên tên như
# FCMfix/ColorTweaks (hook tham chiếu class bằng chuỗi, DexKit tìm target lúc chạy).
-keep class io.github.zopulus.coogle.CoogleModule { public <init>(); }
-keep class io.github.zopulus.coogle.** { *; }
-keep class io.github.libxposed.service.CoogleXposedProvider { *; }

# Lời bài hát Fluid Cloud (Color-lyric port từ Oneplus Guard v1.3.0): entry hook
# thứ tư + toàn bộ lõi giữ nguyên tên như mẫu (hook/DexKit/HLE pack tham chiếu
# class bằng chuỗi; provider/service/receiver trong manifest đã được AGP giữ).
-keep class shop.terramoor.github.io.ColorLyricModule { *; }
-keep class shop.terramoor.github.io.systemui.** { *; }
-keep class shop.terramoor.github.io.lyrics.** { *; }
-keep class shop.terramoor.github.io.diagnostics.** { *; }
-keep class shop.terramoor.github.io.settings.** { *; }
-keep class io.github.andrealtb.coloroslyrics.** { *; }
-keep class io.github.proify.lyricon.** { *; }
-keep class com.juren233.hyperlyricsenhanced.** { *; }
-keep class com.hchen.superlyricapi.** { *; }
-keep class io.github.libxposed.service.TrustedXposedProvider { *; }
-dontwarn org.luckypray.dexkit.**
-dontwarn android.os.ServiceManager
# HLE provider pack (DEX upstream) liên kết ABI gốc theo tên class:
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.BuildersKt { *; }
-keep class kotlinx.coroutines.CompletableJob { *; }
-keep class kotlinx.coroutines.CoroutineDispatcher { *; }
-keep class kotlinx.coroutines.CoroutineScope { *; }
-keep class kotlinx.coroutines.CoroutineScopeKt { *; }
-keep class kotlinx.coroutines.CoroutineStart { *; }
-keep class kotlinx.coroutines.DelayKt { *; }
-keep class kotlinx.coroutines.Dispatchers { *; }
-keep class kotlinx.coroutines.Job { *; }
-keep class kotlinx.coroutines.Job$DefaultImpls { *; }
-keep class kotlinx.coroutines.SupervisorKt { *; }
-keep class kotlinx.serialization.** { *; }

# Chặn quảng cáo (ReMinMinGuard): bridge được native LSPlant gọi theo tên
# class/method, entry hệ thống đọc từ java_init.list — giữ nguyên tên.
-keep class tw.fatminmin.xposed.minminguard.next.** { *; }

# Log bản release: cắt v/d/i, giữ w/e để còn chẩn đoán lỗi hook/trên máy.
# Chỉ bỏ lời gọi Log; không đổi quy tắc giữ tên class hook ở trên.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
