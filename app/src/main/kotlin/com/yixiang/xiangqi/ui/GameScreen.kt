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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.core.GameResult
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.core.Termination
import com.yixiang.xiangqi.engine.EngineStatus
import com.yixiang.xiangqi.game.GameController
import com.yixiang.xiangqi.game.Hint
import com.yixiang.xiangqi.game.Levels
import com.yixiang.xiangqi.ui.components.AnnotationLine
import com.yixiang.xiangqi.ui.components.BoardAnimation
import com.yixiang.xiangqi.ui.components.BoardView
import com.yixiang.xiangqi.ui.components.EvalBar
import com.yixiang.xiangqi.ui.components.PulseDot
import com.yixiang.xiangqi.ui.theme.SidePalette
import com.yixiang.xiangqi.ui.theme.YixiangKai
import com.yixiang.xiangqi.ui.theme.sidePalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Help
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun GameScreen(
    controller: AppController,
    onBack: () -> Unit,
    onOpenReview: () -> Unit,
) {
    val gc = controller.game
    val settings = controller.settings
    val revision = gc.revision
    val scheme = MiuixTheme.colorScheme
    val dark = com.yixiang.xiangqi.ui.theme.LocalYixiangDark.current
    val sides = remember(dark) { sidePalette(dark) }
    val engineStatus by controller.engine.status.collectAsState()

    var showSheet by remember { mutableStateOf(false) }
    var showResignDialog by remember { mutableStateOf(false) }
    var resultDialogDismissed by remember { mutableStateOf(false) }
    var animation by remember { mutableStateOf<BoardAnimation?>(null) }
    var nextAnimationId by remember { mutableLongStateOf(0L) }
    var seenPly by remember { mutableIntStateOf(gc.game.records.size) }

    val recordsSize = gc.game.records.size
    val lastUci = gc.game.lastRecord()?.uci
    LaunchedEffect(recordsSize, lastUci) {
        val record = gc.game.lastRecord()
        if (record != null && recordsSize == seenPly + 1 && settings.animateBoard) {
            nextAnimationId += 1
            animation = BoardAnimation(nextAnimationId, record.move, record.piece, record.captured)
        } else {
            animation = null
        }
        seenPly = recordsSize
    }
    LaunchedEffect(gc.game.isOver) {
        if (!gc.game.isOver) resultDialogDismissed = false
    }

    val position = gc.game.position
    val checkSide = if (gc.game.isOver) {
        null
    } else {
        val stm = gc.game.sideToMove
        if (gc.game.position.inCheck(stm)) stm else null
    }
    val playerSide = gc.playerSide
    val robotSpec = Levels.of(gc.level)

    Scaffold(
        containerColor = scheme.surface,
        topBar = {
            SmallTopAppBar(
                title = "对弈",
                subtitle = "第 ${gc.level} 级 · ${robotSpec.name}",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = stringResource(R.string.back),
                            tint = scheme.onSurface,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSheet = true }) {
                        Icon(
                            imageVector = MiuixIcons.Notes,
                            contentDescription = "着法评注",
                            tint = scheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .scrollEndHaptic()
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlayerBar(
                side = playerSide.other(),
                name = "机器人 · ${robotSpec.name}",
                subtitle = "Pikafish · NNUE 评估",
                isTurn = gc.game.sideToMove == playerSide.other() && !gc.game.isOver,
                thinking = gc.thinking,
                sides = sides,
                scheme = scheme,
            )
            Spacer(Modifier.height(8.dp))
            BoardView(
                position = position,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .shadow(18.dp, RoundedCornerShape(26.dp), clip = false),
                selectedSquare = gc.selectedSquare,
                legalTargets = gc.legalTargets,
                lastMove = gc.lastMove,
                hint = gc.hint?.move,
                checkSide = checkSide,
                interactive = gc.isPlayerTurn,
                showMarkers = settings.legalMoveMarkers,
                showCoordinates = settings.coordinates,
                animation = animation,
                onAnimationEnd = { id -> if (animation?.id == id) animation = null },
                onSquareTap = { sq -> gc.onSquareTap(sq) },
            )
            Spacer(Modifier.height(8.dp))
            PlayerBar(
                side = playerSide,
                name = "你",
                subtitle = "执${if (playerSide == Side.RED) "红" else "黑"} · 第 ${gc.level} 级对手",
                isTurn = gc.isPlayerTurn,
                thinking = false,
                sides = sides,
                scheme = scheme,
            )
            Spacer(Modifier.height(10.dp))
            StatusSection(gc, engineStatus, scheme)
            if (settings.showEval && gc.evalRed != null) {
                Spacer(Modifier.height(8.dp))
                EvalBar(
                    evalRed = gc.evalRed ?: 0,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).padding(horizontal = 6.dp),
                )
            }
            gc.hint?.let { hint ->
                Spacer(Modifier.height(10.dp))
                HintCard(hint, scheme)
            }
            Spacer(Modifier.height(12.dp))
            ActionBar(
                gc = gc,
                scheme = scheme,
                onShowNotes = { showSheet = true },
                onResign = { showResignDialog = true },
            )
        }

    OverlayBottomSheet(
        show = showSheet,
        title = "着法评注",
        onDismissRequest = { showSheet = false },
    ) {
        AnnotationsSheetContent(controller, revision, onOpenReview = {
            showSheet = false
            onOpenReview()
        })
    }

    OverlayDialog(
        show = showResignDialog,
        title = "认输",
        summary = "确定要认输吗？本局将记为败局。",
        onDismissRequest = { showResignDialog = false },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = { showResignDialog = false },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "认输",
                onClick = {
                    showResignDialog = false
                    gc.resign()
                },
                colors = ButtonDefaults.textButtonColors(color = scheme.error),
                modifier = Modifier.weight(1f),
            )
        }
    }

    val result = gc.game.result
    OverlayDialog(
        show = gc.started && result.isOver && !resultDialogDismissed,
        title = resultTitle(result, playerSide),
        summary = resultSummary(result, playerSide),
        onDismissRequest = { resultDialogDismissed = true },
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(
                    text = "返回",
                    onClick = {
                        resultDialogDismissed = true
                        onBack()
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "再来一局",
                    onClick = {
                        resultDialogDismissed = true
                        gc.newGame(gc.level, gc.playerSide)
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(
                text = "查看复盘评注",
                onClick = {
                    resultDialogDismissed = true
                    onOpenReview()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
        }
    }
}

@Composable
private fun PlayerBar(
    side: Side,
    name: String,
    subtitle: String,
    isTurn: Boolean,
    thinking: Boolean,
    sides: SidePalette,
    scheme: Colors,
) {
    val ink = if (side == Side.RED) sides.red else sides.black
    Card(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (side == Side.RED) "帅" else "将",
                    style = TextStyle(fontFamily = YixiangKai, fontSize = 20.sp),
                    color = ink,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MiuixTheme.textStyles.headline2,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (side == Side.RED) "红方" else "黑方",
                        style = MiuixTheme.textStyles.footnote2,
                        color = ink,
                    )
                }
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            if (thinking) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(color = scheme.primary, pulsing = true)
                    Spacer(Modifier.width(6.dp))
                    Text("思考中", style = MiuixTheme.textStyles.footnote1, color = scheme.primary)
                }
            } else if (isTurn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(color = scheme.primary, pulsing = true)
                    Spacer(Modifier.width(6.dp))
                    Text("行棋", style = MiuixTheme.textStyles.footnote1, color = scheme.primary)
                }
            }
        }
    }
}

