package io.github.andrealtb.coloroslyrics.provider.universal

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.AtomicFile

import org.json.JSONArray
import java.io.File

object UniversalBindingStore {
    private const val PREFS_NAME = "universal_bindings"
    private const val KEY_BOUND_PACKAGES = "bound_packages"
    private const val KEY_FIRST_INIT = "first_init"
    private var lastBindingText: String? = null

    private val DEFAULT_MUSIC_PACKAGES = setOf(
        "com.salt.music",
        "com.apple.android.music",
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "app.rvx.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "com.zing.mp3",
        "ht.nct",
        "com.soundcloud.android",
        "com.heytap.music",
        "com.oppo.music",
        "com.deezer.android.app",
        "com.aspiro.tidal",
        "org.videolan.vlc",
        "in.krosbits.musicolet",
        "com.amazon.mp3",
        "org.akanework.gramophone",
        "app.symfonik.music.player",
        "remix.myplayer",
        "com.maxmpz.audioplayer",
        "ink.trantor.coneplayer",
        "ink.trantor.coneplayer.gp",
        "ink.trantor.coneplayer.go",
        "cn.wenyu.bodian",
        "com.kugou.android",
        "com.kugou.android.lite",
        "cn.kuwo.player",
        "cn.kuwo.kwmusiccar",
        "cmccwm.mobilemusic",
        "com.miui.player",
        "com.netease.cloudmusic",
        "com.hihonor.cloudmusic",
        "com.tencent.qqmusic",
        "com.luna.music",
        "com.breezy.music",
        "cn.toside.music.mobile",
        "com.lxwalnut.music.mobile"
    )

    fun getBoundPackages(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_FIRST_INIT, false)) {
            val pm = context.packageManager
            val knownInstalled = DEFAULT_MUSIC_PACKAGES.filter { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            }.toSet()
            // API publishers such as Flamingo may use a variant-specific package name.
            val apiPublishers = runCatching {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
                    .filter { it.metaData?.getBoolean("superlyricapi") == true }
                    .mapTo(mutableSetOf()) { it.packageName }
            }.getOrDefault(emptySet())
            val installed = (knownInstalled + apiPublishers).let(PlayerBindingPolicy::sanitize)
            prefs.edit()
                .putBoolean(KEY_FIRST_INIT, true)
                .putStringSet(KEY_BOUND_PACKAGES, installed)
                .apply()
            return installed
        }
        val stored = prefs.getStringSet(KEY_BOUND_PACKAGES, emptySet()) ?: emptySet()
        // If existing users had an older smaller default list, merge newly supported installed players once.
        val merged = if (!prefs.getBoolean("v3_music_merge", false)) {
            val pm = context.packageManager
            val newlyKnown = DEFAULT_MUSIC_PACKAGES.filter { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            }
            val combined = (stored + newlyKnown).let(PlayerBindingPolicy::sanitize)
            prefs.edit()
                .putBoolean("v3_music_merge", true)
                .putStringSet(KEY_BOUND_PACKAGES, combined)
                .apply()
            combined
        } else {
            val sanitized = PlayerBindingPolicy.sanitize(stored)
            if (sanitized != stored) {
                prefs.edit().putStringSet(KEY_BOUND_PACKAGES, sanitized).apply()
            }
            sanitized
        }
        return merged
    }

    fun saveBoundPackages(context: Context, packages: Set<String>) {
        val appContext = context.applicationContext
        val sanitized = PlayerBindingPolicy.sanitize(packages).toSet()
        UniversalAppIo.execute {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FIRST_INIT, true)
                // Người dùng đã chọn tay (kể cả bỏ hết): không để merge mặc định
                // một lần sau này hồi sinh danh sách đã bỏ chọn.
                .putBoolean("v3_music_merge", true)
                .putStringSet(KEY_BOUND_PACKAGES, sanitized)
                .apply()
            syncToSystem(appContext, sanitized)
        }
    }

    fun syncToSystem(context: Context, packages: Set<String>) {
        persistAppBindingFile(context, packages)
        val intent = Intent(UniversalSnapshotStore.ACTION_UPDATE_PLAYER_BINDINGS).apply {
            putStringArrayListExtra(UniversalSnapshotStore.EXTRA_BOUND_PACKAGES, ArrayList(packages))
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        val sent = UniversalBindingBroadcast.send(context, Intent(intent).setPackage("android"))
        UniversalDiagnostics.bindingBroadcastSent(
            packages.size,
            "system_server",
            sent.isSuccess,
            sent.exceptionOrNull()?.javaClass?.simpleName
        )
    }
    fun persistAppBindingFile(context: Context, packages: Set<String>) {
        val sanitized = PlayerBindingPolicy.sanitize(packages)
        runCatching {
            val file = File(context.filesDir, APP_BINDING_FILE_NAME)
            val text = JSONArray(sanitized.sorted()).toString()
            if (text == lastBindingText && file.isFile) return@runCatching
            file.parentFile?.mkdirs()
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try {
                stream.write(text.toByteArray(Charsets.UTF_8))
                atomic.finishWrite(stream)
                lastBindingText = text
            } catch (error: Throwable) {
                atomic.failWrite(stream)
                throw error
            }
        }
    }

    const val APP_BINDING_FILE_NAME = "universal_bound_packages.json"
}
