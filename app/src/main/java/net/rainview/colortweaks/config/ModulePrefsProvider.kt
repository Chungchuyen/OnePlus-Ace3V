package net.rainview.colortweaks.config

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle

class ModulePrefsProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        XposedBridgeState.init(context)
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        val ctx = context ?: return result.apply { putBoolean(KEY_OK, false) }
        // Fail-closed: caller không xác định (null) hoặc ngoài app chính /
        // app Cài đặt nhúng đều bị từ chối.
        val callerPkg = callingPackage
        val callerUid = Binder.getCallingUid()
        val allowedPackage = callerPkg == ctx.packageName ||
            callerPkg == PrefKeys.SETTINGS_PKG
        // A package name alone is not an identity. Verify that the Binder
        // UID actually owns the claimed package before accepting writes.
        val uidOwnsPackage = callerPkg != null &&
            ctx.packageManager.getPackagesForUid(callerUid)?.contains(callerPkg) == true
        if (!allowedPackage || !uidOwnsPackage) {
            return result.apply { putBoolean(KEY_OK, false) }
        }

        val key = arg ?: return result.apply { putBoolean(KEY_OK, false) }
        // Allowlist đúng các key ModulePrefs thật sự ghi qua provider này
        // (grep caller: updateRemoteBool/updateRemoteInt trong ModulePrefs.kt).
        val allowedKeys = when (method) {
            METHOD_PUT_BOOL -> BOOL_KEYS
            METHOD_PUT_INT -> INT_KEYS
            else -> return result.apply { putBoolean(KEY_OK, false) }
        }
        if (key !in allowedKeys) {
            return result.apply { putBoolean(KEY_OK, false) }
        }
        val prefs = XposedBridgeState.awaitRemotePrefs() ?: return result.apply { putBoolean(KEY_OK, false) }
        val ok = when (method) {
            METHOD_PUT_BOOL -> {
                val value = extras?.getBoolean(KEY_VALUE, false) ?: false
                prefs.edit().putBoolean(key, value).commit()
            }
            METHOD_PUT_INT -> {
                val value = extras?.getInt(KEY_VALUE, 0) ?: 0
                prefs.edit().putInt(key, value).commit()
            }
            else -> false
        }
        result.putBoolean(KEY_OK, ok)
        return result
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val AUTHORITY = "com.oneplus.ace3v.colortweaks.prefs"
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY")
        const val METHOD_PUT_BOOL = "put_bool"
        const val METHOD_PUT_INT = "put_int"
        const val KEY_VALUE = "value"
        const val KEY_OK = "ok"

        private val BOOL_KEYS = setOf(
            PrefKeys.SYS_DISABLE_APP_START_CONFIRM,
            PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM,
            PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS,
            PrefKeys.SETTINGS_SHOW_APP_SIZE,
            PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD,
            PrefKeys.SETTINGS_SHOW_MODULE_ENTRY,
        )
        private val INT_KEYS = setOf(
            PrefKeys.SETTINGS_OTA_CARD_MODE,
            PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE,
        )
    }
}
