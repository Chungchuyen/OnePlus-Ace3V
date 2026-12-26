package com.quicktoolbox.kt.volume

import android.app.Dialog
import android.app.NotificationManager
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import java.util.WeakHashMap

/**
 * Hook "Bảng âm lượng" trong SystemUI (v1.4.7), cơ chế viết riêng:
 * chỉ hoạt động khi bảng âm lượng hiện (hook các method show/init của
 * lớp dialog âm lượng ColorOS đã biết trong repo — OplusVolumeDialogImpl,
 * cùng lớp LuckyToolHook đang hook cho cảnh báo tai nghe), không chạy
 * nền, không polling, không thêm phạm vi LSPosed (chỉ com.android.systemui
 * đã có). Không chép code ColorGlass.
 *
 * Cách áp dụng không dựa vào tên field nội bộ: từ đối tượng dialog quét
 * các field theo KIỂU (Dialog/Window/View) để lấy view gốc, tìm thanh
 * trượt âm lượng trong cây view (tên lớp chứa VolumeSeekBar/SeekBar),
 * panel là tổ tiên hẹp nhất còn chứa thanh trượt. Mọi thay đổi bọc
 * runCatching riêng: lỗi ở đây không sập SystemUI và không đụng hook
 * Fluid Cloud/ColorTweaks (khác lớp, khác method; init của dialog được
 * hook thêm một lớp intercept độc lập, vẫn gọi proceed như gốc).
 * Tắt công tắc tổng thì lần hiện bảng kế tiếp khôi phục nguyên trạng.
 */
class VolumePanelModule : XposedModule() {

