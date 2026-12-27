package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.FloatingAccessoryNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingAccessoryNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarAccessory
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.SegmentButton
import io.github.suqi8.coui.kmp.basic.SegmentButtonDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Home
import io.github.suqi8.coui.kmp.icon.extended.Search

/** Một mục trên thanh tab COUI dùng chung toàn app. */
data class CouiTabItem(val label: String, val icon: ImageVector)

/**
 * Thanh tab COUI chuẩn Coogle (FloatingNavigationBar gốc của thư viện COUI):
 * viên nổi bo tròn, icon + nhãn, trạng thái chọn như module Coogle.
 * Mọi thanh tab trong app (app chính, Guard, FCMfix, Fluid, Tải xuống) dùng
 * chung component này khi kiểu giao diện là COUI; Coogle giữ nguyên làm chuẩn.
 * Cần COUITheme bao ngoài (OneplusGuardTheme đã bọc khi chọn COUI).
 *
 * v1.1.8 — tham số `backdrop`: khi màn chính truyền backdrop ghi nội dung
 * trang vào, thanh tab gắn blur TRỰC TIẾP qua `backgroundModifier` của
 * FloatingNavigationBar (đường blur mà thư viện dành sẵn cho chính component
 * này: vẽ trên fill, dưới các mục) với đúng spec backdrop của thư viện, và
 * ép fill trong suốt. Cách này không phụ thuộc vào việc thư viện có đọc
 * được LocalMaterialBackdrop hay không — cách cấp qua provider ở v1.1.7 đã
 * chứng minh trên máy thật là không có tác dụng (thanh tab vẫn đen đặc).
 * Không truyền backdrop (máy cũ không có RuntimeShader, hoặc các màn khác
 * chưa dùng blur) thì giữ nguyên nền đặc như v1.1.5, không crash; nếu
 * shell đã cấp LocalMaterialBackdrop (đúng scaffold Skill) thì thanh tab
 * lấy kính qua provider đó. Có backdrop trực tiếp thì tắt provider bên
 * trong để không blur hai lớp.
 *
 * [defaultWindowInsetsPadding]: thanh tab đáy thật giữ true (capsule cách
 * thanh điều hướng hệ thống 8dp qua bottomInsets của thư viện, shell
 * không cộng navigationBarsPadding nữa tránh đội khoảng đáy hai lần);
 * thanh tab con nằm trong trang truyền false.
 *
 * [onSearchClick] khác null thì dùng FloatingAccessoryNavigationBar gốc
 * COUI 2.3.0: viên tab + nút tròn tìm kiếm (FloatingNavigationBarAccessory)
 * bên cạnh, đúng kiểu accessory của ColorOS 17. Nhánh này lấy kính mờ qua
 * LocalMaterialBackdrop của shell cho cả viên tab lẫn nút tìm kiếm (không
 * gắn backgroundModifier trực tiếp nữa, tránh blur hai lớp trên viên tab);
 * shell chưa cấp provider thì cả hai giữ nền đặc gốc của thư viện.
 */
