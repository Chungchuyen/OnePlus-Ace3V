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
 * trừ module khởi động nhỏ (xem ensureBootHelper).
 */
object ScriptInstaller {
    const val DIR = "/data/adb/quick_toolbox_app"
    private const val CONF = "/data/adb/quick_toolbox"
    private const val BOOT_MOD = "/data/adb/modules/quick_toolbox_boot"
    const val BOOT_MODULE_ID = "quick_toolbox_boot"
    private const val PREFS = "kernel_modules"
    private const val KEY_BOOT_DISABLED = "boot_helper_disabled"

    /** module.prop Boot Helper: version luôn theo app, tên dạng "OnePlus Ace3V - <2 từ>". */
    fun bootModuleProp(): String =
        "id=$BOOT_MODULE_ID\n" +
            "name=OnePlus Ace3V - Boot Helper\n" +
            "version=v${BuildConfig.VERSION_NAME}\n" +
            "versionCode=${BuildConfig.VERSION_CODE}\n" +
            "author=Nguyễn Chung\n" +
            "description=Mô-đun nhỏ do app OnePlus Ace3V tạo: chỉ áp dụng cấu hình LSPosed đã khôi phục khi khởi động (post-fs-data). Có thể xoá nếu không dùng khôi phục LSPosed.\n"

