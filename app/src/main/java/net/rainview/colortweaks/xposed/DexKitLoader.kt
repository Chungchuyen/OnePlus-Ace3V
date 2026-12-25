package net.rainview.colortweaks.xposed

import android.util.Log
import dalvik.system.BaseDexClassLoader
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.DexKitBridge

object DexKitLoader {
    private const val TAG = "ColorTweaks-DexKit"

    @Volatile
    private var loaded = false

    @Synchronized
    fun ensureLoaded(module: XposedModule): Boolean {
        if (loaded) return true

        val directOk = runCatching {
            System.loadLibrary("dexkit")
            loaded = true
        }.isSuccess
        if (directOk) return true

        val cl = DexKitLoader::class.java.classLoader
        if (cl is BaseDexClassLoader) {
            val libPath = runCatching { cl.findLibrary("dexkit") }.getOrNull()
            if (!libPath.isNullOrBlank()) {
                val pathOk = runCatching {
                    System.load(libPath)
                    loaded = true
                }.onFailure {
                    module.log(Log.ERROR, TAG, "System.load($libPath) failed", it)
                }.isSuccess
                if (pathOk) return true
            }
        }

        module.log(Log.ERROR, TAG, "Failed to load libdexkit.so")
        return false
    }

    fun withBridge(
        module: XposedModule,
        apkPath: String,
        block: (DexKitBridge) -> Unit,
    ) {
        if (!ensureLoaded(module)) return
        runCatching {
            DexKitBridge.create(apkPath).use(block)
        }.onFailure {
            module.log(Log.ERROR, TAG, "DexKitBridge failed for $apkPath", it)
        }
    }
}
