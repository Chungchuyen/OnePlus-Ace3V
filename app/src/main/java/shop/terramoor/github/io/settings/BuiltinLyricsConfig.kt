package shop.terramoor.github.io.settings

import android.content.Context
import io.github.andrealtb.coloroslyrics.provider.universal.api.AppleMusicAuth
import android.content.Intent
import io.github.andrealtb.coloroslyrics.provider.universal.LyricsSourceConfigStore
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalAppIo
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalBindingStore
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalFeaturePrefs
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalSettingsConstants
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalSnapshotStore
import io.github.andrealtb.coloroslyrics.provider.universal.api.AppleMusicAuthState

/** App-side settings for the built-in lyrics provider. Only the system service receives updates. */
internal object BuiltinLyricsConfig {
    data class State(
        val officialAppleMusic: Boolean,
        val appleStorefront: String,
        val applePresetStorefront: String,
        val appleCustomStorefront: String,
        val appleLoggedIn: Boolean,
        val appleStatus: String,
        val qqLoginRevision: Long,
        val qqSessionSaved: Boolean,
        val sources: List<String>,
        val players: Set<String>,
        val providerMode: LyricsProviderMode,
        val externalNetworkFallback: Boolean,
        val fluidEnabled: Boolean,
    )

    fun install(context: Context) {
        val app = context.applicationContext
        UniversalFeaturePrefs.install(app)
        io.github.andrealtb.coloroslyrics.provider.universal.api.QQMusicSession.load = { QQMusicLoginStore.read(app) }
        UniversalAppIo.execute { syncAll(app) }
    }

    fun read(context: Context): State {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
        val apple = AppleMusicAuthState.current
        val provider = LyricsProviderMode.fromId(prefs.getString(UniversalSettingsConstants.KEY_PROVIDER_MODE, null))
        return State(
            officialAppleMusic = apple.official,
            appleStorefront = apple.storefrontOverride,
            applePresetStorefront = prefs.getString("apple_preset_region", null)
                ?: apple.storefrontOverride.takeIf { it in AppleMusicAuth.STOREFRONTS }.orEmpty(),
            appleCustomStorefront = prefs.getString("apple_custom_region", null)
                ?: apple.storefrontOverride.takeUnless { it in AppleMusicAuth.STOREFRONTS }.orEmpty(),
            appleLoggedIn = apple.mediaUserToken.isNotBlank(),
            appleStatus = apple.status,
            qqLoginRevision = QQMusicLoginStore.revision(app),
            qqSessionSaved = QQMusicLoginStore.read(app) != null,
            sources = LyricsSourceConfigStore.read(app),
            players = UniversalBindingStore.getBoundPackages(app),
            providerMode = provider,
            externalNetworkFallback = prefs.getBoolean(UniversalSettingsConstants.KEY_EXTERNAL_NETWORK_FALLBACK, false),
            fluidEnabled = prefs.getBoolean(KEY_FLUID_ENABLED, true),
        )
    }

    fun setBoolean(context: Context, key: String, value: Boolean) {
        val app = context.applicationContext
        val effective = if (key == UniversalSettingsConstants.KEY_AUTO_TRANSLATE) false else value
        app.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(key, effective).apply()
        UniversalAppIo.execute { pushSourceSettings(app) }
    }

