package com.yixiang.xiangqi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.yixiang.xiangqi.core.Move
import com.yixiang.xiangqi.core.Piece
import com.yixiang.xiangqi.core.Position
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.core.Sq
import com.yixiang.xiangqi.ui.theme.BoardPalette
import com.yixiang.xiangqi.ui.theme.LocalMotionEnabled
import com.yixiang.xiangqi.ui.theme.LocalYixiangDark
import com.yixiang.xiangqi.ui.theme.YixiangKai
import com.yixiang.xiangqi.ui.theme.boardPalette
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A move currently being animated on the board. */
data class BoardAnimation(
    val id: Long,
    val move: Move,
    val piece: Piece,
    val captured: Piece?,
)

private const val MARGIN_CELLS = 0.62f
private const val BOARD_ASPECT = 8.0f + 2 * MARGIN_CELLS
private const val BOARD_ASPECT_H = 9.0f + 2 * MARGIN_CELLS

/**
 * The xiangqi board, fully drawn on a Compose Canvas: wood-tone board, palace lines,
 * river text, star marks, pieces with layered shading, selection / target markers, check
 * glow, a hint arrow and a piece move animation. Coordinates are in cells so everything
 * scales with the layout.
 */
@Composable
fun BoardView(
    position: Position,
    modifier: Modifier = Modifier,
    selectedSquare: Int? = null,
    legalTargets: List<Int> = emptyList(),
    lastMove: Move? = null,
    hint: Move? = null,
    checkSide: Side? = null,
    interactive: Boolean = true,
    showMarkers: Boolean = true,
    showCoordinates: Boolean = true,
    animation: BoardAnimation? = null,
    onAnimationEnd: (Long) -> Unit = {},
    onSquareTap: (Int) -> Unit = {},
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val dark = LocalYixiangDark.current
    val accent = MiuixTheme.colorScheme.primary
    val palette = remember(dark, accent) { boardPalette(dark, accent) }
    val motion = LocalMotionEnabled.current
    val errorColor = MiuixTheme.colorScheme.error

    val progress = remember { Animatable(1f) }
    val easing = remember { CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f) }
    LaunchedEffect(animation?.id, motion) {
        val anim = animation
        if (anim == null) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (!motion) {
            progress.snapTo(1f)
            onAnimationEnd(anim.id)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 250, easing = easing))
        onAnimationEnd(anim.id)
    }

    val pulseTransition = rememberInfiniteTransition(label = "boardPulse")
    val pulseRaw by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 950), RepeatMode.Reverse),
        label = "pulse",
    )
    val pulse = if (motion) pulseRaw else 0.5f
    val selectionProgress by animateFloatAsState(
        targetValue = if (selectedSquare != null) 1f else 0f,
        animationSpec = tween(140),
        label = "selection",
    )

    val stateDescription = buildString {
        append("中国象棋棋盘，")
        append(if (position.sideToMove == Side.RED) "红方走棋" else "黑方走棋")
        if (checkSide != null) {
            append("，")
            append(if (checkSide == Side.RED) "红方被将军" else "黑方被将军")
        }
    }

    Canvas(
        modifier = modifier
            .aspectRatio(BOARD_ASPECT / BOARD_ASPECT_H)
            .semantics { contentDescription = stateDescription }
            .pointerInput(interactive) {
                if (!interactive) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    if (w <= 0f || h <= 0f) return@detectTapGestures
                    val cell = min(w / BOARD_ASPECT, h / BOARD_ASPECT_H)
                    val ox = (w - 8f * cell) / 2f
                    val oy = (h - 9f * cell) / 2f
                    val file = ((offset.x - ox) / cell).roundToInt()
                    val row = ((offset.y - oy) / cell).roundToInt()
                    if (file in 0..8 && row in 0..9) {
                        val cx = ox + file * cell
                        val cy = oy + row * cell
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        if (dx * dx + dy * dy <= (cell * 0.52f) * (cell * 0.52f)) {
                            onSquareTap(Sq.of(file, 9 - row))
                        }
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val cell = min(w / BOARD_ASPECT, h / BOARD_ASPECT_H)
        val ox = (w - 8f * cell) / 2f
        val oy = (h - 9f * cell) / 2f

        fun point(file: Int, rank: Int): Offset = Offset(ox + file * cell, oy + (9 - rank) * cell)

        // Board surface.
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.top, palette.bottom),
                startY = 0f,
                endY = h,
            ),
            size = size,
            cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
        )
        // Soft light from the top-left for depth.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(w * 0.25f, h * 0.10f),
                radius = w * 0.95f,
            ),
            size = size,
        )

        // Decorative double frame.
        val framePad = cell * 0.14f
        drawRoundRect(
            color = palette.gridStrong.copy(alpha = 0.40f),
            topLeft = Offset(ox - framePad, oy - framePad),
            size = Size(8f * cell + 2 * framePad, 9f * cell + 2 * framePad),
            cornerRadius = CornerRadius(cell * 0.14f),
            style = Stroke(width = cell * 0.026f),
        )

        // Grid: horizontal lines.
        val gridWidth = cell * 0.021f
        for (row in 0..9) {
            val y = oy + row * cell
            drawLine(palette.grid, Offset(ox, y), Offset(ox + 8f * cell, y), strokeWidth = gridWidth)
        }
        // Grid: vertical lines (interior files stop at the river).
        for (file in 0..8) {
            val x = ox + file * cell
            if (file == 0 || file == 8) {
                drawLine(palette.grid, Offset(x, oy), Offset(x, oy + 9f * cell), strokeWidth = gridWidth)
            } else {
                drawLine(palette.grid, Offset(x, oy), Offset(x, oy + 4f * cell), strokeWidth = gridWidth)
                drawLine(palette.grid, Offset(x, oy + 5f * cell), Offset(x, oy + 9f * cell), strokeWidth = gridWidth)
            }
        }
        // Outer border, a touch heavier.
        drawRect(
            color = palette.gridStrong,
            topLeft = Offset(ox, oy),
            size = Size(8f * cell, 9f * cell),
            style = Stroke(width = cell * 0.05f, join = StrokeJoin.Miter, cap = StrokeCap.Square),
        )

        // Palaces.
        val palaceWidth = cell * 0.021f
        listOf(
            point(3, 9) to point(5, 7),
            point(5, 9) to point(3, 7),
            point(3, 0) to point(5, 2),
            point(5, 0) to point(3, 2),
        ).forEach { (a, b) ->
            drawLine(palette.grid, a, b, strokeWidth = palaceWidth)
        }

        // Star marks at cannon and pawn starting squares.
        fun starMark(file: Int, rank: Int) {
            val c = point(file, rank)
            val gap = cell * 0.085f
            val len = cell * 0.15f
            val stroke = cell * 0.03f
            for (sx in intArrayOf(-1, 1)) {
                for (sy in intArrayOf(-1, 1)) {
                    if ((file == 0 && sx < 0) || (file == 8 && sx > 0)) continue
                    val x0 = c.x + sx * gap
                    val y0 = c.y + sy * gap
                    drawLine(palette.gridStrong, Offset(x0, y0), Offset(x0 + sx * len, y0), stroke, cap = StrokeCap.Round)
                    drawLine(palette.gridStrong, Offset(x0, y0), Offset(x0, y0 + sy * len), stroke, cap = StrokeCap.Round)
                }
            }
        }
        for (file in intArrayOf(1, 7)) {
            starMark(file, 2)
            starMark(file, 7)
        }
        for (file in intArrayOf(0, 2, 4, 6, 8)) {
            starMark(file, 3)
            starMark(file, 6)
        }

        // River text.
        val riverY = oy + 4.5f * cell
        val riverStyle = TextStyle(
            fontFamily = YixiangKai,
            fontSize = (cell * 0.52f).toSp(),
            color = palette.riverText,
            letterSpacing = (cell * 0.16f).toSp(),
        )
        val riverLeft = textMeasurer.measure("楚河", riverStyle)
        drawText(
            textLayoutResult = riverLeft,
            topLeft = Offset(ox + 2f * cell - riverLeft.size.width / 2f, riverY - riverLeft.size.height / 2f),
        )
        val riverRight = textMeasurer.measure("汉界", riverStyle)
        drawText(
            textLayoutResult = riverRight,
            topLeft = Offset(ox + 6f * cell - riverRight.size.width / 2f, riverY - riverRight.size.height / 2f),
        )

        // Coordinates (red's numerals at the bottom, black's digits at the top).
        if (showCoordinates) {
            val coordStyle = TextStyle(
                fontFamily = YixiangKai,
                fontSize = (cell * 0.25f).toSp(),
                color = palette.coordinate,
            )
            val numerals = arrayOf("一", "二", "三", "四", "五", "六", "七", "八", "九")
            for (file in 0..8) {
                val bottom = textMeasurer.measure(numerals[8 - file], coordStyle)
                drawText(
                    textLayoutResult = bottom,
                    topLeft = Offset(
                        point(file, 0).x - bottom.size.width / 2f,
                        oy + 9f * cell + cell * 0.16f,
                    ),
                )
                val top = textMeasurer.measure((file + 1).toString(), coordStyle)
                drawText(
                    textLayoutResult = top,
                    topLeft = Offset(
                        point(file, 9).x - top.size.width / 2f,
                        oy - cell * 0.16f - top.size.height,
                    ),
                )
            }
        }

        // Highlight of the last move and the selected square.
        fun squareHighlight(sq: Int, alpha: Float) {
            val c = point(Sq.file(sq), Sq.rank(sq))
            val side = cell * 0.92f
            drawRoundRect(
                color = palette.highlight.copy(alpha = alpha),
                topLeft = Offset(c.x - side / 2f, c.y - side / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f),
            )
        }
        lastMove?.let {
            squareHighlight(it.from, 0.17f)
            squareHighlight(it.to, 0.22f)
        }
        selectedSquare?.let { squareHighlight(it, 0.14f + 0.10f * selectionProgress) }

        // Check glow around the king in check.
        if (checkSide != null) {
            val kingSq = position.kingSquare(checkSide)
            if (kingSq >= 0) {
                val c = point(Sq.file(kingSq), Sq.rank(kingSq))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            errorColor.copy(alpha = 0.50f + 0.25f * pulse),
                            errorColor.copy(alpha = 0.0f),
                        ),
                        center = c,
                        radius = cell * 1.0f,
                    ),
                    radius = cell * 1.0f,
                    center = c,
                )
            }
        }

        // Legal target markers.
        if (showMarkers) {
            for (target in legalTargets) {
                if (target !in 0 until Sq.COUNT) continue
                val c = point(Sq.file(target), Sq.rank(target))
                if (position.pieceAt(target) == null) {
                    drawCircle(
                        color = palette.highlight.copy(alpha = 0.85f),
                        radius = cell * 0.09f,
                        center = c,
                    )
                } else {
                    drawCircle(
                        color = palette.highlight.copy(alpha = 0.85f),
                        radius = cell * 0.41f,
                        center = c,
                        style = Stroke(width = cell * 0.055f),
                    )
                }
            }
        }

        // Pieces (the piece being animated is skipped and drawn separately below).
        val anim = animation
        val animProgress = progress.value
        val animating = anim != null && animProgress < 1f
        for (sq in 0 until Sq.COUNT) {
            val piece = position.pieceAt(sq) ?: continue
            if (animating && anim != null && sq == anim.move.to) continue
            val center = point(Sq.file(sq), Sq.rank(sq))
            val selected = sq == selectedSquare
            drawPiece(
                center = center,
                piece = piece,
                cellPx = cell,
                selected = selected,
                alpha = 1f,
                textMeasurer = textMeasurer,
                palette = palette,
                font = YixiangKai,
                scale = if (selected) 1f + 0.06f * selectionProgress else 1f,
            )
        }

        // Move animation: captured piece fades, moving piece glides on a subtle arc.
        if (anim != null && animProgress < 1f) {
            val from = point(Sq.file(anim.move.from), Sq.rank(anim.move.from))
            val to = point(Sq.file(anim.move.to), Sq.rank(anim.move.to))
            val p = animProgress
            if (anim.captured != null) {
                drawPiece(
                    center = to,
                    piece = anim.captured,
                    cellPx = cell,
                    selected = false,
                    alpha = (1f - p) * 0.85f,
                    textMeasurer = textMeasurer,
                    palette = palette,
                    font = YixiangKai,
                    scale = 1f - 0.1f * p,
                )
            }
            val x = from.x + (to.x - from.x) * p
            val y = from.y + (to.y - from.y) * p
            drawPiece(
                center = Offset(x, y),
                piece = anim.piece,
                cellPx = cell,
                selected = false,
                alpha = 1f,
                textMeasurer = textMeasurer,
                palette = palette,
                font = YixiangKai,
                scale = 1f + 0.05f * sin(p * PI.toFloat()),
                lifted = true,
            )
        }

        // Hint arrow.
        if (hint != null) {
            val from = point(Sq.file(hint.from), Sq.rank(hint.from))
            val to = point(Sq.file(hint.to), Sq.rank(hint.to))
            val dx = to.x - from.x
            val dy = to.y - from.y
            val length = kotlin.math.sqrt(dx * dx + dy * dy)
            if (length > 1f) {
                val ux = dx / length
                val uy = dy / length
                val alpha = 0.55f + 0.35f * pulse
                val color = palette.highlight.copy(alpha = alpha)
                val start = Offset(from.x + ux * cell * 0.30f, from.y + uy * cell * 0.30f)
                val tip = Offset(to.x - ux * cell * 0.16f, to.y - uy * cell * 0.16f)
                drawLine(color, start, tip, strokeWidth = cell * 0.12f, cap = StrokeCap.Round)
                val headBase = Offset(tip.x - ux * cell * 0.26f, tip.y - uy * cell * 0.26f)
                val perpX = -uy
                val perpY = ux
                val path = Path().apply {
                    moveTo(tip.x + ux * cell * 0.08f, tip.y + uy * cell * 0.08f)
                    lineTo(headBase.x + perpX * cell * 0.17f, headBase.y + perpY * cell * 0.17f)
                    lineTo(headBase.x - perpX * cell * 0.17f, headBase.y - perpY * cell * 0.17f)
                    close()
                }
                drawPath(path, color)
            }
        }
    }
}

