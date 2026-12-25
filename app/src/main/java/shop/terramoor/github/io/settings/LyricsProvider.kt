package shop.terramoor.github.io.settings

import android.content.pm.PackageManager

internal enum class LyricsProvider(
    val packageId: String,
    val title: Int = 0,
    val icon: Int = 0,
    val downloadPage: String,
) {
    UNIVERSAL(
        packageId = "io.github.andrealtb.coloroslyrics.provider.universal",
        downloadPage = "https://github.com/Andrea-lyz/ColorOS-Live-Lyrics-Providers/releases?q=universal-provider&expanded=true",
    );

    fun isInstalled(manager: PackageManager): Boolean = try {
        manager.getPackageInfo(packageId, PackageManager.PackageInfoFlags.of(0))
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