@Composable
fun CouiFloatingTabBar(
    items: List<CouiTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    defaultWindowInsetsPadding: Boolean = true,
    onSearchClick: (() -> Unit)? = null
) {
    val materialProvider = LocalMaterialBackdrop.current
    // Blur trực tiếp trên thanh tab, đúng spec backdrop của thư viện
    // (FloatingNavigationBarDefaults.backdropSpec, 25px + 2 lớp pha màu);
    // shape là bo góc đầy của thanh tab (72dp, kẹp thành viên nang).
    val backgroundModifier = if (backdrop != null) {
        Modifier.couiViewBlur(
            backdrop = backdrop,
            style = FloatingNavigationBarDefaults.backdropSpec(COUITheme.colorScheme.isDark).toViewBlurStyle(),
            shape = RoundedCornerShape(FloatingNavigationBarDefaults.CornerRadius)
        )
    } else {
        Modifier
    }
    // Nội dung viên tab dùng chung cho cả hai biến thể thanh tab.
    val tabItems: @Composable () -> Unit = {
        items.forEachIndexed { index, item ->
            FloatingNavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                icon = item.icon,
                label = item.label,
                // Chỉ tab đang mở sáng màu accent (Nguyễn chốt
                // 2026-12-20): token primary của COUITheme (accent/
                // màu động đang áp), mục còn lại giữ màu gốc.
                colors = FloatingNavigationBarDefaults.itemColors(
                    selectedColor = COUITheme.colorScheme.primary
                )
            )
        }
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (onSearchClick != null) {
            // Accessory: kính qua LocalMaterialBackdrop của shell cho cả
            // viên tab và nút tìm kiếm; không gắn backgroundModifier trực
            // tiếp lên viên tab nữa để không blur hai lớp.
            // Trên màn hẹp (<600dp) thư viện ghim nút accessory sát mép
            // phải (lề 16dp) và căn viên tab giữa phần còn lại: với 3 tab
            // viên chỉ rộng 250dp nên khe tới nút tìm kiếm phình to và cả
            // cụm lệch trái (Nguyễn báo v1.5.8). Thu khung chứa về đúng bề
            // rộng cụm viên tab + khe ExpansionSpacing (12dp) + nút
            // accessory + lề hai bên của thư viện, rồi căn giữa khung:
            // khe giữ đúng 12dp gốc COUI và cụm cân giữa màn hình. Màn
            // hẹp hơn bề rộng cụm thì khung co theo màn, mục tab tự hẹp
            // lại như cũ.
            val capsuleWidth = FloatingNavigationBarDefaults.HorizontalPadding * 2 +
                FloatingNavigationBarDefaults.ItemMaxWidth * items.size +
                FloatingNavigationBarDefaults.ItemSpacing * (items.size - 1).coerceAtLeast(0)
            val clusterWidth = capsuleWidth +
                FloatingNavigationBarDefaults.ExpansionSpacing +
                FloatingAccessoryNavigationBarDefaults.AccessorySize +
                FloatingNavigationBarDefaults.HorizontalOutSidePadding * 2
            FloatingAccessoryNavigationBar(
                modifier = Modifier.widthIn(max = clusterWidth).fillMaxWidth(),
                color = if (materialProvider != null) {
                    Color.Transparent
                } else {
                    FloatingNavigationBarDefaults.color()
                },
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                endAccessory = {
                    FloatingNavigationBarAccessory(
                        onClick = onSearchClick,
                        icon = COUIIcons.Search,
                        contentDescription = "Tìm kiếm tính năng",
                        color = if (materialProvider != null) {
                            Color.Transparent
                        } else {
                            FloatingNavigationBarDefaults.color()
                        }
                    )
                },
                content = tabItems
            )
        } else {
            CompositionLocalProvider(
                LocalMaterialBackdrop provides if (backdrop != null) null else materialProvider
            ) {
                FloatingNavigationBar(
                    backgroundModifier = backgroundModifier,
                    // Có blur (trực tiếp hoặc qua provider) thì fill trong suốt
                    // để kính lộ ra; không blur thì giữ fill đặc gốc (fallback
                    // đục khi máy không hỗ trợ runtime shader).
                    color = if (backdrop != null || materialProvider != null) {
                        Color.Transparent
                    } else {
                        FloatingNavigationBarDefaults.color()
                    },
                    defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                    content = tabItems
                )
            }
        }
    }
}

/** Đổi spec backdrop của thư viện sang style blur của coui-blur 2.0.0 (chép đúng từ Coogle CouiBlur.kt). */
private fun MaterialBackdropSpec.toViewBlurStyle(): ViewBlurStyle = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)

/**
 * Switch dùng chung toàn app: kiểu COUI dùng đúng Switch gốc COUI như Coogle,
 * kiểu M3 dùng Switch Material 3. Không tự vẽ lại.
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
    danger: Boolean = false
) {
    val colors = com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme.colors
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange ?: {},
            enabled = enabled
        )
    } else {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = if (danger) androidx.compose.ui.graphics.Color.White else colors.onPrimary,
                checkedTrackColor = if (danger) colors.danger else colors.primary
            )
        )
    }
}

/**
 * Thanh chọn phân đoạn dùng chung app chính (Sao lưu/Khôi phục, Data/APK/Quyền,
 * chủ đề, kiểu giao diện...). Kiểu COUI + chọn một mục dùng đúng SegmentButton
 * gốc COUI như Coogle; chọn nhiều mục (Data/APK/Quyền) thư viện không có nên
 * giữ hàng viên nhưng lấy đúng bảng màu SegmentButtonDefaults của COUI: nền
 * viên, mục đang chọn nổi rõ, không viền dày, không nền đen xì khó phân biệt.
 * v1.1.9: nhánh chọn nhiều mục (phạm vi sao lưu) tách các mục 8dp, mục đang
 * chọn nền primary (accent xanh lá) chữ onPrimary nổi rõ.
 * Kiểu M3: viên primaryContainer, mục chọn nổi rõ, bỏ vạch ngăn dày.
 */
