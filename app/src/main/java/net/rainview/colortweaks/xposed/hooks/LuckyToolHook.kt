package net.rainview.colortweaks.xposed.hooks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.libxposed.api.XposedModule
import net.rainview.colortweaks.xposed.DexKitLoader
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap

/**
 * Mục "LuckyTool" trong ColorTweaks: chỉ các tính năng người dùng đang dùng
 * trong LuckyTool-Reborn (Zechariah0825, GPL-3.0 — xem LUCKYTOOL-LICENSE.txt),
 * viết gọn lại theo kiến trúc ColorTweaks, KHÔNG chép nguyên repo upstream.
 * Pref nhóm colortweaks_prefs, key tiền tố lt_, mặc định tắt toàn bộ.
 * Mỗi tính năng bọc try/catch riêng: lỗi một tính năng không sập tiến trình đích.
 */
object LuckyToolHook {
    private const val TAG = "ColorTweaks-LuckyTool"

    data class Config(
        val clock: Boolean = false,
        val clockFormat: String = "HH:mm\nEEEEE d/M",
        val clockFontSize: Int = 10,
        val clockFontSizeLine1: Int = 0,
        val clockFontSizeLine2: Int = 0,
        val clockBold: Boolean = true,
        val clockUserTypeface: Boolean = true,
        val clockPadLeft: Int = -3,
        val clockPadRight: Int = 0,
        val clockPadBottom: Int = 0,
        val clockPadTop: Int = 0,
        val clockMode: Int = 1,
        val clockAlign: Int = 1,
        val clockCustomPadding: Boolean = true,
        val clockMinWidth: Int = 14,
        val networkBold: Boolean = false,
        val ccClockSecond: Boolean = false,
        val ccProgressPercent: Boolean = false,
        val ringerTile: Boolean = false,
        val rotateButton: Boolean = false,
        val highVolumeWarning: Boolean = false,
        val disableSystemApps: Boolean = false,
        val unlockRestricted: Boolean = false,
        val customLanguage: Boolean = false,
        val settingsExtraEntries: Boolean = false,
        val appDetails: Boolean = false,
        val copyDetails: Boolean = false,
        val cloneJump: Boolean = false,
        val marketJump: Boolean = false,
        val apkInfo: Boolean = false,
        val longPressMenu: Boolean = false,
        val badges: Boolean = false,
        val volumePercent: Boolean = false,
        val headphoneWarning: Boolean = false,
        val flagSecure: Boolean = false,
        val longScreenshot: Boolean = false,
        val notificationLimit: Boolean = false,
    )

    fun readConfig(prefs: SharedPreferences): Config = Config(
        clock = prefs.getBoolean("lt_clock", false),
        clockFormat = prefs.getString("lt_clock_format", "HH:mm\nEEEEE d/M")
            ?.takeIf { it.isNotBlank() } ?: "HH:mm\nEEEEE d/M",
        clockFontSize = prefs.getInt("lt_clock_fontsize", 10).coerceIn(0, 30),
        clockFontSizeLine1 = prefs.getInt("lt_clock_fontsize_line1", 0).coerceIn(0, 30),
        clockFontSizeLine2 = prefs.getInt("lt_clock_fontsize_line2", 0).coerceIn(0, 30),
        clockBold = prefs.getBoolean("lt_clock_bold", true),
        clockUserTypeface = prefs.getBoolean("lt_clock_user_typeface", true),
        clockPadLeft = prefs.getInt("lt_clock_pad_left", -3).coerceIn(-30, 30),
        clockPadRight = prefs.getInt("lt_clock_pad_right", 0).coerceIn(-30, 30),
        clockPadBottom = prefs.getInt("lt_clock_pad_bottom", 0).coerceIn(-30, 30),
        clockMinWidth = prefs.getInt("lt_clock_min_width", 14).coerceIn(0, 60),
        clockPadTop = prefs.getInt("lt_clock_pad_top", 0).coerceIn(-30, 30),
        clockMode = prefs.getInt("lt_clock_mode", 1).coerceIn(0, 1),
        clockAlign = prefs.getInt("lt_clock_align", 1).coerceIn(0, 2),
        clockCustomPadding = prefs.getBoolean("lt_clock_custom_padding", true),
        networkBold = prefs.getBoolean("lt_network_bold", false),
        ccClockSecond = prefs.getBoolean("lt_cc_clock_second", false),
        ccProgressPercent = prefs.getBoolean("lt_cc_progress_percent", false),
        ringerTile = prefs.getBoolean("lt_ringer_tile", false),
        rotateButton = prefs.getBoolean("lt_rotate_button", false),
        highVolumeWarning = prefs.getBoolean("lt_high_volume_warning", false),
        disableSystemApps = prefs.getBoolean("lt_disable_system_apps", false),
        unlockRestricted = prefs.getBoolean("lt_unlock_restricted", false),
        customLanguage = prefs.getBoolean("lt_custom_language", false),
        settingsExtraEntries = prefs.getBoolean("lt_settings_extra_entries", false),
        appDetails = prefs.getBoolean("lt_app_details", false),
        copyDetails = prefs.getBoolean("lt_copy_details", false),
        cloneJump = prefs.getBoolean("lt_clone_jump", false),
        marketJump = prefs.getBoolean("lt_market_jump", false),
        apkInfo = prefs.getBoolean("lt_apk_info", false),
        longPressMenu = prefs.getBoolean("lt_long_press_menu", false),
        badges = prefs.getBoolean("lt_badges", false),
        volumePercent = prefs.getBoolean("lt_volume_percent", false),
        headphoneWarning = prefs.getBoolean("lt_headphone_warning", false),
        flagSecure = prefs.getBoolean("lt_flag_secure", false),
        longScreenshot = prefs.getBoolean("lt_long_screenshot", false),
        notificationLimit = prefs.getBoolean("lt_notification_limit", false),
    )

    // ---------- helper dùng chung ----------

    private fun feature(module: XposedModule, name: String, block: () -> Unit) {
        runCatching(block).onFailure {
            module.log(Log.ERROR, TAG, "LuckyTool feature $name failed", it)
        }
    }

    private fun loadClass(cl: ClassLoader, vararg names: String): Class<*>? {
        for (name in names) {
            runCatching { return cl.loadClass(name) }
        }
        return null
    }

    private fun findMethod(
        cls: Class<*>,
        name: String,
        paramCount: Int = -1,
    ): Method? {
        var c: Class<*>? = cls
        while (c != null) {
            val m = c.declaredMethods.firstOrNull {
                it.name == name && (paramCount < 0 || it.parameterCount == paramCount)
            }
            if (m != null) return m.apply { isAccessible = true }
            c = c.superclass
        }
        return null
    }

