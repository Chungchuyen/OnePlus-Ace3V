package net.rainview.colortweaks.ui

import android.content.Context
import androidx.annotation.StringRes
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.PrefKeys
import java.text.Normalizer
import java.util.Locale

data class FeatureItemSpec(
    val id: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val summaryRes: Int,
    @param:StringRes val categoryRes: Int,
    val scopePackage: String,
    @param:StringRes val scopeFallbackNameRes: Int,
    val route: Route,
    val keywords: List<String> = emptyList(),
    val alwaysVisible: Boolean = false,
)

data class ResolvedFeatureItem(
    val spec: FeatureItemSpec,
    val title: String,
    val summary: String,
    val scopeName: String,
    val categoryName: String,
    val keywords: String,
)

object FeatureRegistry {
    val features: List<FeatureItemSpec> = listOf(
        FeatureItemSpec(
            id = "downloads",
            titleRes = R.string.ct_dl_name,
            summaryRes = R.string.ct_dl_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "tai xuong", "download", "cap nhat", "update", "them link",
                "dan link", "paste link", "chia se link", "share link",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_video",
            titleRes = R.string.ct_dl_video_feature_title,
            summaryRes = R.string.ct_dl_video_feature_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "tai video", "video download", "facebook", "fb", "tiktok",
                "tik tok", "youtube", "yt", "yt-dlp", "ytdlp", "chat luong video",
                "1080p", "720p", "480p", "chi tieng", "audio only", "mp4", "mp3",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_video_engine",
            titleRes = R.string.ct_dl_video_engine_title,
            summaryRes = R.string.ct_dl_video_engine_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "video engine", "companion", "bo tai video", "cai companion",
                "cap nhat companion", "go companion", "yt-dlp", "ytdlp",
                "python", "ffmpeg", "nightly", "stable",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_github_updates",
            titleRes = R.string.ct_dl_github_update_feature_title,
            summaryRes = R.string.ct_dl_github_update_feature_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "github", "cap nhat ung dung", "app update", "release",
                "theo doi github", "track repository", "repo", "apk moi",
                "pre-release", "prerelease",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_direct",
            titleRes = R.string.ct_dl_direct_feature_title,
            summaryRes = R.string.ct_dl_direct_feature_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "tai file", "file download", "nhieu doan", "multi segment",
                "idm", "link truc tiep", "direct link", "tam dung", "pause",
                "tai tiep", "resume", "hang doi", "queue", "apk", "zip",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_unzip",
            titleRes = R.string.ct_dl_unzip_feature_title,
            summaryRes = R.string.ct_dl_unzip_feature_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "giai nen", "unzip", "extract", "zip", "tu giai nen",
                "auto unzip", "Download OnePlusAce3V ColorOSPlus",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "downloads_signature",
            titleRes = R.string.ct_dl_signature_feature_title,
            summaryRes = R.string.ct_dl_signature_feature_summary,
            categoryRes = R.string.ct_dl_category,
            scopePackage = "com.oneplus.ace3v",
            scopeFallbackNameRes = R.string.ct_dl_name,
            route = Route.Downloads,
            keywords = listOf(
                "chu ky", "signature", "kiem tra apk", "verify apk",
                "package", "sha256", "sha-256", "cai dat an toan",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "inxlocker",
            titleRes = R.string.ct_inx_name,
            summaryRes = R.string.ct_inx_summary,
            categoryRes = R.string.ct_inx_category,
            scopePackage = "com.android.packageinstaller",
            scopeFallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
            keywords = listOf(
                "inxlocker", "inx locker", "trinh cai dat", "installer",
                "chuyen huong cai dat", "chan go ung dung", "uninstall",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "inxlocker_redirect_install",
            titleRes = R.string.ct_inx_master_title,
            summaryRes = R.string.ct_inx_master_summary,
            categoryRes = R.string.ct_inx_category,
            scopePackage = "com.android.packageinstaller",
            scopeFallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
            keywords = listOf(
                "chuyen huong cai dat", "bat chuyen huong", "cai apk",
                "install redirection", "redirect installer", "trinh cai dat da chon",
                "chosen installer", "inxlocker",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "inxlocker_block_uninstall",
            titleRes = R.string.ct_inx_uninstall_title,
            summaryRes = R.string.ct_inx_uninstall_summary,
            categoryRes = R.string.ct_inx_category,
            scopePackage = "com.android.packageinstaller",
            scopeFallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
            keywords = listOf(
                "chan go ung dung", "go cai dat", "xoa ung dung",
                "intercept uninstall", "redirect uninstall", "inxlocker",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "inxlocker_block_session",
            titleRes = R.string.ct_inx_session_title,
            summaryRes = R.string.ct_inx_session_summary,
            categoryRes = R.string.ct_inx_category,
            scopePackage = "com.android.packageinstaller",
            scopeFallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
            keywords = listOf(
                "chan xac nhan cai phien", "cai dat phien", "session install",
                "confirm install", "CONFIRM_INSTALL", "inxlocker",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = "inxlocker_force_component",
            titleRes = R.string.ct_inx_force_title,
            summaryRes = R.string.ct_inx_force_summary,
            categoryRes = R.string.ct_inx_category,
            scopePackage = "com.android.packageinstaller",
            scopeFallbackNameRes = R.string.ct_inx_name,
            route = Route.InxLocker,
            keywords = listOf(
                "ep goi thanh phan", "force component", "activity cai dat",
                "installer activity", "trinh cai dat da chon", "chosen installer",
                "inxlocker",
            ),
            alwaysVisible = true,
        ),
        FeatureItemSpec(
            id = PrefKeys.SYS_DISABLE_APP_START_CONFIRM,
            titleRes = R.string.ct_scope_sys_app_start_title,
            summaryRes = R.string.ct_scope_sys_app_start_summary,
            categoryRes = R.string.ct_scope_sys_category_launch,
            scopePackage = PrefKeys.SYSTEM_FRAMEWORK_PKG,
            scopeFallbackNameRes = R.string.ct_scope_sys_name,
            route = Route.SystemFrameworkSettings,
            keywords = listOf(
                "xac nhan mo ung dung", "app start confirm", "khoi dong ung dung",
                "launch confirmation", "system framework", "he thong android",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM,
            titleRes = R.string.ct_scope_sys_mini_program_title,
            summaryRes = R.string.ct_scope_sys_mini_program_summary,
            categoryRes = R.string.ct_scope_sys_category_launch,
            scopePackage = PrefKeys.SYSTEM_FRAMEWORK_PKG,
            scopeFallbackNameRes = R.string.ct_scope_sys_name,
            route = Route.SystemFrameworkSettings,
            keywords = listOf(
                "mini program", "chuong trinh nho", "xac nhan mo",
                "launch confirmation", "system framework", "he thong android",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS,
            titleRes = R.string.ct_scope_settings_show_system_title,
            summaryRes = R.string.ct_scope_settings_show_system_summary,
            categoryRes = R.string.ct_scope_settings_category_app_manager,
            scopePackage = PrefKeys.SETTINGS_PKG,
            scopeFallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
            keywords = listOf(
                "hien ung dung he thong", "show system apps", "quan ly ung dung",
                "app manager", "cai dat", "settings",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SETTINGS_SHOW_APP_SIZE,
            titleRes = R.string.ct_scope_settings_show_app_size_title,
            summaryRes = R.string.ct_scope_settings_show_app_size_summary,
            categoryRes = R.string.ct_scope_settings_category_app_manager,
            scopePackage = PrefKeys.SETTINGS_PKG,
            scopeFallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
            keywords = listOf(
                "dung luong ung dung", "app size", "kich thuoc ung dung",
                "quan ly ung dung", "app manager", "cai dat", "settings",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD,
            titleRes = R.string.ct_scope_settings_disable_no_pwd_title,
            summaryRes = R.string.ct_scope_settings_disable_no_pwd_summary,
            categoryRes = R.string.ct_scope_settings_category_app_details,
            scopePackage = PrefKeys.SETTINGS_PKG,
            scopeFallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
            keywords = listOf(
                "vo hieu hoa ung dung", "disable app", "khong mat khau",
                "without password", "chi tiet ung dung", "app details",
                "cai dat", "settings",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE,
            titleRes = R.string.ct_scope_settings_system_update_title,
            summaryRes = R.string.ct_scope_settings_system_update_summary,
            categoryRes = R.string.ct_scope_settings_category_system_update,
            scopePackage = PrefKeys.SETTINGS_PKG,
            scopeFallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
            keywords = listOf(
                "cap nhat he thong", "system update", "ota", "che do cap nhat",
                "cai dat", "settings",
            ),
        ),
        FeatureItemSpec(
            id = PrefKeys.SETTINGS_OTA_CARD_MODE,
            titleRes = R.string.ct_scope_settings_ota_card_title,
            summaryRes = R.string.ct_scope_settings_ota_card_summary,
            categoryRes = R.string.ct_scope_settings_category_about_device,
            scopePackage = PrefKeys.SETTINGS_PKG,
            scopeFallbackNameRes = R.string.ct_scope_settings_name,
            route = Route.SettingsScope,
            keywords = listOf(
                "the ota", "ota card", "cap nhat he thong", "system update",
                "gioi thieu thiet bi", "about device", "cai dat", "settings",
            ),
        ),
    )

    fun resolveAll(context: Context): List<ResolvedFeatureItem> {
        val scopeNameCache = mutableMapOf<String, String>()
        return features.map { spec ->
            val scopeName = if (spec.alwaysVisible) {
                context.getString(spec.scopeFallbackNameRes)
            } else {
                scopeNameCache.getOrPut(spec.scopePackage) {
                    ScopeRegistry.resolveLabel(
                        context,
                        spec.scopePackage,
                        spec.scopeFallbackNameRes,
                    )
                }
            }
            ResolvedFeatureItem(
                spec = spec,
                title = context.getString(spec.titleRes),
                summary = context.getString(spec.summaryRes).replace('\n', ' '),
                scopeName = scopeName,
                categoryName = context.getString(spec.categoryRes),
                keywords = spec.keywords.joinToString(" "),
            )
        }
    }

    fun filter(items: List<ResolvedFeatureItem>, query: String): List<ResolvedFeatureItem> {
        val tokens = normalizeForSearch(query)
            .split(' ')
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return items.filter { item ->
            val haystack = normalizeForSearch(
                listOf(
                    item.title,
                    item.summary,
                    item.categoryName,
                    item.scopeName,
                    item.keywords,
                    item.spec.id,
                    item.spec.scopePackage,
                    item.spec.route.name,
                ).joinToString(" "),
            )
            tokens.all { token -> token in haystack }
        }
    }

    private fun normalizeForSearch(value: String): String {
        val withoutD = value
            .replace('đ', 'd')
            .replace('Đ', 'D')
        val decomposed = Normalizer.normalize(withoutD, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }
}