@Composable
fun AppSegmentedRow(
    options: List<Pair<String, String>>,
    selected: Set<String>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    val colors = com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme.colors
    if (colors.isCoui && selected.size <= 1) {
        val index = options.indexOfFirst { it.first in selected }.coerceAtLeast(0)
        SegmentButton(
            items = options.map { it.second },
            selectedIndex = index,
            onSelectedIndexChange = { onSelect(options[it].first) },
            modifier = modifier
        )
        return
    }
    val segColors = if (colors.isCoui) SegmentButtonDefaults.segmentButtonColors() else null
    Row(
        modifier.clip(RoundedCornerShape(99.dp))
            .background(segColors?.backgroundColor ?: colors.secondarySurface)
            .padding(4.dp),
        // v1.1.9: tách các mục 8dp — trước đây dính liền nhau thành một dải.
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            val on = key in selected
            Box(
                Modifier.weight(1f).height(34.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        when {
                            // v1.1.9: mục đang chọn nền accent xanh lá (primary)
                            // như nút "Áp dụng"/"Chọn tất cả", nhìn là thấy ngay.
                            on -> colors.primary
                            else -> Color.Transparent
                        }
                    )
                    .clickable { onSelect(key) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    // Nhánh COUI: chữ theo textStyles + fontFamily hệ thống;
                    // nhánh M3 giữ cỡ/đậm cũ.
                    style = if (colors.isCoui) {
                        COUITheme.textStyles.bodyS.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        androidx.compose.ui.text.TextStyle(
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    },
                    color = when {
                        on -> colors.onPrimary
                        segColors != null -> COUITheme.colorScheme.labelSecondary
                        else -> colors.textSecondary
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Chip chọn dùng chung (lọc nhật ký, DNS...): mục đang chọn nền accent chữ
 * onPrimary nổi rõ, mục chưa chọn nền phụ chữ phụ, không viền.
 */
@Composable
fun AppChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme.colors
    // Nhánh COUI lấy token thư viện (primary/container8/labelSecondary +
    // textStyles); nhánh M3 giữ bảng màu cũ.
    val chipBackground = when {
        selected -> if (colors.isCoui) COUITheme.colorScheme.primary else colors.primary
        colors.isCoui -> COUITheme.colorScheme.container8
        else -> colors.secondarySurface
    }
    val chipText = when {
        selected -> if (colors.isCoui) COUITheme.colorScheme.onPrimary else colors.onPrimary
        colors.isCoui -> COUITheme.colorScheme.labelSecondary
        else -> colors.textSecondary
    }
    Box(
        modifier.clip(RoundedCornerShape(99.dp))
            .background(chipBackground)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = if (colors.isCoui) {
                COUITheme.textStyles.buttonS.copy(fontWeight = FontWeight.SemiBold)
            } else {
                androidx.compose.ui.text.TextStyle(
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
            },
            color = chipText,
            maxLines = 1
        )
    }
}

/**
 * Nút về màn hình app chính ở thanh trên mỗi module riêng (ColorTweaks,
 * Fluid Cloud, Guard, FCMfix, Coogle). Bấm là mở app chính (CLEAR_TOP để
 * quay lại đúng màn Tổng quan đang có) rồi đóng module; nút Back hệ thống
 * giữ nguyên hành vi cũ.
 */
@Composable
fun HomeToMainButton(tint: Color = Color.Unspecified) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Mặc định theo token chữ chính của theme đang áp (MaterialTheme
    // onSurface, nhánh COUI được suy từ labelPrimary): để Unspecified thì
    // icon COUI trên thanh trên FCMfix/Coogle M3 ra gần đen trên nền đen,
    // khó nhìn (Nguyễn báo v1.3.9). Nơi gọi truyền tint riêng giữ nguyên.
    val iconTint = if (tint == Color.Unspecified) {
        androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    } else {
        tint
    }
    androidx.compose.material3.IconButton(onClick = {
        val intent = android.content.Intent(
            context, com.quicktoolbox.kt.ComposeMainActivity::class.java
        ).addFlags(
            android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        context.startActivity(intent)
        (context as? android.app.Activity)?.finish()
    }) {
        androidx.compose.material3.Icon(
            imageVector = COUIIcons.Home,
            contentDescription = "Về app chính",
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
    }
}
