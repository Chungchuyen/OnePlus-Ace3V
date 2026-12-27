package com.quicktoolbox.kt

import android.content.Context
import android.content.res.Configuration
import com.topjohnwu.superuser.Shell
import org.json.JSONObject

/**
 * Cài đặt giao diện DÙNG CHUNG giữa app chính (WebView) và OnePlus Guard (Compose).
 *
 * Nguồn chuẩn trong app: SharedPreferences "qt_ui_shared" (cùng package nên hai màn
 * đọc/ghi trực tiếp, không cần root, không chờ shell). Mỗi khoá có mốc sửa riêng
 * (rev_<khoá>, mili-giây) để biết bên nào sửa sau cùng.
 *
 * Bản sao bền ngoài app: file /data/adb/quick_toolbox/ui_{theme,style,accent,lang}
 * (+ ui_rev_<khoá>) do tb.sh ghi khi sửa ở app chính / WebUI module, và do
 * [syncWithRootFiles] đối chiếu khi Guard mở. Nhờ vậy sửa ở WebUI module (không có
 * Bridge) hay xoá dữ liệu WebView cũng không làm lệch hai màn.
 *
 * Khoá/giá trị:
 *  - theme:  auto | light | dark | amoled
 *  - style:  m3 | coui (giá trị cũ "apple" tự chuyển thành coui; máy chưa
 *    từng chọn kiểu thì mặc định coui, máy đã lưu m3 giữ nguyên m3)
 *  - accent: khoá cũ giữ để xuất/nhập cấu hình cũ không vỡ; v1.4.0 bỏ
 *    chọn màu nổi bật nên luôn chuẩn hoá về "" (màu cố định họ
 *    System/Light/Dark của thư viện COUI, không Monet), giá trị cũ trên máy bị bỏ qua an toàn.
 *  - lang:   vi (chỉ tiếng Việt từ 2026-12-27)
 * Khoá phụ (chỉ SharedPreferences, không file ui_*): accent_custom (khoá
 * cũ, luôn chuẩn hoá về "" như accent), favorites/recents và
 * dark_style (kiểu tối COUI: system | enhanced | medium | gentle, mặc định
 * system = theo hệ thống; theme=amoled luôn ép enhanced ở tầng theme).
 * Nằm trong qt_ui_shared nên đi kèm xuất/nhập cấu hình toàn app. dark_style
 * là khoá phụ mới, không đổi tên/giá trị bốn khoá cũ ở trên.
 */
object UiPrefs {
    val KEYS = listOf("theme", "style", "accent", "lang")

    private val DEFAULTS = mapOf(
        "theme" to "auto",
        // v1.3.9: máy chưa từng chọn kiểu giao diện dùng COUI; giá trị đã
        // lưu (kể cả "m3") vẫn đọc nguyên như cũ ở read().
        "style" to "coui",
        "accent" to "",
        "lang" to "vi",
        "dark_style" to "system"
    )

    private val FILES = mapOf(
        "theme" to "ui_theme",
        "style" to "ui_style",
        "accent" to "ui_accent",
        "lang" to "ui_lang"
    )

    private const val PREFS = "qt_ui_shared"
    private const val CONF = "/data/adb/quick_toolbox"

    data class Snapshot(
        val values: Map<String, String>,
        val revs: Map<String, Long>,
        val present: Set<String>,
        /** Kiểu tối COUI đã chuẩn hoá: system | enhanced | medium | gentle. */
        val darkStyle: String = "system"
    ) {
        operator fun get(key: String): String = values[key] ?: DEFAULTS[key].orEmpty()
        fun rev(key: String): Long = revs[key] ?: 0L
        fun has(key: String): Boolean = key in present
    }

    /** Chuẩn hoá + kiểm tra giá trị; null = không hợp lệ (không ghi). */
    private val EXTRA_KEYS = setOf("accent_custom", "favorites", "recents", "dark_style")

