package net.rainview.colortweaks.config

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Process

class ModulePrefsProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        XposedBridgeState.init(context)
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        val ctx = context ?: return result.apply { putBoolean(KEY_OK, false) }
        val callerPkg = callingPackage
        if (callerPkg != null && callerPkg != ctx.packageName && callerPkg != PrefKeys.SETTINGS_PKG) {
            return result.apply { putBoolean(KEY_OK, false) }
        }

        val key = arg ?: return result.apply { putBoolean(KEY_OK, false) }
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
    }
}
