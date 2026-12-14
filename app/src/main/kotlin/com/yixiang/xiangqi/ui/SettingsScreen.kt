package com.yixiang.xiangqi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.data.ThemeMode
import com.yixiang.xiangqi.game.Levels
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(controller: AppController, onBack: () -> Unit) {
    val settings = controller.settings
    val scheme = MiuixTheme.colorScheme
    var levelDraft by remember { mutableFloatStateOf(settings.defaultLevel.toFloat().coerceIn(1f, 10f)) }

    Scaffold(
        containerColor = scheme.surface,
        topBar = {
            SmallTopAppBar(
                title = stringResource(R.string.settings),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = stringResource(R.string.back),
                            tint = scheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .scrollEndHaptic()
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 24.dp),
        ) {
            SmallTitle("外观")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                RadioButtonPreference(
                    title = "跟随系统",
                    summary = "与系统深浅色保持一致",
                    selected = settings.themeMode == ThemeMode.SYSTEM,
                    onClick = { controller.updateSettings(settings.copy(themeMode = ThemeMode.SYSTEM)) },
                )
                RadioButtonPreference(
                    title = "浅色",
                    summary = "始终使用浅色外观",
                    selected = settings.themeMode == ThemeMode.LIGHT,
                    onClick = { controller.updateSettings(settings.copy(themeMode = ThemeMode.LIGHT)) },
                )
                RadioButtonPreference(
                    title = "深色",
                    summary = "始终使用深色外观",
                    selected = settings.themeMode == ThemeMode.DARK,
                    onClick = { controller.updateSettings(settings.copy(themeMode = ThemeMode.DARK)) },
                )
            }

            SmallTitle("对弈")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                val spec = Levels.of(levelDraft.roundToInt().coerceIn(1, 10))
                SliderPreference(
                    value = levelDraft,
                    onValueChange = { levelDraft = it.coerceIn(1f, 10f) },
                    title = "默认难度",
                    summary = "第 ${spec.level} 级 · ${spec.name} — ${spec.tagline}",
                    valueText = "${spec.level}",
                    valueRange = 1f..10f,
                    steps = 8,
                    onValueChangeFinished = {
                        val level = levelDraft.roundToInt().coerceIn(1, 10)
                        levelDraft = level.toFloat()
                        controller.updateSettings(settings.copy(defaultLevel = level))
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = scheme.dividerLine,
                )
                RadioButtonPreference(
                    title = "执红先手",
                    summary = "你走第一步",
                    selected = settings.defaultPlayerSide == Side.RED,
                    onClick = { controller.updateSettings(settings.copy(defaultPlayerSide = Side.RED)) },
                )
                RadioButtonPreference(
                    title = "执黑后手",
                    summary = "机器人先走",
                    selected = settings.defaultPlayerSide == Side.BLACK,
                    onClick = { controller.updateSettings(settings.copy(defaultPlayerSide = Side.BLACK)) },
                )
            }

            SmallTitle("棋盘")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                SwitchPreference(
                    checked = settings.legalMoveMarkers,
                    onCheckedChange = { controller.updateSettings(settings.copy(legalMoveMarkers = it)) },
                    title = "显示可走着法",
                    summary = "选中棋子后标出能落子的位置",
                )
                SwitchPreference(
                    checked = settings.coordinates,
                    onCheckedChange = { controller.updateSettings(settings.copy(coordinates = it)) },
                    title = "棋盘坐标",
                    summary = "显示红黑双方的路数标记",
                )
                SwitchPreference(
                    checked = settings.animateBoard,
                    onCheckedChange = { controller.updateSettings(settings.copy(animateBoard = it)) },
                    title = "走子动画",
                    summary = "棋子移动与吃子淡出动画",
                )
                SwitchPreference(
                    checked = settings.showEval,
                    onCheckedChange = { controller.updateSettings(settings.copy(showEval = it)) },
                    title = "局面评估条",
                    summary = "对局中显示红黑形势判断",
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "默认难度与执子在下一次开始新对局时生效。关闭系统动画或“走子动画”后，棋盘会以瞬时落子代替动画。",
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