    @Volatile
    private var prefs: SharedPreferences? = null

    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (!param.isFirstPackage || param.packageName != "com.android.systemui") return
        runCatching { prefs = getRemotePreferences(VolumePanelPrefs.GROUP) }
        val cl = param.defaultClassLoader
        val dialogCls = loadClass(
            cl,
            "com.oplus.systemui.volume.OplusVolumeDialogImpl",
            "com.oplusos.systemui.volume.VolumeDialogImplEx",
        )
        if (dialogCls == null) {
            log(Log.WARN, TAG, "Không thấy lớp dialog âm lượng ColorOS, bỏ qua Bảng âm lượng")
            return
        }
        // Chỉ hook method khai báo ngay trong lớp dialog (không hook method
        // của lớp cha dùng chung như View.onAttachedToWindow).
        val methods = dialogCls.declaredMethods.filter { m ->
            m.name == "init" || m.name.contains("show", ignoreCase = true)
        }.distinctBy { it.name + "/" + it.parameterCount }
        methods.forEach { method ->
            runCatching {
                method.isAccessible = true
                hook(method).intercept { chain ->
                    val result = chain.proceed()
                    runCatching { scheduleApply(chain.thisObject) }
                    result
                }
            }.onFailure { log(Log.ERROR, TAG, "Hook ${method.name} lỗi", it) }
        }
        // Thanh trượt tự khai báo onAttachedToWindow thì hook thêm để áp
        // đúng lúc bảng gắn vào cửa sổ; không khai báo thì bỏ qua.
        val seekCls = loadClass(cl, "com.oplus.systemui.volume.OplusVolumeSeekBar")
        val attach = seekCls?.declaredMethods?.firstOrNull {
            it.name == "onAttachedToWindow" && it.parameterCount == 0
        }
        if (attach != null) {
            runCatching {
                attach.isAccessible = true
                hook(attach).intercept { chain ->
                    val result = chain.proceed()
                    val view = chain.thisObject as? View
                    if (view != null) {
                        view.post { runCatching { applyToRoot(view.rootView) } }
                    }
                    result
                }
            }.onFailure { log(Log.ERROR, TAG, "Hook onAttachedToWindow lỗi", it) }
        }
        log(Log.INFO, TAG, "Bảng âm lượng đã sẵn sàng trong SystemUI (${methods.size} method)")
    }

    private fun loadClass(cl: ClassLoader, vararg names: String): Class<*>? {
        for (name in names) {
            runCatching { return cl.loadClass(name) }
        }
        return null
    }

    private fun config(): VolumePanelPrefs.Config {
        // Đọc lại mỗi lần bảng hiện: cấu hình đổi trong app áp dụng ngay
        // lần hiện kế tiếp, không cần khởi động lại SystemUI.
        val fresh = runCatching { getRemotePreferences(VolumePanelPrefs.GROUP) }.getOrNull()
        if (fresh != null) prefs = fresh
        val p = prefs ?: return VolumePanelPrefs.Config()
        return runCatching { VolumePanelPrefs.read(p) }.getOrDefault(VolumePanelPrefs.Config())
    }

    /** Tìm view gốc từ field theo kiểu, không dựa tên field nội bộ. */
    private fun scheduleApply(dialogObj: Any?) {
        if (dialogObj == null) return
        val roots = LinkedHashSet<View>()
        var cls: Class<*>? = dialogObj.javaClass
        while (cls != null && cls != Any::class.java) {
            for (field in cls.declaredFields) {
                runCatching {
                    field.isAccessible = true
                    when (val v = field.get(dialogObj)) {
                        is Dialog -> v.window?.decorView?.let { roots += it }
                        is Window -> roots += v.decorView
                        is View -> roots += v.rootView ?: v
                    }
                }
            }
            cls = cls.superclass
        }
        for (root in roots) {
            root.post { runCatching { applyToRoot(root) } }
            // Bảng có hoạt ảnh mở: áp lại một lần sau khi layout ổn định.
            root.postDelayed({ runCatching { applyToRoot(root) } }, 90L)
        }
    }

    private fun findSeekBar(view: View): View? {
        val name = view.javaClass.name
        if (name.contains("VolumeSeekBar") || view.javaClass.simpleName.contains("SeekBar")) {
            return view
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findSeekBar(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /** Panel = tổ tiên cao nhất của thanh trượt mà vẫn hẹp hơn 60% màn hình. */
    private fun findPanel(seek: View, root: View): View {
        val screenW = root.resources.displayMetrics.widthPixels
        var panel: View = seek
        var parent = seek.parent as? View
        while (parent != null && parent !== root) {
            if (parent.width in 1..(screenW * 45 / 100)) {
                panel = parent
            } else if (parent.width > screenW * 45 / 100) {
                break
            }
            parent = parent.parent as? View
        }
        return panel
    }

    private data class Orig(
        val lpWidth: Int,
        val lpHeight: Int,
        val gravity: Int?,
        val margins: IntArray?,
        val tx: Float,
        val ty: Float,
        val clip: Boolean,
        val outline: ViewOutlineProvider?,
        val measuredHeight: Int,
        val locX: Int,
        val locY: Int,
    )

    private val originals = WeakHashMap<View, Orig>()
    private val textOriginals = WeakHashMap<TextView, Int>()

    private fun origOf(view: View): Orig = synchronized(originals) {
        originals.getOrPut(view) {
            val lp = view.layoutParams
            val mlp = lp as? ViewGroup.MarginLayoutParams
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            Orig(
                lpWidth = lp?.width ?: ViewGroup.LayoutParams.WRAP_CONTENT,
                lpHeight = lp?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT,
                gravity = (lp as? FrameLayout.LayoutParams)?.gravity,
                margins = mlp?.let {
                    intArrayOf(it.leftMargin, it.topMargin, it.rightMargin, it.bottomMargin)
                },
                tx = view.translationX,
                ty = view.translationY,
                clip = view.clipToOutline,
                outline = view.outlineProvider,
                measuredHeight = view.measuredHeight,
                locX = loc[0],
                locY = loc[1],
            )
        }
    }

    private fun restore(view: View) {
        val orig = synchronized(originals) { originals[view] } ?: return
        view.translationX = orig.tx
        view.translationY = orig.ty
        view.clipToOutline = orig.clip
        view.outlineProvider = orig.outline
        val lp = view.layoutParams ?: return
        lp.width = orig.lpWidth
        lp.height = orig.lpHeight
        if (lp is FrameLayout.LayoutParams && orig.gravity != null) {
            lp.gravity = orig.gravity
        }
        if (lp is ViewGroup.MarginLayoutParams && orig.margins != null) {
            lp.setMargins(orig.margins[0], orig.margins[1], orig.margins[2], orig.margins[3])
        }
        view.layoutParams = lp
    }

    private fun dp(view: View, value: Int): Int =
        (value * view.resources.displayMetrics.density).toInt()


    private fun applyToRoot(root: View, attempt: Int = 0) {
        val seek = findSeekBar(root) ?: return
        // Chưa layout xong thì chờ tối đa vài nhịp, không áp mù khi kích
        // thước/vị trí còn 0 (v1.4.7 áp lúc này đẩy thanh khỏi màn hình).
        if (seek.width == 0 || seek.height == 0 || seek.visibility != View.VISIBLE) {
            if (attempt < 5) {
                root.postDelayed({ runCatching { applyToRoot(root, attempt + 1) } }, 60L)
            }
            return
        }
        val panel = findPanel(seek, root)
        val screenW = root.resources.displayMetrics.widthPixels
        // Nhận diện không chắc chắn (panel quá rộng) thì bỏ qua về gốc,
        // tuyệt đối không làm mất thanh âm lượng/nút phụ đề.
        if (panel.width > screenW * 45 / 100) return
        val cfg = config()
        if (!cfg.enabled) {
            restore(panel)
            restore(seek)
            restoreTexts(panel)
            removeQuickButtons(root)
            return
        }
        val panelOrig = origOf(panel)
        val seekOrig = origOf(seek)
        val landscape = root.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        val lenPct = if (landscape) cfg.lenLandscape else cfg.lenPortrait

        // Độ dài: chỉ khi khác 100% và chiều cao gốc cố định (>0).
        // Không dùng measuredHeight làm gốc (có thể là chiều cao tạm).
        runCatching {
            if (lenPct != 100 && seekOrig.lpHeight > 0) {
                seek.layoutParams?.let { lp ->
                    lp.height = seekOrig.lpHeight * lenPct / 100
                    seek.layoutParams = lp
                }
            }
            if (lenPct != 100 && panelOrig.lpHeight > 0) {
                panel.layoutParams?.let { lp ->
                    lp.height = panelOrig.lpHeight * lenPct / 100
                    panel.layoutParams = lp
                }
            }
        }

        // Vị trí: tính TUYỆT ĐỐI từ vị trí gốc đã lưu, áp bao nhiêu lần
        // cũng một kết quả (v1.4.7 cộng dồn translation mỗi lần áp nên
        // thanh bị đẩy dần ra khỏi màn hình). Luôn kẹp trong màn hình.
        runCatching {
            val screenH = root.resources.displayMetrics.heightPixels
            val margin = dp(panel, 12)
            val lp = panel.layoutParams
            if (lp is FrameLayout.LayoutParams) {
                lp.gravity = (if (cfg.side == 0) Gravity.LEFT else Gravity.RIGHT) or
                    Gravity.CENTER_VERTICAL
                lp.leftMargin = margin
                lp.rightMargin = margin
                panel.layoutParams = lp
                panel.translationX = panelOrig.tx
            } else if (panel.width > 0) {
                val baseLeft = panelOrig.locX - panelOrig.tx
                val targetLeft = if (cfg.side == 0) margin
                else screenW - margin - panel.width
                panel.translationX = panelOrig.tx +
                    (targetLeft - baseLeft).coerceIn(-screenW.toFloat(), screenW.toFloat())
            }
            val maxShift = ((screenH - panel.height) / 2 - margin).coerceAtLeast(0)
            panel.translationY = panelOrig.ty +
                (cfg.vertical - 50) / 50f * maxShift
        }

        // Bo góc: 0 = giữ gốc.
        runCatching {
            if (cfg.corner > 0) {
                val radius = dp(panel, cfg.corner).toFloat()
                panel.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, radius)
                    }
                }
                panel.clipToOutline = true
            } else {
                panel.clipToOutline = panelOrig.clip
                panel.outlineProvider = panelOrig.outline
            }
        }

        runCatching { applyHideName(panel, cfg.hideName) }

        runCatching {
            if (cfg.quickButtons) {
                showQuickButtons(root, panel, cfg)
            } else {
                removeQuickButtons(root)
            }
        }

        // Lưới an toàn: sau layout, thanh trượt phải còn trong màn hình;
        // lệch ra ngoài thì khôi phục nguyên trạng gốc ngay.
        root.post {
            runCatching {
                val loc = IntArray(2)
                seek.getLocationOnScreen(loc)
                val screenH = root.resources.displayMetrics.heightPixels
                val onScreen = seek.visibility == View.VISIBLE &&
                    loc[0] + seek.width > 0 && loc[0] < screenW &&
                    loc[1] + seek.height > 0 && loc[1] < screenH
                if (!onScreen) {
                    restore(panel)
                    restore(seek)
                    restoreTexts(panel)
                    removeQuickButtons(root)
                }
            }
        }
    }

    private fun collectTexts(view: View, out: MutableList<TextView>) {
        if (view is TextView) out += view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTexts(view.getChildAt(i), out)
        }
    }

    private fun applyHideName(panel: View, hide: Boolean) {
        val texts = mutableListOf<TextView>()
        collectTexts(panel, texts)
        for (tv in texts) {
            synchronized(textOriginals) {
                if (!textOriginals.containsKey(tv)) textOriginals[tv] = tv.visibility
            }
            val text = tv.text?.toString()?.trim().orEmpty()
            val numeric = text.isEmpty() || text.all { it.isDigit() || it == '%' || it == '.' }
            if (numeric) continue
            tv.visibility = if (hide) View.GONE
            else synchronized(textOriginals) { textOriginals[tv] } ?: View.VISIBLE
        }
    }

    private fun restoreTexts(panel: View) {
        val texts = mutableListOf<TextView>()
        collectTexts(panel, texts)
        for (tv in texts) {
            val orig = synchronized(textOriginals) { textOriginals[tv] }
            if (orig != null) tv.visibility = orig
        }
    }

    private fun removeQuickButtons(root: View) {
        val host = root as? ViewGroup ?: return
        val existing = host.findViewWithTag<View>(QUICK_TAG) ?: return
        host.removeView(existing)
    }


    /** Nút icon tròn như ô Cài đặt nhanh (Nguyễn chốt v1.4.8): chuông /
     *  rung / im lặng / Không làm phiền, đang chọn nền trắng icon tối. */
    private class IconBtn(
        ctx: android.content.Context,
        val kind: Int, // 0 chuông, 1 rung, 2 im lặng, 3 không làm phiền
    ) : View(ctx) {
        var selected: Boolean = false
            set(v) { field = v; invalidate() }
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        init {
            isClickable = true
            isFocusable = true
        }

        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            bg.color = if (selected) Color.WHITE else 0xCC2C2C2E.toInt()
            canvas.drawCircle(cx, cy, r, bg)
            val ink = if (selected) 0xFF1C1C1E.toInt() else Color.WHITE
            fg.color = ink
            fg.strokeWidth = 2f * d
            fill.color = ink
            val u = r / 24f // đơn vị vẽ theo lưới 48
            when (kind) {
                0, 2 -> { // chuông
                    val path = Path().apply {
                        moveTo(cx - 9 * u, cy + 8 * u)
                        cubicTo(cx - 9 * u, cy - 2 * u, cx - 7 * u, cy - 9 * u, cx, cy - 11 * u)
                        cubicTo(cx + 7 * u, cy - 9 * u, cx + 9 * u, cy - 2 * u, cx + 9 * u, cy + 8 * u)
                        close()
                    }
                    canvas.drawPath(path, fg)
                    canvas.drawCircle(cx, cy + 12 * u, 2.2f * u, fill)
                    canvas.drawCircle(cx, cy - 13 * u, 1.8f * u, fill)
                    if (kind == 2) {
                        canvas.drawLine(cx - 12 * u, cy + 12 * u, cx + 12 * u, cy - 12 * u, fg)
                    }
                }
                1 -> { // rung: điện thoại + sóng hai bên
                    canvas.drawRoundRect(
                        RectF(cx - 5 * u, cy - 11 * u, cx + 5 * u, cy + 11 * u),
                        2.5f * u, 2.5f * u, fg,
                    )
                    for (side in intArrayOf(-1, 1)) {
                        canvas.drawLine(
                            cx + side * 10 * u, cy - 6 * u,
                            cx + side * 10 * u, cy + 6 * u, fg,
                        )
                        canvas.drawLine(
                            cx + side * 14 * u, cy - 9 * u,
                            cx + side * 14 * u, cy + 9 * u, fg,
                        )
                    }
                }
                else -> { // trăng khuyết Không làm phiền
                    val path = Path().apply {
                        addArc(
                            RectF(cx - 11 * u, cy - 11 * u, cx + 11 * u, cy + 11 * u),
                            60f, 240f,
                        )
                        arcTo(
                            RectF(cx - 3 * u, cy - 11 * u, cx + 15 * u, cy + 11 * u),
                            -60f, -240f, false,
                        )
                        close()
                    }
                    canvas.drawPath(path, fill)
                }
            }
        }
    }

    private fun showQuickButtons(root: View, panel: View, cfg: VolumePanelPrefs.Config) {
        val host = root as? FrameLayout ?: return
        val ctx = panel.context
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        val notif = ctx.getSystemService(NotificationManager::class.java)

        fun dndOn(): Boolean = notif != null &&
            notif.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            notif.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        var container = host.findViewWithTag<LinearLayout>(QUICK_TAG)
        if (container == null) {
            container = LinearLayout(ctx).apply {
                tag = QUICK_TAG
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                elevation = 24f * resources.displayMetrics.density
            }
            val size = dp(panel, 48)
            val gap = dp(panel, 8)
            val buttons = (0..3).map { kind ->
                IconBtn(ctx, kind).apply {
                    contentDescription = when (kind) {
                        0 -> "Chuông"
                        1 -> "Rung"
                        2 -> "Im lặng"
                        else -> "Không làm phiền"
                    }
                }
            }
            fun refresh() {
                buttons[0].selected = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
                buttons[1].selected = audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE
                buttons[2].selected = audio.ringerMode == AudioManager.RINGER_MODE_SILENT
                buttons[3].selected = dndOn()
            }
            buttons[0].setOnClickListener {
                runCatching { audio.ringerMode = AudioManager.RINGER_MODE_NORMAL }
                refresh()
            }
            buttons[1].setOnClickListener {
                runCatching { audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
                refresh()
            }
            buttons[2].setOnClickListener {
                runCatching { audio.ringerMode = AudioManager.RINGER_MODE_SILENT }
                refresh()
            }
            buttons[3].setOnClickListener {
                runCatching {
                    val nm = notif ?: return@runCatching
                    nm.setInterruptionFilter(
                        if (dndOn()) NotificationManager.INTERRUPTION_FILTER_ALL
                        else NotificationManager.INTERRUPTION_FILTER_NONE
                    )
                }
                refresh()
            }
            buttons.forEachIndexed { i, btn ->
                container.addView(
                    btn,
                    LinearLayout.LayoutParams(size, size).apply {
                        if (i > 0) topMargin = gap
                    },
                )
            }
            host.addView(container)
            refresh()
        } else {
            // Đồng bộ trạng thái chọn thật mỗi lần bảng hiện.
            for (i in 0 until container.childCount) {
                val btn = container.getChildAt(i) as? IconBtn ?: continue
                btn.selected = when (btn.kind) {
                    0 -> audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
                    1 -> audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE
                    2 -> audio.ringerMode == AudioManager.RINGER_MODE_SILENT
                    else -> dndOn()
                }
            }
        }
        // Cột icon ở phía trong panel, không che thanh trượt/nút phụ đề.
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        val sideMargin = panel.width + dp(panel, 28)
        if (cfg.side == 1) {
            lp.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            lp.rightMargin = sideMargin
        } else {
            lp.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
            lp.leftMargin = sideMargin
        }
        container.layoutParams = lp
        container.translationY = panel.translationY
        container.bringToFront()
    }

    companion object {
        private const val TAG = "OnePlusAce3V-VolumePanel"
        private const val QUICK_TAG = "qt_volume_quick_buttons"
    }
}