    fun bootHelperDisabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BOOT_DISABLED, false)

    fun setBootHelperDisabled(ctx: Context, disabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BOOT_DISABLED, disabled).apply()
    }

    /** Lệnh shell: module Boot Helper đã đúng tên/version app chưa (0 = đúng). */
    private fun bootUpToDateCmd(): String =
        "grep -Fqx 'name=OnePlus Ace3V - Boot Helper' $BOOT_MOD/module.prop 2>/dev/null && " +
            "grep -Fqx 'versionCode=${BuildConfig.VERSION_CODE}' $BOOT_MOD/module.prop 2>/dev/null && " +
            "[ -f $BOOT_MOD/post-fs-data.sh ] && [ ! -f $BOOT_MOD/remove ]"

    /** Ghi đè module.prop + script Boot Helper ngay, không cần xoá tay/khởi động lại. */
    fun installBootHelper(ctx: Context): Boolean =
        installBootHelperDetailed(ctx) != BootHelperInstall.FAILED

    /** Kết quả cài Boot Helper: vừa tạo mới, hay đã có và chỉ ghi đè lên version app. */
    enum class BootHelperInstall { CREATED, UPDATED, FAILED }

    /**
     * Như [installBootHelper] nhưng phân biệt tạo mới với cập nhật: helper
     * chưa từng có (chưa có module.prop) thì CREATED, đã có thì UPDATED.
     * Phân biệt này để toast lúc mở app chỉ hiện khi tạo mới thật — cập nhật
     * version mỗi lần cài app mới không hiện toast nữa.
     */
    fun installBootHelperDetailed(ctx: Context): BootHelperInstall {
        setBootHelperDisabled(ctx, false)
        val stage = File(ctx.cacheDir, "boot_module.prop")
        stage.writeText(bootModuleProp())
        val r = RootShell.run(
            "[ -d /data/adb/modules ] || exit 1; [ -f $BOOT_MOD/module.prop ] && H=updated || H=created; mkdir -p $BOOT_MOD && " +
                "cp '${stage.absolutePath}' $BOOT_MOD/module.prop && " +
                "cp $DIR/boot/post-fs-data.sh $BOOT_MOD/post-fs-data.sh && " +
                "chmod 755 $BOOT_MOD/post-fs-data.sh && rm -f $BOOT_MOD/remove && echo \$H", 20000)
        stage.delete()
        return when (r.out.trim()) {
            "created" -> BootHelperInstall.CREATED
            "updated" -> BootHelperInstall.UPDATED
            else -> BootHelperInstall.FAILED
        }
    }

    /** Lệnh chạy script bằng busybox của KernelSU nếu có (giống module gốc). */
    fun sh(file: String, args: String = ""): String =
        "B=sh; [ -x /data/adb/ksu/bin/busybox ] && B=\"/data/adb/ksu/bin/busybox sh\"; ASH_STANDALONE=1 \$B $DIR/$file $args"

    class Outcome(
        val rootOk: Boolean,
        val bootHelperCreated: Boolean,
        // Module KernelSU (trừ Boot Helper) vừa tự cập nhật lên version app
        // khi mở app; cần khởi động lại máy để áp dụng.
        val companionsUpdated: List<String> = emptyList(),
        // Boot Helper đã có và vừa được ghi đè lên version app (không phải
        // tạo mới): đường này không hiện toast lúc mở app.
        val bootHelperUpdated: Boolean = false,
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
            else Outcome(outcome.rootOk, outcome.bootHelperCreated, updated, outcome.bootHelperUpdated)
        } finally {
            readyLatch.countDown()
        }
    }

    private fun ensureInner(ctx: Context): Outcome {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val mark = "${BuildConfig.VERSION_CODE}-${pi.lastUpdateTime}"
        // Một lệnh su duy nhất cho đường thường (scripts đã cài + kiểm tra/tạo
        // module boot helper), thay cho hai lệnh su nối tiếp như trước.
        val chk = RootShell.run(
            "[ \"\$(cat $DIR/.mark 2>/dev/null)\" = '$mark' ] || { echo need; exit 0; }; " +
                "[ -d /data/adb/modules/quick_toolbox ] && { echo ok; exit 0; }; " +
                "[ -d /data/adb/modules ] || { echo ok; exit 0; }; " +
                "{ ${bootUpToDateCmd()}; } && { echo ok; exit 0; }; echo needboot", 20000)
        if (chk.code == RootShell.NO_SU) return Outcome(false, false)
        val chkOut = chk.out.trim()
        if (chkOut == "ok") return Outcome(true, false)
        // Scripts đã đúng bản nhưng Boot Helper cũ/thiếu (vd helper cũ tên
        // khác hoặc versionCode cũ): ghi đè tên + version theo app luôn, trừ
        // khi người dùng đã xoá trong Companion. Phân biệt tạo mới với cập
        // nhật để toast chỉ hiện khi tạo mới thật.
        if (chkOut == "needboot") {
            if (bootHelperDisabled(ctx)) return Outcome(true, false)
            return when (installBootHelperDetailed(ctx)) {
                BootHelperInstall.CREATED -> Outcome(true, true)
                BootHelperInstall.UPDATED -> Outcome(true, false, bootHelperUpdated = true)
                BootHelperInstall.FAILED -> Outcome(true, false)
            }
        }
        // "need" (chưa cài/cũ) hoặc kiểm tra lỗi/timeout: thử cài lại như trước.
        run {
            val stage = File(ctx.cacheDir, "stage")
            stage.deleteRecursively(); stage.mkdirs()
            copyAssets(ctx, "scripts", stage)
            // Dọn overlay zip cập nhật cũ (tính năng đã bỏ v1.5.1).
            File(ctx.filesDir, "update").deleteRecursively()
            File(ctx.filesDir, "update_new").deleteRecursively()
            val r = RootShell.run(
                "rm -rf $DIR && mkdir -p $DIR && cp -a '${stage.absolutePath}'/. $DIR/ && " +
                    "chmod -R 755 $DIR && { restorecon -R $DIR 2>/dev/null; true; } && echo '$mark' > $DIR/.mark && echo ok", 60000)
            stage.deleteRecursively()
            if (r.out.trim() != "ok") return Outcome(false, false)
        }
        // Chỉ đường vừa cài lại scripts mới cần lệnh su thứ hai cho boot helper.
        if (bootHelperDisabled(ctx)) return Outcome(true, false)
        return when (ensureBootHelper(ctx)) {
            BootHelperInstall.CREATED -> Outcome(true, true)
            BootHelperInstall.UPDATED -> Outcome(true, false, bootHelperUpdated = true)
            else -> Outcome(true, false)
        }
    }

    /**
     * Cần để áp dụng cấu hình LSPosed đã khôi phục TRƯỚC khi LSPosed khởi động (post-fs-data chỉ chạy từ module).
     * Chỉ tạo khi helper chưa có hoặc đã cũ. Trả CREATED nếu vừa tạo mới,
     * UPDATED nếu đã có và chỉ ghi đè version, FAILED nếu không cài được,
     * null nếu helper đã đủ mới / không cần cài.
     * (Câu kiểm tra module gốc cũ bên dưới là chốt chết trên máy hiện tại —
     * module đó không còn tồn tại — nhưng giữ nguyên để không đổi hành vi
     * nếu máy nào đó vẫn còn module cũ.)
     */
    private fun ensureBootHelper(ctx: Context): BootHelperInstall? {
        val r = RootShell.run(
            "[ -d /data/adb/modules/quick_toolbox ] && { echo skip; exit 0; }; " +
                "{ ${bootUpToDateCmd()}; } && { echo ok; exit 0; }; echo needboot", 20000)
        if (r.out.trim() != "needboot") return null
        return installBootHelperDetailed(ctx)
    }

    /**
     * Tự cập nhật Coogle Companion và lõi chặn quảng cáo khi bản cài cũ hơn
     * app — mở rộng cơ chế tự cập nhật của Boot Helper sang cả 2 module còn
     * lại, chép đúng pattern của nó: chỉ cập nhật khi module ĐÃ CÀI và
     * versionCode < versionCode app (KernelModuleManager.needsUpdate), dùng
     * đúng hàm cài của từng module (ghi đè module.prop + payload theo version
     * app, giữ nguyên cấu hình Hey Google/Android Auto của Coogle), module
     * cập nhật xong chờ khởi động lại máy mới áp dụng. Module nào người dùng
     * đã xoá thì không tự tạo lại/cập nhật. Chạy trên luồng nền của ensure()
     * (mở app). Trả về tên các module vừa cập nhật.
     */
    fun ensureCompanionModules(ctx: Context): List<String> {
        val updated = mutableListOf<String>()
        val infos = try {
            KernelModuleManager.statusAll()
        } catch (_: Exception) {
            return updated
        }
        for (info in infos) {
            if (info.id == BOOT_MODULE_ID) continue // Boot Helper đã xử lý ở ensureInner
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

    /** Lệnh kiểm tra nhanh: có cờ nào cần chạy lúc khởi động không (dùng cho BootReceiver). */
    fun bootCmd(): String =
        "[ -f $CONF/fw_persist ] || [ -f $CONF/auto_backup ] || exit 0; [ -f $DIR/boot.sh ] || exit 0; " +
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