@Composable
private fun StatusSection(gc: GameController, engineStatus: EngineStatus, scheme: Colors) {
    val error = gc.engineError
    if (error != null) {
        Card(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            cornerRadius = 18.dp,
            insideMargin = PaddingValues(14.dp),
        ) {
            Column {
                Text("引擎提示", style = MiuixTheme.textStyles.headline2, color = scheme.error)
                Text(
                    text = error,
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(text = "忽略", onClick = { gc.clearEngineError() })
                    TextButton(
                        text = "重试",
                        onClick = { gc.retryAfterEngineError() },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        }
        return
    }
    val text = when {
        !gc.started -> "尚未开局"
        gc.game.isOver -> "对局结束"
        gc.thinking -> "机器人思考中…"
        gc.hintLoading -> "正在分析推荐着法…"
        gc.game.sideToMove == gc.playerSide -> {
            if (gc.game.position.inCheck(gc.game.sideToMove)) "轮到你走 · 被将军，请应将！" else "轮到你走"
        }
        else -> "等待机器人落子"
    }
    val busy = gc.thinking || gc.hintLoading || gc.analyzingPly != null
    Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = if (gc.thinking || gc.hintLoading) scheme.primary else scheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                progress = null,
                height = 3.dp,
            )
        } else if (engineStatus is EngineStatus.Failed) {
            Text(
                text = "引擎状态异常，可点击“重试”或重新进入对局",
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun HintCard(hint: Hint, scheme: Colors) {
    Card(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = MiuixIcons.Help,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("指导建议", style = MiuixTheme.textStyles.headline2, color = scheme.onSurface)
                Text(
                    text = hint.text,
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionBar(
    gc: GameController,
    scheme: Colors,
    onShowNotes: () -> Unit,
    onResign: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ActionItem(
                icon = MiuixIcons.Undo,
                label = "悔棋",
                enabled = gc.canUndo,
                scheme = scheme,
                onClick = { gc.undo() },
            )
            ActionItem(
                icon = MiuixIcons.Help,
                label = "提示",
                enabled = gc.isPlayerTurn && !gc.hintLoading,
                scheme = scheme,
                onClick = { gc.requestHint() },
            )
            ActionItem(
                icon = MiuixIcons.Notes,
                label = "评注",
                enabled = gc.started,
                scheme = scheme,
                onClick = onShowNotes,
            )
            ActionItem(
                icon = MiuixIcons.Blocklist,
                label = "认输",
                enabled = gc.started && !gc.game.isOver,
                scheme = scheme,
                onClick = onResign,
            )
        }
    }
}

@Composable
private fun ActionItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    scheme: Colors,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) scheme.onSurface else scheme.disabledOnSurface,
            )
        }
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = if (enabled) scheme.onSurface else scheme.disabledOnSurface,
        )
    }
}

