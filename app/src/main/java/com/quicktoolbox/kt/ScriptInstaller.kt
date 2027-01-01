package com.quicktoolbox.kt

import android.content.Context
import io.github.zopulus.coogle.CompanionInstaller
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import tw.fatminmin.xposed.minminguard.next.ZygiskBackendInstaller

/**
 * Chép scripts (tb.sh, fw.sh, backup/...) từ assets vào /data/adb/quick_toolbox_app bằng root.
 * Chỉ chép lại khi app được cài/cập nhật (so dấu .mark). Không thay đổi hệ thống ngoài thư mục này,
 * không cài module khởi động phụ trợ.
 */
object ScriptInstaller {
    const val DIR = "/data/adb/quick_toolbox_app"
    private const val CONF = "/data/adb/quick_toolbox"
    /** Lệnh chạy script bằng busybox của KernelSU nếu có (giống module gốc). */
    fun sh(file: String, args: String = ""): String =
        "B=sh; [ -x /data/adb/ksu/bin/busybox ] && B=\"/data/adb/ksu/bin/busybox sh\"; ASH_STANDALONE=1 \$B $DIR/$file $args"

    class Outcome(
        val rootOk: Boolean,
        val companionsUpdated: List<String> = emptyList(),
    )

    // Cổng chờ cho Bridge.exec: giao diện WebView hiện ngay khi mở app, còn
    // việc cài scripts chạy song song; lệnh root đầu tiên chờ cài xong mới chạy
    // (đúng thứ tự như trước, chỉ khác là không còn màn hình trống chờ su).
    @Volatile private var readyLatch = CountDownLatch(0)

    fun beginInstall() { readyLatch = CountDownLatch(1) }

    fun awaitReady() {
        try { readyLatch.await() } catch (_: InterruptedException) {}
    }

    fun ensure(ctx: Context): Outcome {
        try {
            val outcome = ensureInner(ctx)
            if (!outcome.rootOk) return outcome
            val updated = ensureCompanionModules(ctx)
            return if (updated.isEmpty()) outcome
            else Outcome(outcome.rootOk, updated)
        } finally {
            readyLatch.countDown()
        }
    }

    private fun ensureInner(ctx: Context): Outcome {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val mark = "${BuildConfig.VERSION_CODE}-${pi.lastUpdateTime}"
        // Dọn Boot Helper cũ đã hết nhiệm vụ; KernelSU gỡ module ở lần khởi động tiếp theo.
        val chk = RootShell.run(
            "rm -rf /data/adb/modules_update/quick_toolbox_boot; " +
                "[ -d /data/adb/modules/quick_toolbox_boot ] && touch /data/adb/modules/quick_toolbox_boot/remove; " +
                "[ \"\$(cat $DIR/.mark 2>/dev/null)\" = '$mark' ] && { echo ok; exit 0; }; echo need", 20000)
        if (chk.code == RootShell.NO_SU) return Outcome(false)
        if (chk.out.trim() == "ok") return Outcome(true)
        val stage = File(ctx.cacheDir, "stage")
        stage.deleteRecursively(); stage.mkdirs()
        copyAssets(ctx, "scripts", stage)
        File(ctx.filesDir, "update").deleteRecursively()
        File(ctx.filesDir, "update_new").deleteRecursively()
        val r = RootShell.run(
            "rm -rf $DIR && mkdir -p $DIR && cp -a '${stage.absolutePath}'/. $DIR/ && " +
                "chmod -R 755 $DIR && { restorecon -R $DIR 2>/dev/null; true; } && echo '$mark' > $DIR/.mark && echo ok", 60000)
        stage.deleteRecursively()
        return Outcome(r.out.trim() == "ok")
    }

    /** Tự cập nhật Coogle Companion và lõi chặn quảng cáo khi bản cài cũ hơn app. */
    fun ensureCompanionModules(ctx: Context): List<String> {
        val updated = mutableListOf<String>()
        val infos = try {
            KernelModuleManager.statusAll()
        } catch (_: Exception) {
            return updated
        }
        for (info in infos) {
            if (!info.needsUpdate) continue
            if (KernelModuleManager.moduleDisabled(ctx, info.id)) continue
            if (info.id == "coogle_companion") {
                // Payload dong trong APK nay cu hon/equal ban da cai va chua
                // dat revision yeu cau thi cai lai cung khong sua duoc gi:
                // bo qua de khong lap cai + cho reboot moi lan mo app.
                // Trang thai van bao "can cap nhat" that trong Companion.
                val shipped = CompanionInstaller.shippedPayloadRevision(ctx)
                if (shipped < BuildConfig.COMPANION_REVISION &&
                    shipped <= (info.payloadRevision ?: -1)
                ) continue
            }
            val ok = when (info.id) {
                "coogle_companion" -> runCatching {
                    CompanionInstaller.installPreservingFeatures(ctx)
                }.isSuccess
                "reminminguard_zygisk" -> installZygiskSync(ctx)
                else -> false
            }
            if (ok) updated.add(info.title)
        }
        return updated
    }

    /** ZygiskBackendInstaller.install chạy bất đồng bộ (callback về luồng chính): chờ tối đa 150 giây trên luồng nền. */
    private fun installZygiskSync(ctx: Context): Boolean {
        val latch = CountDownLatch(1)
        var ok = false
        try {
            ZygiskBackendInstaller.install(ctx) { result ->
                ok = result.success
                latch.countDown()
            }
            latch.await(150, TimeUnit.SECONDS)
        } catch (_: Exception) {
            return false
        }
        return ok
    }

    /** Chỉ chạy lại quy tắc chặn mạng nếu người dùng bật lưu trạng thái qua reboot. */
    fun bootCmd(): String =
        "[ -f $CONF/fw_persist ] || exit 0; [ -f $DIR/boot.sh ] || exit 0; " +
            "(setsid sh $DIR/boot.sh </dev/null >/dev/null 2>&1 &) ; exit 0"

    private fun copyAssets(ctx: Context, path: String, dest: File) {
        val list = ctx.assets.list(path) ?: return
        if (list.isEmpty()) { // là file
            dest.parentFile?.mkdirs()
            ctx.assets.open(path).use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            return
        }
        dest.mkdirs()
        for (n in list) copyAssets(ctx, "$path/$n", File(dest, n))
    }
}
