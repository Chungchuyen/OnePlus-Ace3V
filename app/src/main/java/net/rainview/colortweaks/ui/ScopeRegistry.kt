package net.rainview.colortweaks.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.PrefKeys
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class Route {
    Home,
    SettingsScope,
    SystemFrameworkSettings,
    InxLocker,
    Downloads,
    LuckyTool,
    ModuleSettings,
    OpenSourceCredits,
    Maintenance,
    StatusBarHider,
    AdBlock,
    Companions,
}

data class ScopeAppSpec(
    val packageName: String,
    @param:StringRes val fallbackNameRes: Int,
    val route: Route,
)

data class ResolvedScopeApp(
    val spec: ScopeAppSpec,
    val displayName: String,
    val versionName: String?,
    val icon: ImageBitmap?,
    val installed: Boolean,
)

object ScopeRegistry {
    val scopes: List<ScopeAppSpec> = listOf(
        ScopeAppSpec(
            packageName = PrefKeys.SETTINGS_PKG,
            fallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
        ),
        ScopeAppSpec(
            packageName = "com.android.packageinstaller",
            fallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
        ),
        ScopeAppSpec(
            packageName = PrefKeys.SYSTEM_FRAMEWORK_PKG,
            fallbackNameRes = R.string.ct_scope_sys_name,
            route = Route.SystemFrameworkSettings,
        ),
    )

    private val resolvedCache = ConcurrentHashMap<String, ResolvedScopeApp>()

    fun preload(context: Context) {
        val appContext = context.applicationContext ?: context
        scopes.forEach { spec ->
            resolve(appContext, spec)
        }
    }

    fun isScopeEnabled(packageName: String, activeScopes: Set<String>?): Boolean {
        if (activeScopes == null) return true
        return if (packageName == PrefKeys.SYSTEM_FRAMEWORK_PKG) {
            PrefKeys.SYSTEM_FRAMEWORK_PKG in activeScopes || "system" in activeScopes
        } else {
            packageName in activeScopes
        }
    }

    fun resolveAllSorted(
        context: Context,
        activeScopes: Set<String>? = null,
    ): List<ResolvedScopeApp> {
        val collator = Collator.getInstance(Locale.getDefault())
        return scopes
            .asSequence()
            .filter { isScopeEnabled(it.packageName, activeScopes) }
            .map { resolve(context, it) }
            .filter { it.installed }
            .sortedWith { a, b ->
                val aIsSystem = a.spec.packageName == PrefKeys.SYSTEM_FRAMEWORK_PKG
                val bIsSystem = b.spec.packageName == PrefKeys.SYSTEM_FRAMEWORK_PKG
                when {
                    aIsSystem != bIsSystem -> if (aIsSystem) -1 else 1
                    else -> collator.compare(a.displayName, b.displayName)
                }
            }
            .toList()
    }

    fun resolveLabel(
        context: Context,
        packageName: String,
        @StringRes fallbackRes: Int,
    ): String {
        val pm = context.packageManager
        return runCatching {
            val info = packageInfo(pm, packageName)
            info.applicationInfo?.loadLabel(pm)?.toString()
        }.getOrNull() ?: context.getString(fallbackRes)
    }

    fun resolve(context: Context, spec: ScopeAppSpec): ResolvedScopeApp {
        resolvedCache[spec.packageName]?.let { return it }
        val pm = context.packageManager
        val resolved = try {
            val info = packageInfo(pm, spec.packageName)
            val appInfo = info.applicationInfo
            val isAvailable = appInfo != null &&
                (appInfo.flags and ApplicationInfo.FLAG_INSTALLED) != 0 &&
                appInfo.enabled
            // Mục InxLocker mượn gói trình cài đặt hệ thống làm neo phạm vi nhưng hiện tên riêng.
            val label = if (spec.route == Route.InxLocker) {
                context.getString(spec.fallbackNameRes)
            } else {
                appInfo?.loadLabel(pm)?.toString() ?: context.getString(spec.fallbackNameRes)
            }
            val iconBitmap = appInfo?.loadIcon(pm)?.toImageBitmap()
            ResolvedScopeApp(
                spec = spec,
                displayName = label,
                versionName = info.versionName,
                icon = iconBitmap,
                installed = isAvailable,
            )
        } catch (_: Throwable) {
            ResolvedScopeApp(
                spec = spec,
                displayName = context.getString(spec.fallbackNameRes),
                versionName = null,
                icon = null,
                installed = false,
            )
        }
        resolvedCache[spec.packageName] = resolved
        return resolved
    }

    private fun packageInfo(pm: PackageManager, packageName: String) =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }

    private fun Drawable.toImageBitmap(): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null) {
            return bitmap.asImageBitmap()
        }
        val width = intrinsicWidth.takeIf { it > 0 } ?: 96
        val height = intrinsicHeight.takeIf { it > 0 } ?: 96
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bmp.asImageBitmap()
    }
}
