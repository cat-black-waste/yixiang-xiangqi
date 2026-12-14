package com.yixiang.xiangqi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.core.Position
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.engine.EngineStatus
import com.yixiang.xiangqi.game.Levels
import com.yixiang.xiangqi.ui.components.BoardView
import com.yixiang.xiangqi.ui.components.PulseDot
import com.yixiang.xiangqi.ui.components.Reveal
import com.yixiang.xiangqi.ui.theme.YixiangKai
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun HomeScreen(
    controller: AppController,
    onOpenGame: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val gc = controller.game
    val revision = gc.revision
    var pickLevel by rememberSaveable { mutableIntStateOf(controller.settings.defaultLevel) }
    var pickSide by rememberSaveable { mutableStateOf(controller.settings.defaultPlayerSide) }
    val scrollBehavior = MiuixScrollBehavior()
    val scheme = MiuixTheme.colorScheme
    val engineStatus by controller.engine.status.collectAsState()

    Scaffold(
        containerColor = scheme.surface,
        topBar = {
            TopAppBar(
                title = stringResource(R.string.app_name),
                largeTitle = stringResource(R.string.app_name),
                subtitle = stringResource(R.string.app_subtitle),
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = MiuixIcons.Settings,
                            contentDescription = stringResource(R.string.settings),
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
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 28.dp),
        ) {
            Reveal(0) {
                HeroCard(gc, revision, engineStatus)
            }

            if (gc.started) {
                Reveal(1) {
                    Spacer(Modifier.height(12.dp))
                    ActiveGameCard(controller, revision, onOpenGame)
                }
            }

            Reveal(2) {
                NewGameSection(controller, pickLevel, pickSide, onLevelChange = { pickLevel = it }, onSideChange = { pickSide = it }, onStart = onOpenGame)
            }

            if (gc.started && gc.game.records.isNotEmpty()) {
                Reveal(3) {
                    Spacer(Modifier.height(12.dp))
                    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, insideMargin = PaddingValues(0.dp)) {
                        ArrowPreference(
                            title = "复盘评注",
                            summary = "逐着评级与讲解，看看哪里走得好、哪里丢了分",
                            onClick = onOpenReview,
                        )
                    }
                }
            }

            Reveal(4) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(vertical = 4.dp),
                ) {
                    ArrowPreference(
                        title = stringResource(R.string.settings),
                        summary = "主题、默认难度、棋盘显示",
                        onClick = onOpenSettings,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = scheme.dividerLine,
                    )
                    ArrowPreference(
                        title = stringResource(R.string.about),
                        summary = "引擎、开源许可与版本",
                        onClick = onOpenAbout,
                    )
                }
            }

            Reveal(5) {
                Text(
                    text = "引擎 Pikafish 2026-09-06（GPL-3.0） · 界面 Miuix",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    gc: com.yixiang.xiangqi.game.GameController,
    revision: Int,
    engineStatus: EngineStatus,
) {
    val scheme = MiuixTheme.colorScheme
    val startPosition = remember { Position.start() }
    val position = if (gc.started) gc.game.position else startPosition
    val boardModifier = Modifier
        .width(138.dp)
        .shadow(10.dp, RoundedCornerShape(18.dp), clip = false)
    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 28.dp, insideMargin = PaddingValues(0.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(scheme.primary.copy(alpha = 0.18f), scheme.surfaceContainer),
                    ),
                )
                .padding(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(end = 152.dp)) {
                Text(
                    text = "楚河汉界",
                    style = TextStyle(fontFamily = YixiangKai, fontSize = 30.sp, color = scheme.onSurface),
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "与引擎对弈，从初识到宗师。",
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(14.dp))
                EngineChip(engineStatus)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "NNUE 神经网络评估\n多线程深度搜索",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            BoardView(
                position = position,
                modifier = boardModifier.align(Alignment.CenterEnd),
                lastMove = if (gc.started) gc.lastMove else null,
                interactive = false,
                showMarkers = false,
                showCoordinates = false,
                onSquareTap = {},
            )
        }
    }
}