private fun DrawScope.drawPiece(
    center: Offset,
    piece: Piece,
    cellPx: Float,
    selected: Boolean,
    alpha: Float,
    textMeasurer: TextMeasurer,
    palette: BoardPalette,
    font: FontFamily,
    scale: Float = 1f,
    lifted: Boolean = false,
) {
    val r = cellPx * 0.44f * scale
    val ink = if (piece.side == Side.RED) palette.redInk else palette.blackInk

    // Drop shadow (deeper when the piece is lifted for a move animation).
    drawCircle(
        color = palette.pieceShadow.copy(alpha = (if (lifted) 0.45f else 0.28f) * alpha),
        radius = r * 1.02f,
        center = Offset(center.x + r * 0.05f, center.y + r * (if (lifted) 0.16f else 0.09f)),
    )
    // Face with a soft radial light.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(palette.pieceFaceLight, palette.pieceFace),
            center = Offset(center.x - r * 0.36f, center.y - r * 0.42f),
            radius = r * 2.0f,
        ),
        radius = r,
        center = center,
        alpha = alpha,
    )
    // Rim.
    drawCircle(
        color = palette.pieceRim.copy(alpha = 0.85f * alpha),
        radius = r,
        center = center,
        style = Stroke(width = r * 0.075f),
    )
    // Inner engraved ring.
    drawCircle(
        color = ink.copy(alpha = 0.38f * alpha),
        radius = r * 0.76f,
        center = center,
        style = Stroke(width = r * 0.035f),
    )
    // Selection ring.
    if (selected) {
        drawCircle(
            color = palette.highlight.copy(alpha = 0.95f * alpha),
            radius = r * 1.10f,
            center = center,
            style = Stroke(width = r * 0.09f),
        )
    }
    // Glyph.
    val style = TextStyle(
        color = ink.copy(alpha = alpha),
        fontSize = (r * 1.08f).toSp(),
        fontFamily = font,
        fontWeight = FontWeight.Medium,
    )
    val layout = textMeasurer.measure(piece.displayName, style)
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            center.x - layout.size.width / 2f,
            center.y - layout.size.height / 2f - r * 0.015f,
        ),
    )
}
