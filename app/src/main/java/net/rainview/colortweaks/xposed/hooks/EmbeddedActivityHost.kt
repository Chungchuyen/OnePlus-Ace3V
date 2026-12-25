package net.rainview.colortweaks.xposed.hooks

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import android.util.Log
import io.github.libxposed.api.XposedModule
import com.quicktoolbox.kt.BuildConfig
import net.rainview.colortweaks.MainActivity
import net.rainview.colortweaks.ui.ScopeRegistry
import java.util.concurrent.atomic.AtomicBoolean

object EmbeddedActivityHost {
    private const val TAG = "ColorTweaks-Embed"
    private const val SETTINGS_PKG = "com.android.settings"
    private const val STUB_ACTIVITY_CLASS = "com.android.settings.SubSettings"
    const val EXTRA_EMBEDDED_ACTIVITY = "colortweaks_embedded_target"

    private val initialized = AtomicBoolean(false)
    private val prewarmed = AtomicBoolean(false)

    @Volatile
    private var cachedModuleResources: Resources? = null

    fun init(module: XposedModule) {
        if (!initialized.compareAndSet(false, true)) return

        runCatching {
            val newActivityMethod = Instrumentation::class.java.getDeclaredMethod(
                "newActivity",
                ClassLoader::class.java,
                String::class.java,
                Intent::class.java,
            )
            module.hook(newActivityMethod).intercept { chain ->
                val intent = chain.args[2] as? Intent
                val targetName = intent?.getStringExtra(EXTRA_EMBEDDED_ACTIVITY)
                if (targetName == MainActivity::class.java.name) {
                    runCatching {
                        return@intercept MainActivity::class.java
                            .getDeclaredConstructor()
                            .newInstance() as Activity
                    }.onFailure {
                        Log.e(TAG, "Failed to instantiate embedded MainActivity", it)
                    }
                }
                chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked Instrumentation.newActivity()")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook Instrumentation.newActivity()", it)
        }
    }

    fun getOrLoadModuleResources(context: Context): Resources? {
        cachedModuleResources?.let { return it }
        val appContext = context.applicationContext ?: context
        if (appContext.packageName == BuildConfig.APPLICATION_ID) return null
        return runCatching {
            appContext.packageManager.getResourcesForApplication(BuildConfig.APPLICATION_ID)
        }.getOrNull()?.also { cachedModuleResources = it }
    }

    fun prewarm(context: Context) {
        if (!prewarmed.compareAndSet(false, true)) return
        val appContext = context.applicationContext ?: context
        Thread({
            runCatching {
                getOrLoadModuleResources(appContext)
                ScopeRegistry.preload(appContext)
                val cl = EmbeddedActivityHost::class.java.classLoader
                if (cl != null) {
                    val preloadClasses = arrayOf(
                        "net.rainview.colortweaks.MainActivity",
                        "net.rainview.colortweaks.ui.screens.HomeScreenKt",
                        "net.rainview.colortweaks.ui.CouiPageKt",
                        "net.rainview.colortweaks.ui.FeatureRegistry",
                        "io.github.suqi8.coui.kmp.theme.COUIThemeKt",
                        "androidx.compose.ui.platform.ComposeView",
                        "androidx.compose.ui.platform.AndroidComposeView",
                    )
                    for (name in preloadClasses) {
                        runCatching { Class.forName(name, false, cl) }
                    }
                }
            }
        }, "ColorTweaks-Prewarm").apply {
            isDaemon = true
            start()
        }
    }

    fun startEmbedded(context: Context): Boolean {
        return runCatching {
            val hostActivity = findActivity(context)
            val intent = Intent().apply {
                setClassName(SETTINGS_PKG, STUB_ACTIVITY_CLASS)
                putExtra(EXTRA_EMBEDDED_ACTIVITY, MainActivity::class.java.name)
                if (hostActivity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            (hostActivity ?: context).startActivity(intent)
            true
        }.onFailure {
            Log.e(TAG, "Failed to start embedded MainActivity", it)
        }.getOrDefault(false)
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