@Composable
private fun EngineChip(status: EngineStatus) {
    val scheme = MiuixTheme.colorScheme
    val (text, color) = when (status) {
        is EngineStatus.Ready -> "引擎就绪 · ${status.name}" to scheme.primary
        is EngineStatus.Starting -> "引擎加载中…" to scheme.onSurfaceVariantSummary
        is EngineStatus.Failed -> "引擎启动失败" to scheme.error
        EngineStatus.Idle -> "引擎待启动" to scheme.onSurfaceVariantSummary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        PulseDot(color = color, pulsing = status is EngineStatus.Starting)
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActiveGameCard(
    controller: AppController,
    revision: Int,
    onOpenGame: () -> Unit,
) {
    val gc = controller.game
    val scheme = MiuixTheme.colorScheme
    val spec = Levels.of(gc.level)
    val over = gc.game.isOver
    val status = when {
        over -> "对局已结束，点击查看结果与复盘"
        gc.thinking -> "机器人思考中…"
        gc.game.sideToMove == gc.playerSide -> "轮到你走"
        else -> "等待机器人"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenGame,
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (over) "上局已结束" else "继续对局",
                    style = MiuixTheme.textStyles.headline2,
                    color = scheme.onSurface,
                )
                Text(
                    text = "第 ${gc.level} 级 · ${spec.name} · ${if (gc.playerSide == Side.RED) "执红" else "执黑"} · 已走 ${gc.game.records.size} 步",
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = status,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (gc.thinking) scheme.primary else scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(
                imageVector = MiuixIcons.ChevronForward,
                contentDescription = null,
                tint = scheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun NewGameSection(
    controller: AppController,
    pickLevel: Int,
    pickSide: Side,
    onLevelChange: (Int) -> Unit,
    onSideChange: (Side) -> Unit,
    onStart: () -> Unit,
) {
    val gc = controller.game
    val scheme = MiuixTheme.colorScheme
    val spec = remember(pickLevel) { Levels.of(pickLevel) }
    SmallTitle("开始对弈")
    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, insideMargin = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "难度",
                        style = MiuixTheme.textStyles.subtitle,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "第 $pickLevel 级",
                        style = MiuixTheme.textStyles.title2,
                        color = scheme.onSurface,
                    )
                }
                Text(
                    text = spec.name,
                    style = MiuixTheme.textStyles.title3,
                    color = scheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = "${spec.tagline} · ${spec.description}",
                style = MiuixTheme.textStyles.body2,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 4.dp),
            )
            Slider(
                value = pickLevel.toFloat(),
                onValueChange = { onLevelChange(it.roundToInt().coerceIn(1, 10)) },
                valueRange = 1f..10f,
                steps = 8,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1 初识", style = MiuixTheme.textStyles.footnote2, color = scheme.onSurfaceVariantSummary)
                Text("10 宗师", style = MiuixTheme.textStyles.footnote2, color = scheme.onSurfaceVariantSummary)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "执子",
                style = MiuixTheme.textStyles.subtitle,
                color = scheme.onSurfaceVariantSummary,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SideChoiceButton(
                    text = "执红先手",
                    selected = pickSide == Side.RED,
                    modifier = Modifier.weight(1f),
                    onClick = { onSideChange(Side.RED) },
                )
                SideChoiceButton(
                    text = "执黑后手",
                    selected = pickSide == Side.BLACK,
                    modifier = Modifier.weight(1f),
                    onClick = { onSideChange(Side.BLACK) },
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    controller.updateSettings(
                        controller.settings.copy(defaultLevel = pickLevel, defaultPlayerSide = pickSide),
                    )
                    gc.newGame(pickLevel, pickSide)
                    onStart()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Icon(
                    imageVector = MiuixIcons.Play,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "开始对弈",
                    color = scheme.onPrimary,
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }
}

@Composable
private fun SideChoiceButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = if (selected) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body1,
            color = if (selected) scheme.onPrimary else scheme.onSecondaryVariant,
        )
    }
}
