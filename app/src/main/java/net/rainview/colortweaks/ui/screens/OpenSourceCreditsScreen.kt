package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.ui.CouiPage

private data class OpenSourceCredit(
    val name: String,
    val authorAndLicense: String,
    val descriptionRes: Int,
    val url: String,
)

private val openSourceCredits = listOf(
    OpenSourceCredit(
        name = "libxposed API",
        authorAndLicense = "libxposed · Apache-2.0",
        descriptionRes = R.string.ct_credits_libxposed_api_desc,
        url = "https://github.com/libxposed/api",
    ),
    OpenSourceCredit(
        name = "libxposed Service",
        authorAndLicense = "libxposed · Apache-2.0",
        descriptionRes = R.string.ct_credits_libxposed_service_desc,
        url = "https://github.com/libxposed/service",
    ),
    OpenSourceCredit(
        name = "DexKit",
        authorAndLicense = "LuckyPray · LGPL-3.0 / Apache-2.0",
        descriptionRes = R.string.ct_credits_dexkit_desc,
        url = "https://github.com/LuckyPray/DexKit",
    ),
    OpenSourceCredit(
        name = "COUI KMP",
        authorAndLicense = "suqi8 · Apache-2.0",
        descriptionRes = R.string.ct_credits_coui_desc,
        url = "https://github.com/suqi8/coui",
    ),
    OpenSourceCredit(
        name = "Color lyric",
        authorAndLicense = "Luckyumimi · Apache-2.0",
        descriptionRes = R.string.ct_credits_colorlyric_desc,
        url = "https://github.com/Luckyumimi/Color-lyric",
    ),
    OpenSourceCredit(
        name = "LuckyTool-Reborn",
        authorAndLicense = "Zechariah0825 · GPL-3.0",
        descriptionRes = R.string.ct_credits_luckytool_desc,
        url = "https://github.com/Zechariah0825/LuckyTool-Reborn",
    ),
)

@Composable
fun OpenSourceCreditsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val openFailedMsg = stringResource(R.string.ct_credits_open_url_failed)

    CouiPage(
        title = stringResource(R.string.ct_settings_about_credits_title),
        modifier = modifier,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) {
        item(key = "credits_header") {
            SmallTitle(text = stringResource(R.string.ct_credits_category_libraries))
        }
        openSourceCredits.forEach { credit ->
            item(key = credit.url) {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                ) {
                    val desc = stringResource(credit.descriptionRes)
                    ArrowPreference(
                        title = credit.name,
                        summary = "${credit.authorAndLicense}\n$desc\n${credit.url}",
                        onClick = {
                            runCatching {
                                uriHandler.openUri(credit.url)
                            }.onFailure {
                                scope.launch { snackbarHostState.showSnackbar(openFailedMsg) }
                            }
                        },
                    )
                }
            }
        }
    }
}