@Composable
private fun AnnotationsSheetContent(
    controller: AppController,
    revision: Int,
    onOpenReview: () -> Unit,
) {
    val gc = controller.game
    val scheme = MiuixTheme.colorScheme
    val records = gc.game.records
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        if (records.isEmpty()) {
            Text(
                text = "还没有着法。走一步棋后，引擎会在这里给出评级与讲解。",
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurfaceVariantSummary,
            )
        } else {
            if (gc.thinking || gc.hintLoading || gc.analyzingPly != null) {
                Text(
                    text = when {
                        gc.thinking -> "机器人思考中，评注稍后更新…"
                        gc.hintLoading -> "正在计算推荐着法…"
                        else -> "引擎正在评注…"
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.primary,
                )
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    progress = null,
                    height = 3.dp,
                )
            }
            for (i in records.indices.reversed()) {
                val ply = i + 1
                AnnotationLine(
                    ply = ply,
                    record = records[i],
                    annotation = gc.annotations[ply],
                    analyzing = gc.analyzingPly == ply,
                )
                if (i > 0) {
                    HorizontalDivider(color = scheme.dividerLine)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            text = "打开复盘评注",
            onClick = onOpenReview,
            colors = ButtonDefaults.textButtonColorsPrimary(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun resultTitle(result: GameResult, playerSide: Side): String = when {
    result.winner == null -> "和棋"
    result.winner == playerSide -> "胜利"
    else -> "惜败"
}

private fun resultSummary(result: GameResult, playerSide: Side): String {
    val winner = result.winner
    val winnerName = if (winner == Side.RED) "红方" else "黑方"
    val loserName = if (winner == Side.RED) "黑方" else "红方"
    val won = winner == playerSide
    return when (result.termination) {
        Termination.CHECKMATE -> "${winnerName}将死${loserName}，${if (won) "恭喜获胜！" else "再接再厉。"}"
        Termination.STALEMATE -> "${loserName}无子可动（困毙），${winnerName}获胜。"
        Termination.RESIGN -> "你选择了认输，${winnerName}获胜。"
        Termination.REPETITION -> "三次重复局面，按和棋处理。"
        Termination.MOVE_LIMIT -> "六十回合无吃子，按自然限招判和。"
        Termination.LONG_CHECK -> "${if (winner == Side.RED) "黑方" else "红方"}长将判负，${winnerName}获胜。"
        Termination.NONE -> ""
    }
}