    private fun findField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null) {
            runCatching {
                return c.getDeclaredField(name).apply { isAccessible = true }
            }
            c = c.superclass
        }
        return null
    }

    private fun fieldOfType(cls: Class<*>, type: Class<*>): Field? {
        var c: Class<*>? = cls
        while (c != null) {
            val f = c.declaredFields.firstOrNull { it.type == type }
            if (f != null) return f.apply { isAccessible = true }
            c = c.superclass
        }
        return null
    }

    /** Hook trả giá trị cố định khi công tắc bật, còn lại chạy gốc. */
    private fun hookReturn(
        module: XposedModule,
        cl: ClassLoader,
        classNames: Array<String>,
        methodName: String,
        paramCount: Int = -1,
        enabled: () -> Boolean,
        value: () -> Any?,
    ) {
        val cls = loadClass(cl, *classNames) ?: return
        val method = findMethod(cls, methodName, paramCount) ?: return
        module.hook(method).intercept { chain ->
            if (enabled()) value() else chain.proceed()
        }
    }

    private fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).toInt()

    // ---------- điểm vào ----------

    fun initSystemServer(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        feature(module, "flag_secure") { hookFlagSecure(module, cl, cfg) }
    }

    fun init(
        module: XposedModule,
        packageName: String,
        cl: ClassLoader,
        apkPath: String,
        cfg: () -> Config,
    ) {
        when (packageName) {
            "com.android.systemui" -> initSystemUi(module, cl, cfg)
            "com.android.settings" -> initSettings(module, cl, cfg)
            "com.android.launcher" -> initLauncher(module, cl, apkPath, cfg)
            "com.android.packageinstaller" -> initPackageInstaller(module, cl, cfg)
            "com.oplus.screenshot" -> feature(module, "long_screenshot") {
                hookLongScreenshot(module, cl, apkPath, cfg)
            }
            "com.oplus.notificationmanager" -> feature(module, "notification_limit") {
                hookNotificationLimit(module, cl, cfg)
            }
        }
    }

    // ---------- SystemUI ----------

    private fun initSystemUi(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        feature(module, "clock") { hookClock(module, cl, cfg) }
        feature(module, "network_bold") { hookNetworkBold(module, cl, cfg) }
        feature(module, "cc_clock_second") { hookCcClockSecond(module, cl, cfg) }
        feature(module, "cc_progress_percent") { hookCcProgressPercent(module, cl, cfg) }
        feature(module, "ringer_tile") { hookRingerTile(module, cl, cfg) }
        feature(module, "rotate_button") { hookRotateButton(module, cl, cfg) }
        feature(module, "high_volume_warning") { hookHighVolumeWarning(module, cl, cfg) }
        feature(module, "volume_percent") { hookVolumePercent(module, cl, cfg) }
        feature(module, "headphone_warning") { hookHeadphoneWarning(module, cl, cfg) }
    }

    private fun isStatusBarClock(view: TextView): Boolean =
        runCatching { view.resources.getResourceEntryName(view.id) == "clock" }
            .getOrDefault(false)

    // Phông gốc SystemUI của từng view đồng hồ, lưu trước khi áp phông hệ
    // thống để tắt lt_clock_user_typeface thì khôi phục đúng phông cũ.
    // WeakHashMap: view bị huỷ thì mục tự mất, không giữ view sống.
    // Giá trị có thể null (view chưa từng đặt typeface) nên phân biệt bằng
    // containsKey, và tập applied đánh dấu view đang bị ghi đè phông.
    private val clockOriginalTypeface = WeakHashMap<TextView, Typeface?>()
    private val clockTypefaceApplied: MutableSet<TextView> =
        Collections.newSetFromMap(WeakHashMap<TextView, Boolean>())

    private fun applyClockTypeface(view: TextView, c: Config) {
        if (c.clockUserTypeface) {
            synchronized(clockOriginalTypeface) {
                if (view !in clockTypefaceApplied) {
                    if (!clockOriginalTypeface.containsKey(view)) {
                        clockOriginalTypeface[view] = view.typeface
                    }
                    clockTypefaceApplied.add(view)
                }
            }
            view.typeface = if (c.clockBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            return
        }
        // Tắt: không ghi đè typeface, giữ phông mặc định SystemUI. Nếu trước
        // đó đã áp phông hệ thống thì khôi phục phông gốc đã lưu; chưa áp thì
        // cập nhật bản lưu theo phông hiện tại (SystemUI có thể đổi phông).
        var restore = false
        var original: Typeface? = null
        synchronized(clockOriginalTypeface) {
            if (clockTypefaceApplied.remove(view)) {
                restore = clockOriginalTypeface.containsKey(view)
                original = clockOriginalTypeface[view]
            } else {
                clockOriginalTypeface[view] = view.typeface
            }
        }
        if (restore) view.typeface = original
    }

    private fun applyClockStyle(view: TextView, c: Config) {
        view.isSingleLine = !c.clockFormat.contains('\n')
        if (c.clockFontSize > 0) {
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, c.clockFontSize.toFloat())
        }
        applyClockTypeface(view, c)
        if (!view.isSingleLine) view.setLineSpacing(0f, 0.8f)
        view.gravity = when (c.clockAlign) {
            0 -> Gravity.START or Gravity.CENTER_VERTICAL
            2 -> Gravity.END or Gravity.CENTER_VERTICAL
            else -> Gravity.CENTER
        }
        if (c.clockCustomPadding) {
            view.setPadding(
                dp(view, c.clockPadLeft),
                dp(view, c.clockPadTop),
                dp(view, c.clockPadRight),
                dp(view, c.clockPadBottom),
            )
        }
        if (c.clockMinWidth > 0) {
            view.minWidth = c.clockMinWidth * 10
            view.minimumWidth = c.clockMinWidth * 10
        }
    }

    /**
     * Chuỗi đồng hồ đã định dạng, kèm cỡ chữ riêng từng dòng nếu người dùng
     * đặt (0 = dùng cỡ chữ chung của TextView). Dòng 1 áp cho dòng đầu (kể cả
     * định dạng một dòng), dòng 2 cho dòng thứ hai; các dòng sau giữ cỡ chung.
     * AbsoluteSizeSpan theo dp để khớp đơn vị slider cỡ chữ chung.
     */
    private fun clockText(c: Config): CharSequence {
        val text = SimpleDateFormat(c.clockFormat, Locale.getDefault()).format(Date())
        if (c.clockFontSizeLine1 <= 0 && c.clockFontSizeLine2 <= 0) return text
        val spanned = SpannableString(text)
        var start = 0
        text.split('\n').forEachIndexed { index, line ->
            val size = when (index) {
                0 -> c.clockFontSizeLine1
                1 -> c.clockFontSizeLine2
                else -> 0
            }
            if (size > 0 && line.isNotEmpty()) {
                spanned.setSpan(
                    AbsoluteSizeSpan(size, true),
                    start,
                    start + line.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            start += line.length + 1
        }
        return spanned
    }

    private fun hookClock(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val clockCls = loadClass(cl, "com.android.systemui.statusbar.policy.Clock") ?: return
        val getSmallTime = findMethod(clockCls, "getSmallTime", 0)
        if (getSmallTime != null) {
            module.hook(getSmallTime).intercept { chain ->
                val original = chain.proceed()
                val c = cfg()
                val view = chain.thisObject as? TextView ?: return@intercept original
                if (!c.clock || c.clockMode != 1 || !isStatusBarClock(view)) return@intercept original
                runCatching {
                    applyClockStyle(view, c)
                    clockText(c)
                }.getOrDefault(original)
            }
        }
        // StatClock (ColorOS): chặn onConfigChanged ghi đè kiểu chữ, giữ bề rộng
        // đo theo dòng dài nhất để đồng hồ hai dòng không bị Fluid Cloud che.
        val statCls = loadClass(
            cl,
            "com.oplus.systemui.statusbar.widget.StatClock",
            "com.oplusos.systemui.statusbar.widget.StatClock",
        ) ?: return
        statCls.declaredMethods
            .filter { it.name.startsWith("onConfig") && it.name.endsWith("Changed") }
            .forEach { method ->
                method.isAccessible = true
                module.hook(method).intercept { chain ->
                    if (cfg().clock) null else chain.proceed()
                }
            }
        val onMeasure = findMethod(statCls, "onMeasure", 2) ?: return
        val cachedWidth = findField(statCls, "cachedMinutesLayoutWidth")
        val setMeasured = findMethod(statCls, "setMeasuredDimension", 2)
        module.hook(onMeasure).intercept { chain ->
            val result = chain.proceed()
            val c = cfg()
            val view = chain.thisObject as? TextView ?: return@intercept result
            if (!c.clock || c.clockMode != 1 || !isStatusBarClock(view)) return@intercept result
            runCatching {
                applyClockStyle(view, c)
                val target = if (c.clockMinWidth > 0) {
                    c.clockMinWidth * 10
                } else {
                    val text = view.text?.toString().orEmpty()
                    if (!text.contains('\n')) return@runCatching
                    val paint = view.paint
                    val baseSize = paint.textSize
                    val density = view.resources.displayMetrics.density
                    val widest = text.split('\n').mapIndexed { index, line ->
                        val lineSize = when (index) {
                            0 -> c.clockFontSizeLine1
                            1 -> c.clockFontSizeLine2
                            else -> 0
                        }
                        if (lineSize > 0) paint.textSize = lineSize * density
                        val width = paint.measureText(line)
                        paint.textSize = baseSize
                        width
                    }.maxOrNull()?.toInt() ?: 0
                    widest + view.paddingStart + view.paddingEnd
                }
                cachedWidth?.set(view, target)
                setMeasured?.invoke(view, target, view.measuredHeight)
            }
            result
        }
        val refreshWidth = findMethod(statCls, "refreshWidth", 0)
        if (refreshWidth != null && cachedWidth != null) {
            module.hook(refreshWidth).intercept { chain ->
                val result = chain.proceed()
                val c = cfg()
                val view = chain.thisObject as? View
                if (c.clock && c.clockMinWidth > 0 && view != null) {
                    runCatching {
                        val target = c.clockMinWidth * 10
                        if (cachedWidth.get(view) != target) {
                            cachedWidth.set(view, target)
                            view.requestLayout()
                        }
                    }
                }
                result
            }
        }
    }

    private fun hookNetworkBold(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val viewCls = loadClass(
            cl,
            "com.oplus.systemui.statusbar.phone.netspeed.widget.NetworkSpeedView",
            "com.oplusos.systemui.statusbar.widget.NetworkSpeedView",
        ) ?: return
        val numberField = findField(viewCls, "mSpeedNumber")
        val unitField = findField(viewCls, "mSpeedUnit")
        val applyState = findMethod(viewCls, "applyNetworkState") ?: return
        module.hook(applyState).intercept { chain ->
            val result = chain.proceed()
            if (cfg().networkBold) {
                runCatching {
                    val obj = chain.thisObject ?: return@runCatching
                    (numberField?.get(obj) as? TextView)?.typeface = Typeface.DEFAULT_BOLD
                    (unitField?.get(obj) as? TextView)?.typeface = Typeface.DEFAULT_BOLD
                }
            }
            result
        }
    }

    private fun hookCcClockSecond(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val clockCls = loadClass(cl, "com.android.systemui.statusbar.policy.Clock") ?: return
        val showSecondsField = findField(clockCls, "mShowSeconds")
        listOf("updateShowSeconds", "setShowSecondsAndUpdate").forEach { name ->
            val method = findMethod(clockCls, name) ?: return@forEach
            module.hook(method).intercept { chain ->
                val view = chain.thisObject as? TextView
                val entry = view?.let {
                    runCatching { it.resources.getResourceEntryName(it.id) }.getOrNull()
                }
                val args = chain.args.toTypedArray()
                if (cfg().ccClockSecond &&
                    (entry == "qs_footer_clock" || entry == "oplus_qs_clock")
                ) {
                    runCatching { showSecondsField?.set(view, true) }
                    if (args.isNotEmpty() && args[0] is Boolean) args[0] = true
                }
                chain.proceed(args)
            }
        }
    }

    private fun drawPercent(view: View, canvas: Canvas) {
        val progress = runCatching {
            findMethod(view.javaClass, "getProgress", 0)?.invoke(view) as? Int
        }.getOrNull() ?: return
        val max = runCatching {
            findMethod(view.javaClass, "getMax", 0)?.invoke(view) as? Int
        }.getOrNull() ?: return
        if (max <= 0 || view.width <= 0 || view.height <= 0) return
        val percent = progress * 100 / max
        val paint = TextPaint().apply {
            isAntiAlias = true
            color = 0xFFFFFFFF.toInt()
            textSize = 12f * view.resources.displayMetrics.density
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val y = (view.height * 0.25f) - view.resources.displayMetrics.density * 10
        canvas.drawText(
            "$percent%", view.width / 2f,
            if (y < paint.textSize) paint.textSize else y, paint,
        )
    }

    private fun hookCcProgressPercent(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val seekCls = loadClass(cl, "com.oplus.systemui.qs.base.seek.OplusQsVerticalSeekBar")
            ?: return
        val onDraw = findMethod(seekCls, "onDraw", 1) ?: return
        module.hook(onDraw).intercept { chain ->
            val result = chain.proceed()
            val view = chain.thisObject as? View
            val canvas = chain.args.firstOrNull() as? Canvas
            if (cfg().ccProgressPercent && view != null && canvas != null) {
                runCatching { drawPercent(view, canvas) }
            }
            result
        }
    }

    private fun hookVolumePercent(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val seekCls = loadClass(cl, "com.oplus.systemui.volume.OplusVolumeSeekBar") ?: return
        val drawTrack = findMethod(seekCls, "drawActiveTrack", 1) ?: return
        module.hook(drawTrack).intercept { chain ->
            val result = chain.proceed()
            val view = chain.thisObject as? View
            val canvas = chain.args.firstOrNull() as? Canvas
            if (cfg().volumePercent && view != null && canvas != null) {
                runCatching { drawPercent(view, canvas) }
            }
            result
        }
    }

    private fun hookRingerTile(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val helperCls = loadClass(
            cl,
            "com.oplus.systemui.qs.helper.QSTileHostHelper",
            "com.oplusos.systemui.qs.helper.QSTileHostHelper",
        )
        val unsupported = helperCls?.let { findMethod(it, "getDfltUnsupportedTileString", 0) }
        if (unsupported != null) {
            module.hook(unsupported).intercept { chain ->
                val result = chain.proceed()
                if (cfg().ringerTile && result is List<*>) {
                    ArrayList(result.filter { it != "ringermode" })
                } else {
                    result
                }
            }
        }
        val tileCls = loadClass(
            cl,
            "com.oplus.systemui.qs.tiles.ThreeStageRingerModeTile",
            "com.oplus.systemui.qs.tiles.FlavorOneRingerModeTile",
            "com.oplusos.systemui.qs.tiles.FlavorOneRingerModeTile",
        )
        if (tileCls != null) {
            tileCls.declaredConstructors.forEach { ctor ->
                ctor.isAccessible = true
                module.hook(ctor).intercept { chain ->
                    val result = chain.proceed()
                    if (cfg().ringerTile) {
                        runCatching {
                            findMethod(tileCls, "setTileSpec", 1)
                                ?.invoke(chain.thisObject, "ringermode")
                        }
                    }
                    result
                }
            }
            hookReturn(
                module, cl, arrayOf(tileCls.name), "isAvailable", 0,
                { cfg().ringerTile },
            ) { true }
        }
        val factoryCls = loadClass(
            cl,
            "com.oplus.systemui.qs.tileimpl.OplusQSFactoryImpl",
            "com.oplus.systemui.qs.qstileimpl.OplusQSFactoryImpl",
            "com.oplusos.systemui.qs.qstileimpl.OplusQSFactoryImpl",
        ) ?: return
        val createTile = findMethod(factoryCls, "createTile", 1) ?: return
        module.hook(createTile).intercept { chain ->
            if (cfg().ringerTile && chain.args.firstOrNull() == "ringermode") {
                val created = runCatching {
                    val factory = chain.thisObject ?: return@runCatching null
                    var c: Class<*>? = factory.javaClass
                    var provider: Any? = null
                    while (c != null && provider == null) {
                        val f = c.declaredFields.firstOrNull {
                            it.name.contains("RingerModeTileProvider")
                        }
                        if (f != null) {
                            f.isAccessible = true
                            provider = f.get(factory)
                        }
                        c = c.superclass
                    }
                    provider?.let { findMethod(it.javaClass, "get", 0)?.invoke(it) }
                }.getOrNull()
                if (created != null) return@intercept created
            }
            chain.proceed()
        }
    }

    private fun hookRotateButton(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val btnCls = loadClass(
            cl,
            "com.android.systemui.shared.rotation.FloatingRotationButton",
            "com.android.systemui.navigationbar.gestural.FloatingRotationButton",
            "com.android.systemui.statusbar.phone.FloatingRotationButton",
        ) ?: return
        val keyButton = findField(btnCls, "mKeyButtonView")
        fun hide(obj: Any?) {
            if (cfg().rotateButton && obj != null) {
                runCatching { (keyButton?.get(obj) as? View)?.visibility = View.GONE }
            }
        }
        val update = findMethod(btnCls, "updateDimensionResources", 0)
        if (update != null) {
            module.hook(update).intercept { chain ->
                val result = chain.proceed()
                hide(chain.thisObject)
                result
            }
        } else {
            btnCls.declaredConstructors.forEach { ctor ->
                ctor.isAccessible = true
                module.hook(ctor).intercept { chain ->
                    val result = chain.proceed()
                    hide(chain.thisObject)
                    result
                }
            }
        }
    }

    private fun hookHighVolumeWarning(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val receiverCls = loadClass(
            cl,
            "com.oplus.systemui.statusbar.receiver.VolumeReceiver",
            "com.oplusos.systemui.notification.receiver.VolumeReceiver",
        ) ?: return
        val powerCls = loadClass(
            cl,
            "com.oplus.systemui.statusbar.notification.power.OplusPowerUI",
            "com.oplusos.systemui.notification.power.OplusPowerUI",
        ) ?: return
        val start = findMethod(powerCls, "start") ?: return
        module.hook(start).intercept { chain ->
            val result = chain.proceed()
            if (cfg().highVolumeWarning) {
                runCatching {
                    val obj = chain.thisObject ?: return@runCatching
                    val context = fieldOfType(obj.javaClass, Context::class.java)
                        ?.get(obj) as? Context ?: return@runCatching
                    val receiver = fieldOfType(obj.javaClass, receiverCls)?.get(obj)
                        ?: return@runCatching
                    findMethod(receiver.javaClass, "unregister", 1)
                        ?.invoke(receiver, context)
                }
            }
            result
        }
    }

    private fun hookHeadphoneWarning(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val dialogCls = loadClass(
            cl,
            "com.oplus.systemui.volume.OplusVolumeDialogImpl",
            "com.oplusos.systemui.volume.VolumeDialogImplEx",
        ) ?: return
        val init = findMethod(dialogCls, "init") ?: return
        module.hook(init).intercept { chain ->
            val result = chain.proceed()
            if (cfg().headphoneWarning) {
                runCatching {
                    val obj = chain.thisObject ?: return@runCatching
                    val context = findField(obj.javaClass, "mContext")?.get(obj) as? Context
                        ?: fieldOfType(obj.javaClass, Context::class.java)?.get(obj) as? Context
                        ?: return@runCatching
                    val audio = context.getSystemService(AudioManager::class.java)
                        ?: return@runCatching
                    findMethod(audio.javaClass, "disableSafeMediaVolume", 0)?.invoke(audio)
                }
            }
            result
        }
    }

    // ---------- Cài đặt & ứng dụng ----------

    private fun initSettings(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        feature(module, "disable_system_apps") {
            val cls = loadClass(
                cl, "com.oplus.settings.adaptor.AppButtonsPreferenceControllerAdaptor",
            ) ?: return@feature
            val method = findMethod(cls, "setUninstallButtonEnabled", 1) ?: return@feature
            module.hook(method).intercept { chain ->
                val args = chain.args.toTypedArray()
                if (cfg().disableSystemApps && args.isNotEmpty()) args[0] = true
                chain.proceed(args)
            }
        }
        feature(module, "custom_language") {
            hookReturn(
                module, cl,
                arrayOf("com.android.settings.applications.AppLocaleUtil"),
                "canDisplayLocaleUi", -1, { cfg().customLanguage },
            ) { true }
            hookReturn(
                module, cl,
                arrayOf(
                    "com.android.settings.applications.appinfo.AppLocalePreferenceController",
                ),
                "getAvailabilityStatus", 0, { cfg().customLanguage },
            ) { 0 }
        }
        feature(module, "settings_extra_entries") {
            val controllers = arrayOf(
                "com.oplus.settings.feature.homepage.controller.GooglePreferenceController",
                "com.android.settings.applications.disableapps.DisabledAppsPreferenceController",
                "com.oplus.settings.feature.appmanager.controller." +
                    "RunningApplicationsNewPreferenceController",
                "com.oplus.settings.feature.spfunction.RunningApplicationsPreferenceController",
                "com.oplus.settings.feature.othersettings.controller." +
                    "RunningApplicationsPreferenceController",
            )
            controllers.forEach { name ->
                hookReturn(
                    module, cl, arrayOf(name), "getAvailabilityStatus", 0,
                    { cfg().settingsExtraEntries },
                ) { 0 }
            }
        }
        feature(module, "unlock_restricted") { hookUnlockRestricted(module, cl, cfg) }
        feature(module, "app_details") { hookAppDetails(module, cl, cfg) }
        feature(module, "app_details_menu") { hookAppDetailsMenu(module, cl, cfg) }
    }

    private fun hookUnlockRestricted(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val helperCls = loadClass(
            cl, "com.oplus.settings.widget.preference.RestrictedPreferenceHelper",
        ) ?: return
        val performClick = findMethod(helperCls, "performClick", 0) ?: return
        module.hook(performClick).intercept { chain ->
            if (!cfg().unlockRestricted) return@intercept chain.proceed()
            val handled = runCatching {
                val obj = chain.thisObject ?: return@runCatching false
                val context = fieldOfType(obj.javaClass, Context::class.java)
                    ?.get(obj) as? Context ?: return@runCatching false
                val intent = fieldOfType(obj.javaClass, Intent::class.java)
                    ?.get(obj) as? Intent ?: return@runCatching false
                val pkg = intent.getStringExtra("android.intent.extra.PACKAGE_NAME")
                    ?: return@runCatching false
                unlockRestrictedSettings(context, pkg)
                findMethod(obj.javaClass, "setDisabledByEcm", 1)
                    ?.invoke(obj, null as Intent?)
                true
            }.getOrDefault(false)
            if (handled) false else chain.proceed()
        }
    }

    private fun unlockRestrictedSettings(context: Context, pkg: String) {
        val type = "android:bind_accessibility_service"
        val ecm = runCatching { context.getSystemService("ecm_enhanced_confirmation") }
            .getOrNull()
        if (ecm != null) {
            val isRestricted = runCatching {
                findMethod(ecm.javaClass, "isRestricted", 2)?.invoke(ecm, pkg, type) as? Boolean
            }.getOrNull() ?: false
            if (isRestricted) {
                val allowed = runCatching {
                    findMethod(ecm.javaClass, "isClearRestrictionAllowed", 1)
                        ?.invoke(ecm, pkg) as? Boolean
                }.getOrNull() ?: false
                if (!allowed) {
                    runCatching {
                        findMethod(ecm.javaClass, "setClearRestrictionAllowed", 1)
                            ?.invoke(ecm, pkg)
                    }
                }
                runCatching { findMethod(ecm.javaClass, "clearRestriction", 1)?.invoke(ecm, pkg) }
                return
            }
        }
        // Đường dự phòng AppOps (OP_ACCESS_RESTRICTED_SETTINGS = 119).
        runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) ?: return@runCatching
            val uid = context.packageManager.getApplicationInfo(pkg, 0).uid
            findMethod(appOps.javaClass, "setMode", 4)?.invoke(appOps, 119, uid, pkg, 0)
        }
    }

    private fun hookAppDetails(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val featureCls = loadClass(
            cl, "com.oplus.settings.feature.appmanager.AppInfoFeature",
        ) ?: return
        val method = findMethod(featureCls, "setAppLabelAndIcon", 1) ?: return
        module.hook(method).intercept { chain ->
            val result = chain.proceed()
            val c = cfg()
            if (c.appDetails || c.copyDetails) {
                runCatching { applyAppDetails(chain.thisObject, chain.args.firstOrNull(), c) }
            }
            result
        }
    }

    private fun applyAppDetails(featureObj: Any?, controller: Any?, c: Config) {
        if (featureObj == null || controller == null) return
        val rootView = findField(featureObj.javaClass, "mRootView")?.get(featureObj) as? View
            ?: return
        val fragment = findField(controller.javaClass, "mFragment")?.get(controller) ?: return
        val packageInfo = fieldOfType(fragment.javaClass, PackageInfo::class.java)
            ?.get(fragment) as? PackageInfo ?: return
        val context = rootView.context
        val id = context.resources.getIdentifier("app_size", "id", context.packageName)
        if (id == 0) return
        val appSize = rootView.findViewById<TextView>(id) ?: return
        if (c.copyDetails) {
            appSize.setTextIsSelectable(true)
            appSize.setOnLongClickListener { view ->
                val text = (view as? TextView)?.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("app", text))
                    Toast.makeText(context, "Đã sao chép", Toast.LENGTH_SHORT).show()
                }
                true
            }
        }
        if (!c.appDetails) return
        val appInfo = packageInfo.applicationInfo
        val lines = mutableListOf<String>()
        lines += packageInfo.packageName
        if (appInfo != null) {
            lines += "Min ${appInfo.minSdkVersion} Target ${appInfo.targetSdkVersion}"
        }
        val versionCode = if (Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION") packageInfo.versionCode.toLong()
        }
        lines += "${packageInfo.versionName}($versionCode)"
        val fmt = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault())
        lines += "Cài lần đầu ${fmt.format(Date(packageInfo.firstInstallTime))}"
        lines += "Cập nhật ${fmt.format(Date(packageInfo.lastUpdateTime))}"
        runCatching {
            val source = context.packageManager
                .getInstallSourceInfo(packageInfo.packageName).installingPackageName
            if (!source.isNullOrBlank()) {
                val label = runCatching {
                    val info = context.packageManager.getApplicationInfo(source, 0)
                    info.loadLabel(context.packageManager).toString()
                }.getOrDefault(source)
                lines += "Nguồn cài $label"
            }
        }
        appSize.text = lines.joinToString("\n")
    }

    private fun hookAppDetailsMenu(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val fragmentCls = loadClass(
            cl, "com.android.settings.applications.appinfo.AppInfoDashboardFragment",
        ) ?: return
        val onCreateMenu = fragmentCls.declaredMethods.firstOrNull {
            it.name == "onCreateOptionsMenu"
        }?.apply { isAccessible = true }
        if (onCreateMenu != null) {
            module.hook(onCreateMenu).intercept { chain ->
                val result = chain.proceed()
                val c = cfg()
                val menu = chain.args.firstOrNull() as? Menu
                if (menu != null && (c.marketJump || c.cloneJump)) {
                    runCatching {
                        if (c.marketJump) {
                            menu.add(0, MENU_MARKET, 0, "Mở trang chợ")
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                        }
                        if (c.cloneJump) {
                            menu.add(0, MENU_CLONE, 0, "Nhân bản ứng dụng")
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                        }
                    }
                }
                result
            }
        }
        val onSelected = fragmentCls.declaredMethods.firstOrNull {
            it.name == "onOptionsItemSelected"
        }?.apply { isAccessible = true } ?: return
        module.hook(onSelected).intercept { chain ->
            val item = chain.args.firstOrNull() as? MenuItem
            val c = cfg()
            if (item != null &&
                ((item.itemId == MENU_MARKET && c.marketJump) ||
                    (item.itemId == MENU_CLONE && c.cloneJump))
            ) {
                val handled = runCatching {
                    val obj = chain.thisObject ?: return@runCatching false
                    val context = findMethod(obj.javaClass, "getContext", 0)
                        ?.invoke(obj) as? Context ?: return@runCatching false
                    val packageInfo = fieldOfType(obj.javaClass, PackageInfo::class.java)
                        ?.get(obj) as? PackageInfo ?: return@runCatching false
                    val pkg = packageInfo.packageName
                    if (item.itemId == MENU_MARKET) {
                        val intent = Intent(
                            Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"),
                        ).addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
                        )
                        context.startActivity(intent)
                    } else {
                        val label = packageInfo.applicationInfo
                            ?.loadLabel(context.packageManager)?.toString() ?: pkg
                        val intent = Intent().apply {
                            setClassName(
                                "com.oplus.multiapp",
                                "com.oplus.multiapp.ui.settings.ActivitySettingsActivity",
                            )
                            setPackage("com.oplus.multiapp")
                            putExtra("title", label)
                            putExtra("pkgName", pkg)
                        }
                        context.startActivity(intent)
                    }
                    true
                }.getOrDefault(false)
                if (handled) return@intercept true
            }
            chain.proceed()
        }
    }

    // ---------- Launcher ----------

    private fun initLauncher(
        module: XposedModule,
        cl: ClassLoader,
        apkPath: String,
        cfg: () -> Config,
    ) {
        feature(module, "long_press_menu") {
            val providerCls = loadClass(cl, "com.android.launcher3.popup.PopupDataProvider")
                ?: return@feature
            val method = findMethod(providerCls, "getNotificationKeysForItem") ?: return@feature
            module.hook(method).intercept { chain ->
                if (cfg().longPressMenu) {
                    runCatching {
                        val itemInfo = chain.args.firstOrNull() ?: return@runCatching
                        findField(itemInfo.javaClass, "mAddShortcutCount")?.setInt(itemInfo, 0)
                    }
                }
                chain.proceed()
            }
        }
        feature(module, "badges") { hookBadges(module, cl, apkPath, cfg) }
    }

    private fun hookBadges(
        module: XposedModule,
        cl: ClassLoader,
        apkPath: String,
        cfg: () -> Config,
    ) {
        val bitmapInfoCls = loadClass(cl, "com.android.launcher3.icons.BitmapInfo")
        val applyFlags = bitmapInfoCls?.let { findMethod(it, "applyFlags") }
        if (bitmapInfoCls != null && applyFlags != null) {
            val badgeInfoField = findField(bitmapInfoCls, "badgeInfo")
            val flagsField = findField(bitmapInfoCls, "flags")
            module.hook(applyFlags).intercept { chain ->
                if (cfg().badges) {
                    val obj = chain.thisObject
                    val creationFlags = chain.args.filterIsInstance<Int>().firstOrNull() ?: 0
                    val flags = obj?.let {
                        runCatching { flagsField?.getInt(it) }.getOrNull()
                    } ?: 0
                    val hasBadge = obj != null &&
                        runCatching { badgeInfoField?.get(obj) }.getOrNull() != null
                    // bit 1: công việc, bit 4 (4): nhân bản Oplus, badgeInfo: lối tắt
                    if ((creationFlags and 2) == 0 &&
                        (hasBadge || (flags and 1) != 0 || (flags and 4) != 0)
                    ) {
                        return@intercept null
                    }
                }
                chain.proceed()
            }
        }
        // Huy hiệu nhân bản vẽ riêng: ColorOS 17 làm mờ tên class nên tìm bằng DexKit
        // (method nhận UserHandle, trả Drawable) như upstream; bản cũ theo tên.
        val cacheCls = loadClass(cl, "com.android.common.util.CacheUtils")
        val cloneMethod = cacheCls?.let { findMethod(it, "getCloneAppDrawable", 1) }
        if (cloneMethod != null) {
            module.hook(cloneMethod).intercept { chain ->
                if (cfg().badges) null else chain.proceed()
            }
        } else if (apkPath.isNotBlank()) {
            DexKitLoader.withBridge(module, apkPath) { bridge ->
                runCatching {
                    val found = bridge.findMethod {
                        matcher {
                            paramTypes("android.os.UserHandle")
                            returnType("android.graphics.drawable.Drawable")
                        }
                    }
                    if (found.size == 1) {
                        val method = found.single().getMethodInstance(cl)
                        module.hook(method).intercept { chain ->
                            if (cfg().badges) null else chain.proceed()
                        }
                    } else {
                        module.log(
                            Log.WARN, TAG,
                            "Clone badge DexKit found ${found.size} methods, skipped",
                        )
                    }
                }.onFailure {
                    module.log(Log.ERROR, TAG, "Clone badge DexKit failed", it)
                }
            }
        }
    }

    // ---------- Trình cài đặt gói ----------

    private fun initPackageInstaller(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        feature(module, "apk_info") { hookApkInfo(module, cl, cfg) }
    }

    private fun hookApkInfo(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        val viewCls = loadClass(cl, "com.android.packageinstaller.oplus.view.ApkInfoView")
            ?: return
        // Method nạp thông tin APK: tên có thể bị làm mờ, nhận diện theo tham số
        // chứa ApkInfo/SourceInfo của ColorOS.
        val loadMethod = viewCls.declaredMethods.firstOrNull { method ->
            method.parameterTypes.any {
                it.name == "com.android.packageinstaller.oplus.common.ApkInfo"
            }
        }?.apply { isAccessible = true } ?: return
        module.hook(loadMethod).intercept { chain ->
            val result = chain.proceed()
            if (cfg().apkInfo) {
                runCatching {
                    val view = chain.thisObject as? ViewGroup ?: return@runCatching
                    val apkInfo = chain.args.firstOrNull {
                        it?.javaClass?.name ==
                            "com.android.packageinstaller.oplus.common.ApkInfo"
                    } ?: return@runCatching
                    applyApkInfo(view, apkInfo)
                }
            }
            result
        }
    }

    private fun applyApkInfo(view: ViewGroup, apkInfo: Any) {
        val context = view.context
        fun strField(name: String): String =
            runCatching { findField(apkInfo.javaClass, name)?.get(apkInfo) as? String }
                .getOrNull().orEmpty()
        // ApkInfo của ColorOS giữ dữ liệu trong field; đọc phòng thủ theo nhiều tên.
        var pkg = strField("packageName").ifBlank { strField("mPackageName") }
        var apkPath = strField("apkPath").ifBlank { strField("mApkPath") }
        if (pkg.isBlank() || apkPath.isBlank()) {
            // Dự phòng: quét mọi field String, nhận diện theo đuôi .apk / dạng package.
            var c: Class<*>? = apkInfo.javaClass
            while (c != null) {
                for (f in c.declaredFields) {
                    if (f.type != String::class.java) continue
                    f.isAccessible = true
                    val value = runCatching { f.get(apkInfo) as? String }.getOrNull()
                        ?: continue
                    if (apkPath.isBlank() && value.endsWith(".apk", ignoreCase = true)) {
                        apkPath = value
                    } else if (pkg.isBlank() && value.contains('.') &&
                        !value.contains(' ') && !value.contains('/')
                    ) {
                        pkg = value
                    }
                }
                c = c.superclass
            }
        }
        val lines = mutableListOf<String>()
        if (pkg.isNotBlank()) lines += pkg
        val archive = if (apkPath.isNotBlank()) {
            runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkPath, 0)
            }.getOrNull()
        } else {
            null
        }
        if (archive != null) {
            val appInfo = archive.applicationInfo
            if (appInfo != null) {
                lines += "Min ${appInfo.minSdkVersion} Target ${appInfo.targetSdkVersion}"
            }
            val code = if (Build.VERSION.SDK_INT >= 28) {
                archive.longVersionCode
            } else {
                @Suppress("DEPRECATION") archive.versionCode.toLong()
            }
            lines += "${archive.versionName}($code)"
        }
        if (apkPath.isNotBlank()) {
            val sizeMb = File(apkPath).length() / 1024.0 / 1024.0
            lines += String.format(Locale.US, "%.1f MB", sizeMb)
        }
        if (pkg.isNotBlank()) {
            val installed = runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
            }.getOrNull()
            if (installed != null) {
                lines += "Đã cài ${installed.versionName}"
            }
        }
        if (lines.isEmpty()) return
        val tag = "ColorOSPlus.LuckyTool.ApkInfo"
        val existing = view.findViewWithTag<View>(tag)
        val textView = (existing as? TextView) ?: TextView(context).also {
            it.tag = tag
            it.textSize = 13f
            it.setPadding(dp(view, 16), dp(view, 8), dp(view, 16), dp(view, 8))
            view.addView(
                it,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        textView.text = lines.joinToString("\n")
    }

    // ---------- Chụp màn hình dài / Quản lý thông báo ----------

    private fun hookLongScreenshot(
        module: XposedModule,
        cl: ClassLoader,
        apkPath: String,
        cfg: () -> Config,
    ) {
        if (apkPath.isBlank()) return
        DexKitLoader.withBridge(module, apkPath) { bridge ->
            runCatching {
                val found = bridge.findClass {
                    matcher {
                        fieldCount(0)
                        methods {
                            add { returnType("int") }
                            add { returnType("boolean") }
                            add {
                                paramTypes("int", "int")
                                returnType("int")
                            }
                        }
                        usingStrings("StitchLimitUtils")
                    }
                }
                if (found.size != 1) {
                    module.log(
                        Log.WARN, TAG,
                        "Long screenshot DexKit found ${found.size} classes, skipped",
                    )
                    return@runCatching
                }
                val cls = cl.loadClass(found.single().name)
                cls.declaredMethods.forEach { method ->
                    method.isAccessible = true
                    when {
                        method.parameterCount == 2 &&
                            method.returnType == Boolean::class.javaPrimitiveType ->
                            module.hook(method).intercept { chain ->
                                if (cfg().longScreenshot) false else chain.proceed()
                            }
                        method.parameterCount == 3 &&
                            method.returnType == Int::class.javaPrimitiveType ->
                            module.hook(method).intercept { chain ->
                                if (cfg().longScreenshot) -1 else chain.proceed()
                            }
                    }
                }
            }.onFailure {
                module.log(Log.ERROR, TAG, "Long screenshot DexKit failed", it)
            }
        }
    }

    private fun hookNotificationLimit(
        module: XposedModule,
        cl: ClassLoader,
        cfg: () -> Config,
    ) {
        val base = "com.oplus.notificationmanager.property.uicontroller."
        hookReturn(
            module, cl, arrayOf(base + "ControllerChannelGroup\$AppItemListener"),
            "isSwitchEnabled", -1, { cfg().notificationLimit },
        ) { true }
        listOf(
            "ControllerAllowNotificationChannel",
            "ControllerUnimportantChannel",
            "ControllerAllowNotificationPkg",
        ).forEach { name ->
            hookReturn(
                module, cl, arrayOf(base + name), "isNormAppEnabled", -1,
                { cfg().notificationLimit },
            ) { true }
        }
        // Bỏ giới hạn số thông báo ghim: method đổi trạng thái ghim nhận
        // (controller, Preference, Boolean) — gọi thẳng onChange của controller.
        val topCls = loadClass(cl, base + "AppNotificationTopController") ?: return
        topCls.declaredMethods.filter { method ->
            method.parameterCount == 3 &&
                method.returnType == Boolean::class.javaPrimitiveType &&
                method.parameterTypes[0] == topCls &&
                method.parameterTypes[2] == Boolean::class.javaPrimitiveType
        }.forEach { method ->
            method.isAccessible = true
            module.hook(method).intercept { chain ->
                if (!cfg().notificationLimit) return@intercept chain.proceed()
                val handled = runCatching {
                    val controller = chain.args.getOrNull(0) ?: return@runCatching false
                    val value = chain.args.getOrNull(2) as? Boolean ?: false
                    findMethod(controller.javaClass, "onChange", 1)
                        ?.invoke(controller, value) ?: return@runCatching false
                    true
                }.getOrDefault(false)
                if (handled) true else chain.proceed()
            }
        }
    }

    // ---------- FLAG_SECURE (system_server) ----------

    private fun hookFlagSecure(module: XposedModule, cl: ClassLoader, cfg: () -> Config) {
        // WindowState.isSecureLocked: trả false trừ lúc tạo surface (giữ nguyên
        // thuộc tính bảo mật của surface, chỉ bỏ chặn chụp/quay).
        feature(module, "flag_secure_window_state") {
            val wsCls = loadClass(cl, "com.android.server.wm.WindowState") ?: return@feature
            val method = findMethod(wsCls, "isSecureLocked", 0) ?: return@feature
            // isSecureLocked is a hot path in system_server: instead of building a
            // stack trace on every call to detect surface creation, mark the
            // thread while a surface-creation method runs and check the mark.
            // Only if neither creation method can be hooked do we fall back to
            // the old stack-trace check.
            val creatingSurface = ThreadLocal.withInitial { 0 }
            var creationHooks = 0
            for (name in listOf("setInitialSurfaceControlProperties", "createSurfaceLocked")) {
                val creation = findMethod(wsCls, name) ?: continue
                runCatching {
                    module.hook(creation).intercept { chain ->
                        creatingSurface.set((creatingSurface.get() ?: 0) + 1)
                        try {
                            chain.proceed()
                        } finally {
                            creatingSurface.set((creatingSurface.get() ?: 1) - 1)
                        }
                    }
                    creationHooks++
                }
            }
            module.hook(method).intercept { chain ->
                if (!cfg().flagSecure) return@intercept chain.proceed()
                val creating = if (creationHooks > 0) {
                    (creatingSurface.get() ?: 0) > 0
                } else {
                    Throwable().stackTrace.any {
                        it.methodName == "setInitialSurfaceControlProperties" ||
                            it.methodName == "createSurfaceLocked"
                    }
                }
                if (creating) chain.proceed() else false
            }
        }
        // ScreenCapture: cho phép chụp cả lớp bảo mật.
        feature(module, "flag_secure_capture") {
            val captureCls = loadClass(
                cl, "android.window.ScreenCaptureInternal", "android.window.ScreenCapture",
            ) ?: return@feature
            val argsCls = loadClass(
                cl,
                "android.window.ScreenCaptureInternal\$CaptureArgs",
                "android.window.ScreenCapture\$CaptureArgs",
            ) ?: return@feature
            val secureField = findField(argsCls, "mSecureContentPolicy")
                ?: findField(argsCls, "mCaptureSecureLayers") ?: return@feature
            captureCls.declaredMethods
                .filter { it.name == "nativeCaptureDisplay" || it.name == "nativeCaptureLayers" }
                .forEach { method ->
                    method.isAccessible = true
                    module.hook(method).intercept { chain ->
                        if (cfg().flagSecure) {
                            runCatching {
                                val args = chain.args.firstOrNull() ?: return@runCatching
                                if (secureField.type == Int::class.javaPrimitiveType) {
                                    secureField.setInt(args, 1)
                                } else {
                                    secureField.setBoolean(args, true)
                                }
                            }
                        }
                        chain.proceed()
                    }
                }
        }
        // Tắt phát hiện chụp màn hình (Android 14+) và quay màn hình (Android 15+).
        feature(module, "flag_secure_detection") {
            val atmCls = loadClass(cl, "com.android.server.wm.ActivityTaskManagerService")
            val observerCls = loadClass(cl, "android.app.IScreenCaptureObserver")
            val binderCls = loadClass(cl, "android.os.IBinder")
            if (atmCls != null && observerCls != null && binderCls != null) {
                runCatching {
                    val method = atmCls.getDeclaredMethod(
                        "registerScreenCaptureObserver", binderCls, observerCls,
                    ).apply { isAccessible = true }
                    module.hook(method).intercept { chain ->
                        if (cfg().flagSecure) null else chain.proceed()
                    }
                }
            }
            val wmsCls = loadClass(cl, "com.android.server.wm.WindowManagerService")
            val callbackCls = loadClass(cl, "android.window.IScreenRecordingCallback")
            if (wmsCls != null && callbackCls != null) {
                runCatching {
                    val method = wmsCls.getDeclaredMethod(
                        "registerScreenRecordingCallback", callbackCls,
                    ).apply { isAccessible = true }
                    module.hook(method).intercept { chain ->
                        if (cfg().flagSecure) false else chain.proceed()
                    }
                }
            }
        }
    }

    private const val MENU_MARKET = 900
    private const val MENU_CLONE = 999
}