    fun normalize(key: String, raw: String?): String? {
        if (key in EXTRA_KEYS) {
            val v = raw?.trim() ?: return null
            return when (key) {
                "dark_style" -> v.lowercase()
                    .takeIf { it in setOf("system", "enhanced", "medium", "gentle") }
                // Khoá màu cũ: nhận mọi giá trị cũ nhưng luôn về rỗng.
                "accent_custom" -> ""
                // JSON mảng chuỗi ngắn; chặn giá trị lạ/quá dài từ Bridge.
                else -> v.takeIf { it.length <= 4096 && it.startsWith("[") && it.endsWith("]") }
            }
        }
        val v = raw?.trim()?.lowercase() ?: return null
        return when (key) {
            "theme" -> v.takeIf { it in setOf("auto", "light", "dark", "amoled") }
            // Kiểu cũ đã gỡ: máy còn lưu "apple" thì đọc/ghi thành COUI.
            "style" -> when (v) {
                "m3", "coui" -> v
                "apple" -> "coui"
                else -> null
            }
            // App chỉ giữ tiếng Việt (Nguyễn chốt 2026-12-27): máy còn lưu
            // "en" (kể cả nhập backup cũ) đều đọc/ghi thành "vi".
            "lang" -> "vi"
            // Khoá màu cũ: nhận mọi giá trị cũ nhưng luôn về rỗng, màu
            // toàn app theo màu cố định thư viện COUI, không Monet (v1.4.1).
            "accent" -> ""
            else -> null
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(context: Context): Snapshot {
        val p = prefs(context)
        val values = HashMap<String, String>()
        val revs = HashMap<String, Long>()
        val present = HashSet<String>()
        for (key in KEYS) {
            val v = normalize(key, p.getString(key, null))
            if (v != null && p.contains(key)) {
                values[key] = v
                present.add(key)
            } else {
                values[key] = DEFAULTS[key].orEmpty()
            }
            revs[key] = p.getLong("rev_$key", 0L)
        }
        val darkStyle = normalize("dark_style", p.getString("dark_style", null)) ?: "system"
        values["dark_style"] = darkStyle
        return Snapshot(values, revs, present, darkStyle)
    }

    /** Kiểu tối COUI hiện tại (khoá phụ dark_style, mặc định theo hệ thống). */
    fun darkStyle(context: Context): String = read(context).darkStyle

    /**
     * Ghi một khoá. [rev] mặc định là thời điểm hiện tại; khi nhận giá trị từ file
     * (tb.sh) thì truyền rev của file để giữ đúng thứ tự sửa sau cùng.
     */
    fun write(context: Context, key: String, raw: String?, rev: Long = System.currentTimeMillis()): Boolean {
        val v = normalize(key, raw) ?: return false
        prefs(context).edit()
            .putString(key, v)
            .putLong("rev_$key", rev)
            .apply()
        return true
    }

    /**
     * Màu nền cửa sổ khớp chủ đề/kiểu hiện tại, để lúc chuyển màn (trượt/mờ)
     * không lóe nền trắng/đen trái ngược với giao diện sắp hiện.
     */
    fun windowBackgroundColor(context: Context): Int {
        val s = read(context)
        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (s["theme"]) {
            "light" -> false
            "dark", "amoled" -> true
            else -> systemDark
        }
        // Nền cửa sổ chỉ để chống lóe khi chuyển màn: COUI lấy gần đúng
        // backgroundWithCard của thư viện (sáng #F0F1F2; tối theo kiểu tối:
        // enhanced đen L*0, medium/gentle xám nâng dần, system giữ xám
        // trung bình gần đúng vì ngoài composition không đọc được kiểu tối
        // hệ thống). AMOLED đen tuyền thật. M3 giữ nguyên màu cũ.
        return when {
            s["theme"] == "amoled" -> 0xFF000000.toInt()
            dark && s["style"] == "coui" -> when (s.darkStyle) {
                "enhanced" -> 0xFF000000.toInt()
                "gentle" -> 0xFF242628.toInt()
                else -> 0xFF16181A.toInt()
            }
            dark -> 0xFF111318.toInt()
            s["style"] == "coui" -> 0xFFF0F1F2.toInt()
            else -> 0xFFF9F9FF.toInt()
        }
    }

    /** JSON cho Bridge đưa sang app.js: giá trị + rev_<khoá> + has_<khoá> (1/0). */
    fun json(context: Context): String {
        val s = read(context)
        val o = JSONObject()
        val p = prefs(context)
        for (key in EXTRA_KEYS) {
            o.put(key, if (key == "dark_style") s.darkStyle else p.getString(key, "") ?: "")
        }
        for (key in KEYS) {
            o.put(key, s[key])
            o.put("rev_$key", s.rev(key))
            o.put("has_$key", if (s.has(key)) 1 else 0)
        }
        return o.toString()
    }

    /**
     * Đối chiếu với file ui_* bằng root (CHẶN luồng gọi — chỉ gọi từ IO).
     * Khoá nào file mới hơn thì nhận vào SharedPreferences; khoá nào
     * SharedPreferences mới hơn và khác file thì ghi ngược ra file để WebUI
     * module cũng theo. Không có root / lệnh lỗi: giữ nguyên, không ném lỗi.
     */
    fun syncWithRootFiles(context: Context): Snapshot {
        val before = read(context)
        val readScript = buildString {
            append("d=$CONF; ")
            for (key in KEYS) {
                append("printf '%s=%s\\n' '$key' \"\$(head -n1 \"\$d/${FILES[key]}\" 2>/dev/null)\"; ")
                append("printf 'rev_$key=%s\\n' \"\$(head -n1 \"\$d/ui_rev_$key\" 2>/dev/null)\"; ")
            }
            append("true")
        }
        val result = runCatching { Shell.cmd(readScript).exec() }.getOrNull()
        if (result == null || !result.isSuccess) return before

        val fileValues = HashMap<String, String?>()
        val fileRevs = HashMap<String, Long>()
        for (line in result.out) {
            val i = line.indexOf('=')
            if (i <= 0) continue
            val k = line.substring(0, i).trim()
            val v = line.substring(i + 1).trim()
            if (k.startsWith("rev_")) fileRevs[k.removePrefix("rev_")] = v.toLongOrNull() ?: 0L
            else fileValues[k] = v
        }

        // File mới hơn (hoặc chưa từng có trong app mà file đã có, vd. style/accent
        // từ bản cũ): nhận vào. Accent rỗng chỉ tính là "đã chọn mặc định" khi có rev.
        for (key in KEYS) {
            val raw = fileValues[key] ?: continue
            val fileRev = fileRevs[key] ?: 0L
            val v = normalize(key, raw) ?: continue
            val fileHasValue = raw.isNotEmpty() || fileRev > 0L
            if (fileHasValue && (fileRev > before.rev(key) || !before.has(key))) {
                write(context, key, v, fileRev)
            }
        }

        // App mới hơn file: ghi ngược ra file (giá trị đã qua normalize nên an toàn
        // khi đưa vào script; chỉ gồm chữ thường/số/rỗng).
        val after = read(context)
        val mirror = KEYS.filter { key ->
            after.has(key) && after.rev(key) > (fileRevs[key] ?: 0L) &&
                after[key] != (normalize(key, fileValues[key]) ?: DEFAULTS[key])
        }
        if (mirror.isNotEmpty()) {
            val writeScript = buildString {
                append("mkdir -p $CONF || exit 1; ")
                for (key in mirror) {
                    val v = after[key]
                    if (key == "accent" && v.isEmpty()) append("rm -f $CONF/${FILES[key]}; ")
                    else append("printf '%s\\n' '$v' > $CONF/${FILES[key]}; ")
                    append("printf '%s\\n' '${after.rev(key)}' > $CONF/ui_rev_$key; ")
                }
                append("true")
            }
            runCatching { Shell.cmd(writeScript).exec() }
        }
        return read(context)
    }
}
