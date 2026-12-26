package com.quicktoolbox.kt.volume

import android.app.Dialog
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
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.zopulus.coogle.FeatureConfig
import io.github.zopulus.coogle.FeaturePolicy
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
        // Nút Phụ đề trực tiếp là của hệ thống/Coogle, module này không
        // được làm nó biến mất (v1.4.7/v1.4.8 Nguyễn báo mất nút phụ đề
        // cả thu gọn lẫn mở rộng). Bảo vệ nó trước và sau mọi thay đổi.
        ensureCaptionVisible(root)
        if (!cfg.hideName) ensureColumnLabels(root)
        if (!cfg.enabled) {
            restore(panel)
            restore(seek)
            restoreTexts(panel)
            removeQuickButtons(root)
            ensureCaptionVisible(root)
            return
        }
        val landscape0 = root.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        val len0 = if (landscape0) cfg.lenLandscape else cfg.lenPortrait
        // Cấu hình mặc định (phải/giữa/100%/bo gốc/không ẩn tên) thì
        // KHÔNG động vào panel/thanh trượt chút nào: mọi lần relayout,
        // đổi gravity/margin/clip đều có thể làm nút phụ đề (view anh em
        // hoặc con tràn ngoài panel) bị cắt/mất. Chỉ thêm nút chuyển
        // chế độ và bảo vệ nút phụ đề.
        if (cfg.side == 1 && cfg.vertical == 50 && len0 == 100 &&
            cfg.corner == 0 && !cfg.hideName
        ) {
            restore(panel)
            restore(seek)
            restoreTexts(panel)
            runCatching {
                if (cfg.quickButtons) showQuickButtons(root, panel, cfg)
                else removeQuickButtons(root)
            }
            ensureCaptionVisible(root)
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

        // Không cắt con tràn ngoài panel: nút phụ đề có thể nằm dưới
        // thanh trượt, tràn khỏi khung panel hẹp; clipChildren/clipToOutline
        // mặc định của ViewGroup cắt mất nó khi panel bị relayout.
        runCatching {
            var anc: View? = panel
            while (anc != null && anc !== root) {
                (anc as? ViewGroup)?.clipChildren = false
                (anc as? ViewGroup)?.clipToPadding = false
                anc = anc.parent as? View
            }
        }

        // Bo góc: 0 = giữ gốc. Nút phụ đề nằm trong panel thì không
        // clipToOutline, kẻo outline bo góc cắt mất nút.
        runCatching {
            val captionInPanel = findCaptionButton(panel) != null
            if (cfg.corner > 0 && !captionInPanel) {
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
                val caption = findCaptionButton(root)
                val captionLost = caption != null && liveCaptionOn() &&
                    caption.visibility != View.VISIBLE
                if (!onScreen || captionLost) {
                    restore(panel)
                    restore(seek)
                    restoreTexts(panel)
                    removeQuickButtons(root)
                }
                ensureCaptionVisible(root)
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
        // Không ẩn tên thì không động vào chữ nào: bản cũ ghi lại
        // visibility lúc đầu (có thể đang GONE trong lúc panel dựng/
        // hoạt ảnh) rồi ép lại mỗi lần áp, làm nhãn/nút biến mất vĩnh
        // viễn. Chỉ khôi phục đúng những chữ mình đã ẩn.
        if (!hide) {
            restoreTexts(panel)
            return
        }
        val texts = mutableListOf<TextView>()
        collectTexts(panel, texts)
        for (tv in texts) {
            if (tv.visibility != View.VISIBLE) continue
            // Không ẩn chữ trong view bấm được (nút phụ đề/nút ...).
            var anc: View? = tv
            var inClickable = false
            while (anc != null && anc !== panel) {
                if (anc.isClickable) { inClickable = true; break }
                anc = anc.parent as? View
            }
            if (inClickable) continue
            val text = tv.text?.toString()?.trim().orEmpty()
            val numeric = text.isEmpty() || text.all { it.isDigit() || it == '%' || it == '.' }
            if (numeric) continue
            synchronized(textOriginals) { textOriginals[tv] = tv.visibility }
            tv.visibility = View.GONE
        }
    }

    private fun restoreTexts(panel: View) {
        val texts = mutableListOf<TextView>()
        collectTexts(panel, texts)
        for (tv in texts) {
            val orig = synchronized(textOriginals) { textOriginals.remove(tv) }
            if (orig != null) tv.visibility = orig
        }
    }

    private fun removeQuickButtons(root: View) {
        val host = root as? ViewGroup ?: return
        val existing = host.findViewWithTag<View>(QUICK_TAG) ?: return
        host.removeView(existing)
    }


    private fun liveCaptionOn(): Boolean =
        runCatching { FeatureConfig.enabled(FeaturePolicy.LIVE_CAPTION) }
            .getOrDefault(false)

    /**
     * Tìm nút Phụ đề trực tiếp theo nhiều dấu hiệu: mô tả nội dung,
     * tên id resource, tên lớp chứa caption/odi. Bản cũ chỉ xét mô tả
     * nên thường không tìm thấy, nút chuyển chế độ rơi vào vị trí dự
     * phòng và nút phụ đề không được bảo vệ.
     */
    private fun findCaptionButton(view: View): View? {
        val out = mutableListOf<View>()
        collectCaptionButtons(view, out)
        // Ưu tiên view đang hiện và bấm được.
        return out.firstOrNull { it.visibility == View.VISIBLE && it.isClickable }
            ?: out.firstOrNull { it.visibility == View.VISIBLE }
            ?: out.firstOrNull()
    }

    private fun collectCaptionButtons(view: View, out: MutableList<View>) {
        if (view.tag == QUICK_TAG) return
        val cd = view.contentDescription?.toString()?.lowercase().orEmpty()
        val cls = view.javaClass.name.lowercase()
        val entry = if (view.id != View.NO_ID) {
            runCatching {
                view.resources.getResourceEntryName(view.id).lowercase()
            }.getOrDefault("")
        } else ""
        val hit = cd.contains("phụ đề") || cd.contains("caption") ||
            entry.contains("caption") || entry.contains("odi") ||
            cls.contains("caption") || cls.contains("odi")
        if (hit) out += view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectCaptionButtons(view.getChildAt(i), out)
            }
        }
    }

    /**
     * Giữ nút phụ đề hiện khi tính năng Phụ đề trực tiếp đang bật:
     * chỉ ép chính nút (visibility + alpha), không ép view cha để
     * tránh hiện nhầm panel mở rộng. Tính năng tắt thì không động.
     */
    private fun ensureCaptionVisible(root: View) {
        if (!liveCaptionOn()) return
        val caption = findCaptionButton(root) ?: return
        if (caption.visibility != View.VISIBLE) caption.visibility = View.VISIBLE
        if (caption.alpha < 1f) caption.alpha = 1f
    }

    /**
     * Khôi phục nhãn cột ở panel mở rộng (Nguyễn báo v1.4.8 mất chữ
     * cột đa phương tiện, cột đầu chỉ còn icon loa trong khi Chuông/
     * Thông báo/Chuông báo có chữ): cột đầu là cột module động vào,
     * nhãn của nó bị ép ẩn bởi cơ chế ẩn tên cũ. Khi không ẩn tên,
     * nhãn cột âm lượng đã biết phải hiện.
     */
    private fun ensureColumnLabels(root: View) {
        val texts = mutableListOf<TextView>()
        collectTexts(root, texts)
        val labels = setOf(
            "đa phương tiện", "media", "chuông", "thông báo",
            "chuông báo", "báo thức", "âm lượng hệ thống",
        )
        for (tv in texts) {
            val text = tv.text?.toString()?.trim()?.lowercase().orEmpty()
            if (text in labels && tv.visibility != View.VISIBLE) {
                tv.visibility = View.VISIBLE
                if (tv.alpha < 1f) tv.alpha = 1f
            }
        }
    }

    private fun countSeekBars(view: View): Int {
        var n = if (view.javaClass.name.contains("VolumeSeekBar") ||
            view.javaClass.simpleName.contains("SeekBar")
        ) 1 else 0
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) n += countSeekBars(view.getChildAt(i))
        }
        return n
    }

    /**
     * MỘT nút chuyển chế độ âm thanh duy nhất (Nguyễn chốt v1.4.9):
     * icon tròn nền kính mờ giống nút phụ đề, đặt phía trên nút phụ
     * đề ở panel thu gọn, ấn xoay vòng Chuông -> Rung -> Im lặng,
     * icon đổi theo trạng thái thật. Không còn cột 3 icon ở panel
     * mở rộng, không nút Không làm phiền.
     */
    private class ModeBtn(ctx: android.content.Context) : View(ctx) {
        var kind: Int = 0 // 0 chuông, 1 rung, 2 im lặng
            set(v) { field = v; invalidate() }
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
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
            // Kính mờ như nút phụ đề: nền tối trong mờ + viền sáng mảnh.
            bg.color = 0x803A3A3C.toInt()
            canvas.drawCircle(cx, cy, r, bg)
            rim.color = 0x40FFFFFF
            rim.strokeWidth = 1f * d
            canvas.drawCircle(cx, cy, r - rim.strokeWidth / 2f, rim)
            fg.color = Color.WHITE
            fg.strokeWidth = 2f * d
            fill.color = Color.WHITE
            val u = r / 24f
            when (kind) {
                0, 2 -> { // chuông (2 = chuông gạch chéo, im lặng)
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
                else -> { // rung: điện thoại + sóng hai bên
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
            }
        }
    }

    private fun showQuickButtons(root: View, panel: View, cfg: VolumePanelPrefs.Config) {
        val host = root as? FrameLayout ?: return
        // Panel mở rộng (nhiều thanh trượt) không hiện nút chuyển:
        // nút chỉ ở panel thu gọn, phía trên nút phụ đề.
        if (countSeekBars(root) > 1) {
            removeQuickButtons(root)
            return
        }
        val ctx = panel.context
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        ensureCaptionVisible(root)
        val caption = findCaptionButton(root)

        var btn = host.findViewWithTag<View>(QUICK_TAG) as? ModeBtn
        if (btn == null) {
            // Gỡ view cũ cùng tag (cột 3 icon bản trước) nếu còn.
            host.findViewWithTag<View>(QUICK_TAG)?.let { host.removeView(it) }
            btn = ModeBtn(ctx).apply { tag = QUICK_TAG }
            host.addView(btn)
        }
        val button = btn
        fun refresh() {
            button.kind = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_VIBRATE -> 1
                AudioManager.RINGER_MODE_SILENT -> 2
                else -> 0
            }
            button.contentDescription = when (button.kind) {
                1 -> "Chế độ âm thanh: Rung. Ấn để chuyển Im lặng"
                2 -> "Chế độ âm thanh: Im lặng. Ấn để chuyển Chuông"
                else -> "Chế độ âm thanh: Chuông. Ấn để chuyển Rung"
            }
        }
        button.setOnClickListener {
            runCatching {
                audio.ringerMode = when (audio.ringerMode) {
                    AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                    AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
            }
            refresh()
        }
        refresh()

        // Kích thước bằng nút phụ đề nếu đo được, không thì 48dp;
        // căn giữa theo nút phụ đề, đặt ngay phía trên nó.
        val size = caption?.width?.takeIf { it > 0 } ?: dp(panel, 48)
        val lp = FrameLayout.LayoutParams(size, size)
        val capLoc = IntArray(2)
        caption?.getLocationOnScreen(capLoc)
        val rootLoc = IntArray(2)
        root.getLocationOnScreen(rootLoc)
        if (caption != null && caption.width > 0 && capLoc[1] - rootLoc[1] > size) {
            lp.gravity = Gravity.TOP or Gravity.LEFT
            lp.leftMargin = (capLoc[0] - rootLoc[0] + caption.width / 2 - size / 2)
                .coerceAtLeast(dp(panel, 4))
            lp.topMargin = capLoc[1] - rootLoc[1] - size - dp(panel, 10)
        } else {
            // Không tìm thấy nút phụ đề: đặt cạnh panel phía trong,
            // không che thanh trượt.
            val sideMargin = panel.width + dp(panel, 28)
            if (cfg.side == 1) {
                lp.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                lp.rightMargin = sideMargin
            } else {
                lp.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                lp.leftMargin = sideMargin
            }
        }
        button.layoutParams = lp
        button.translationY = 0f
        button.bringToFront()
        ensureCaptionVisible(root)
    }

    companion object {
        private const val TAG = "OnePlusAce3V-VolumePanel"
        private const val QUICK_TAG = "qt_volume_quick_buttons"
    }
}
