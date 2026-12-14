package com.yixiang.xiangqi.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.game.MoveQuality
import com.yixiang.xiangqi.ui.components.AnnotationLine
import com.yixiang.xiangqi.ui.components.BoardView
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ReviewScreen(controller: AppController, onBack: () -> Unit) {
    val gc = controller.game
    val revision = gc.revision
    val scheme = MiuixTheme.colorScheme
    val game = gc.game
    val records = game.records
    val playerSide = gc.playerSide

    var selectedPly by remember { mutableIntStateOf(records.size) }
    LaunchedEffect(Unit) { gc.ensureAnnotations() }

    val ply = selectedPly.coerceIn(0, records.size)
    val position = remember(ply, revision, records.size) { game.positionAt(ply) }
    val lastMove = if (ply > 0) records[ply - 1].move else null
    val checkSide = run {
        val stm = position.sideToMove
        if (position.inCheck(stm)) stm else null
    }

    Scaffold(
        containerColor = scheme.surface,
        topBar = {
            SmallTopAppBar(
                title = "复盘评注",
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
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (records.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "还没有可以复盘的着法。先开始一局对弈，走几步后再回来查看评注。",
                        style = MiuixTheme.textStyles.body1,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
                return@Column
            }

            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BoardView(
                    position = position,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp).shadow(12.dp, androidx.compose.foundation.shape.RoundedCornerShape(22.dp), clip = false),
                    lastMove = lastMove,
                    checkSide = checkSide,
                    interactive = false,
                    showMarkers = false,
                    showCoordinates = controller.settings.coordinates,
                    animation = null,
                    onSquareTap = {},
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { selectedPly = (ply - 1).coerceAtLeast(0) },
                    enabled = ply > 0,
                ) {
                    Icon(
                        imageVector = MiuixIcons.ChevronBackward,
                        contentDescription = "上一步",
                        tint = if (ply > 0) scheme.onSurface else scheme.disabledOnSurface,
                    )
                }
                Text(
                    text = "第 $ply / ${records.size} 步",
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(
                    onClick = { selectedPly = (ply + 1).coerceAtMost(records.size) },
                    enabled = ply < records.size,
                ) {
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = "下一步",
                        tint = if (ply < records.size) scheme.onSurface else scheme.disabledOnSurface,
                    )
                }
            }

            // Summary for the human player.
            val playerIndices = records.indices.filter { records[it].piece.side == playerSide }
            val annotatedMine = playerIndices.mapNotNull { gc.annotations[it + 1] }
            val accuracy = if (annotatedMine.isNotEmpty()) annotatedMine.sumOf { it.quality.score } / annotatedMine.size else null
            val counts = MoveQuality.values().associateWith { q ->
                annotatedMine.count { it.quality == q }
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "你的表现",
                        style = MiuixTheme.textStyles.headline2,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = if (accuracy != null) "准确率 $accuracy%" else "分析中…",
                        style = MiuixTheme.textStyles.title4,
                        color = scheme.primary,
                    )
                }
                Text(
                    text = "已评注 ${gc.annotations.size}/${records.size} 步 · 按着法评级折算",
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                val summary = MoveQuality.values().filter { counts[it] ?: 0 > 0 }
                    .joinToString(" · ") { "${it.label} ${counts[it]}" }
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (gc.annotations.size < records.size) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        progress = { gc.annotations.size.toFloat() / records.size.toFloat() },
                        height = 3.dp,
                    )
                    Text(
                        text = gc.analyzingPly?.let { "正在分析第 $it 步…" } ?: "后台分析中…",
                        style = MiuixTheme.textStyles.footnote2,
                        color = scheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(records) { index, record ->
                    val plyIndex = index + 1
                    val selected = ply == plyIndex
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        onClick = { selectedPly = plyIndex },
                        cornerRadius = 16.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        colors = CardDefaults.defaultColors(
                            color = if (selected) scheme.tertiaryContainer else scheme.surfaceContainer,
                            contentColor = if (selected) scheme.onTertiaryContainer else scheme.onSurfaceContainer,
                        ),
                    ) {
                        AnnotationLine(
                            ply = plyIndex,
                            record = record,
                            annotation = gc.annotations[plyIndex],
                            analyzing = gc.analyzingPly == plyIndex,
                        )
                    }
                }
            }
        }
    }
}
