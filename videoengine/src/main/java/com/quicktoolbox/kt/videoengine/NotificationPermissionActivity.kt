package com.quicktoolbox.kt.videoengine

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle

/**
 * Activity trong suốt, không launcher, chỉ xin POST_NOTIFICATIONS cho companion
 * khi app chính yêu cầu. Xin một lần theo mặc định; app chính có thể ép hỏi lại
 * bằng extra force=true từ thao tác rõ ràng của người dùng.
 *
 * Extra wake=true: app chính mở chỉ để đưa companion khỏi trạng thái stopped
 * (cài xong chưa từng mở thì Android/ColorOS từ chối bindService), đóng ngay,
 * không xin quyền gì.
 */
class NotificationPermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_WAKE, false) == true) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            finish()
            return
        }
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val force = intent?.getBooleanExtra(EXTRA_FORCE, false) == true
        if (!force && prefs.getBoolean(KEY_REQUESTED, false)) {
            finish()
            return
        }
        prefs.edit().putBoolean(KEY_REQUESTED, true).apply()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finish()
    }

    companion object {
        const val EXTRA_FORCE = "force"
        const val EXTRA_WAKE = "wake"
        private const val PREFS = "video_engine"
        private const val KEY_REQUESTED = "notification_permission_requested"
        private const val REQUEST_CODE = 2202
    }
}