    /**
     * Công tắc tổng Fluid Cloud: lưu phía app và gửi sang system_server để tắt
     * là dừng tìm lời mạng/ghi cache/overlay, không chỉ ẩn capsule ở SystemUI.
     */
    fun setFluidEnabled(context: Context, value: Boolean) {
        val app = context.applicationContext
        app.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FLUID_ENABLED, value).apply()
        UniversalAppIo.execute { pushSourceSettings(app) }
    }

    fun setSources(context: Context, values: List<String>) {
        val app = context.applicationContext
        LyricsSourceConfigStore.write(app, values)
        UniversalAppIo.execute { pushSourceSettings(app) }
    }

    fun setPlayers(context: Context, values: Set<String>) {
        val app = context.applicationContext
        UniversalBindingStore.saveBoundPackages(app, values)
    }

    fun setProviderMode(context: Context, mode: LyricsProviderMode) {
        if (!mode.selectable) return
        val app = context.applicationContext
        app.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(UniversalSettingsConstants.KEY_PROVIDER_MODE, mode.id).apply()
        UniversalAppIo.execute { pushSourceSettings(app) }
    }

    fun disabledLyriconProviders(context: Context): Set<String> = context
        .getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
        .getStringSet("disabled_lyricon_providers", emptySet()).orEmpty().toSet()

    fun setDisabledLyriconProviders(context: Context, disabled: Set<String>) {
        val app = context.applicationContext
        app.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet("disabled_lyricon_providers", disabled).apply()
        UniversalAppIo.execute { pushSourceSettings(app) }
    }

    fun setOfficialAppleMusic(context: Context, value: Boolean) =
        UniversalFeaturePrefs.updateAppleMusic(context) { it.copy(official = value) }

    fun setAppleRegion(context: Context, preset: String, custom: String) {
        val normalized = AppleMusicAuth.normalizeStorefront(custom)
        context.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("apple_preset_region", preset).putString("apple_custom_region", normalized).apply()
        UniversalFeaturePrefs.updateAppleMusic(context) { it.copy(storefrontOverride = normalized.ifEmpty { preset }) }
    }

    fun syncAll(context: Context) {
        val app = context.applicationContext
        val players = UniversalBindingStore.getBoundPackages(app)
        UniversalBindingStore.syncToSystem(app, players)
        pushSourceSettings(app)
        UniversalFeaturePrefs.pushToSystem(app)
        app.sendBroadcast(Intent(UniversalSnapshotStore.ACTION_REQUEST_SNAPSHOT).setPackage("android"))
    }

    private fun pushSourceSettings(context: Context) {
        val prefs = context.getSharedPreferences(UniversalSettingsConstants.PREFS_NAME, Context.MODE_PRIVATE)
        val settings = read(context)
        context.sendBroadcast(Intent(UniversalSnapshotStore.ACTION_UPDATE_SOURCE_CONFIG).apply {
            setPackage("android")
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(UniversalSnapshotStore.EXTRA_SOURCE_PRIORITY, LyricsSourceConfigStore.encode(settings.sources))
            putExtra(UniversalSnapshotStore.EXTRA_PROVIDER_MODE, settings.providerMode.id)
            putExtra(UniversalSnapshotStore.EXTRA_EXTERNAL_NETWORK_FALLBACK, settings.externalNetworkFallback)
            putExtra(EXTRA_FLUID_ENABLED, settings.fluidEnabled)
            putStringArrayListExtra("disabled_lyricon_providers", ArrayList(disabledLyriconProviders(context)))
            // Dịch lời đã bỏ: luôn báo tắt cho tiến trình hệ thống, không gửi cấu hình AI.
            putExtra(UniversalSnapshotStore.EXTRA_TRANSLATION_ENABLED, false)
            putExtra(UniversalSnapshotStore.EXTRA_AUTO_TRANSLATE_ENABLED, false)
            putExtra(UniversalSnapshotStore.EXTRA_AUTO_TRANSLATE_LANG, "auto")
            putExtra("prefer_word_timed", prefs.getBoolean("prefer_word_timed", true))
            putExtra(UniversalSnapshotStore.EXTRA_WORD_TIMING_ENABLED, UniversalSettingsConstants.WORD_TIMING_ENABLED)
            putExtra(UniversalSnapshotStore.EXTRA_CLOCK_LINE_FALLBACK_ENABLED, UniversalSettingsConstants.CLOCK_LINE_FALLBACK_ENABLED)
            putExtra(UniversalSnapshotStore.EXTRA_RAW_LYRIC_ENABLED, UniversalSettingsConstants.RAW_LYRIC_ENABLED)
            putExtra(UniversalSnapshotStore.EXTRA_DEBUG_ENABLED, UniversalSettingsConstants.DEBUG_ENABLED)
        })
    }

    const val KEY_FLUID_ENABLED = "fluid_enabled"
    const val EXTRA_FLUID_ENABLED = "extra_fluid_enabled"
}
