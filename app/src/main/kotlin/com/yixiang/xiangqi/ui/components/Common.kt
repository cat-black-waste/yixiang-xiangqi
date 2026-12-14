package com.yixiang.xiangqi.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yixiang.xiangqi.core.MoveRecord
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.game.Annotation
import com.yixiang.xiangqi.game.Coach
import com.yixiang.xiangqi.game.MoveQuality
import com.yixiang.xiangqi.ui.theme.LocalMotionEnabled
import com.yixiang.xiangqi.ui.theme.LocalYixiangDark
import com.yixiang.xiangqi.ui.theme.qualityColor
import com.yixiang.xiangqi.ui.theme.sidePalette
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/**
 * Staggered entrance for home sections: fade + rise, 280–320 ms on an emphasized
 * decelerate curve, 45 ms between items. Collapses to instant when motion is off.
 */
@Composable
fun Reveal(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val motion = LocalMotionEnabled.current
    var visible by remember { mutableStateOf(!motion) }
    LaunchedEffect(Unit) {
        if (motion) {
            delay(index * 45L)
            visible = true
        } else {
            visible = true
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(durationMillis = 260, easing = EmphasizedDecelerate)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 320, easing = EmphasizedDecelerate),
                initialOffsetY = { it / 6 },
            ),
        exit = fadeOut(tween(durationMillis = 140)),
    ) {
        content()
    }
}

@Composable
fun PulseDot(color: Color, pulsing: Boolean, modifier: Modifier = Modifier) {
    val motion = LocalMotionEnabled.current
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val raw by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
        label = "alpha",
    )
    val alpha = when {
        !pulsing -> 1f
        motion -> raw
        else -> 0.75f
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha)),
    )
}

/** Compact quality tag: 10 dp / 6 dp inner padding, supporting text role, never colour alone. */
@Composable
fun QualityTag(quality: MoveQuality, modifier: Modifier = Modifier) {
    val color = qualityColor(quality)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = quality.label,
            style = MiuixTheme.textStyles.footnote1,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Red / black evaluation bar with the textual assessment underneath. */
@Composable
fun EvalBar(evalRed: Int, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    val dark = LocalYixiangDark.current
    val sides = remember(dark) { sidePalette(dark) }
    val raw = (1.0 / (1.0 + Math.pow(10.0, -evalRed / 400.0))).coerceIn(0.04, 0.96).toFloat()
    val fraction by animateFloatAsState(
        targetValue = raw,
        animationSpec = tween(durationMillis = 340, easing = EmphasizedDecelerate),
        label = "evalFraction",
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("红方", style = MiuixTheme.textStyles.footnote1, color = sides.red, fontWeight = FontWeight.SemiBold)
            Text("黑方", style = MiuixTheme.textStyles.footnote1, color = sides.black, fontWeight = FontWeight.SemiBold)
        }
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(sides.black.copy(alpha = 0.35f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(sides.red),
            )
        }
        Text(
            text = Coach.evalPhrase(evalRed),
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** One move with its annotation (used in the notes sheet and in the review list). */
@Composable
fun AnnotationLine(
    ply: Int,
    record: MoveRecord,
    annotation: Annotation?,
    analyzing: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val dark = LocalYixiangDark.current
    val sides = remember(dark) { sidePalette(dark) }
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${(ply + 1) / 2}.",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.width(30.dp),
            )
            Text(
                text = record.notation,
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (record.piece.side == Side.RED) "红" else "黑",
                style = MiuixTheme.textStyles.footnote2,
                color = if (record.piece.side == Side.RED) sides.red else sides.black,
            )
            Spacer(Modifier.weight(1f))
            when {
                annotation != null -> QualityTag(annotation.quality)
                analyzing -> Text(
                    text = "分析中…",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.primary,
                )
                else -> Text(
                    text = "待分析",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        val text = annotation?.comment ?: if (analyzing) "引擎正在分析这一步…" else "等待引擎分析"
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = 30.dp, top = 4.dp),
        )
    }
}
