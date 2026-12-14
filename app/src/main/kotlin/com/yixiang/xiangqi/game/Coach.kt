package com.yixiang.xiangqi.game

import com.yixiang.xiangqi.core.Game
import com.yixiang.xiangqi.core.Move
import com.yixiang.xiangqi.core.MoveRecord
import com.yixiang.xiangqi.core.Notation
import com.yixiang.xiangqi.core.PieceType
import com.yixiang.xiangqi.core.Position
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.core.Sq
import com.yixiang.xiangqi.core.Uci
import com.yixiang.xiangqi.engine.PvLine
import com.yixiang.xiangqi.engine.ScoreKind
import com.yixiang.xiangqi.engine.SearchOutcome
import com.yixiang.xiangqi.engine.SearchRequest
import com.yixiang.xiangqi.engine.Searcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

enum class MoveQuality(val label: String) {
    BEST("最佳"),
    GOOD("好棋"),
    OK("一般"),
    INACCURATE("不精确"),
    MISTAKE("失误"),
    BLUNDER("漏着");

    /** 0..100 score used for the per-game accuracy summary. */
    val score: Int
        get() = when (this) {
            BEST -> 100
            GOOD -> 90
            OK -> 70
            INACCURATE -> 45
            MISTAKE -> 20
            BLUNDER -> 0
        }
}

data class Annotation(
    val ply: Int,
    val side: Side,
    val notation: String,
    val quality: MoveQuality,
    val lossCp: Int,
    /** Red-perspective evaluation after this move (mate scores are mapped to a large centipawn value). */
    val evalRed: Int,
    val comment: String,
    val bestMoveUci: String?,
    val bestNotation: String?,
    val bestPv: List<String>,
    val nextPv: List<String>,
    val depth: Int,
)

data class Hint(
    val move: Move,
    val uci: String,
    val notation: String,
    val text: String,
    val evalRed: Int,
    val pv: List<String>,
)

/**
 * Turns Pikafish evaluations into move annotations, Chinese commentary and hints.
 * Analysis results are cached by (position command, config), so a position analyzed
 * for one move is reused by the next move, the hint and the review screen.
 */
class Coach(private val searcher: Searcher) {
    private val cache = HashMap<String, SearchOutcome>()
    private val cacheMutex = Mutex()

    companion object {
        const val ANNOTATION_DEPTH = 16
        const val ANNOTATION_TIME_MS = 280L
        const val ANNOTATION_MULTIPV = 3
        const val HINT_DEPTH = 22
        const val HINT_TIME_MS = 1000L
        const val MATE_SCORE = 29000

        fun sideLabel(side: Side): String = if (side == Side.RED) "红方" else "黑方"

        fun signed(cp: Int): String = if (cp > 0) "+$cp" else cp.toString()

        fun evalPhrase(evalRed: Int): String = when {
            evalRed >= 1500 -> "红方胜势（${signed(evalRed)}）"
            evalRed >= 300 -> "红方明显占优（${signed(evalRed)}）"
            evalRed >= 80 -> "红方稍优（${signed(evalRed)}）"
            evalRed > -80 -> "局面大致均势（${signed(evalRed)}）"
            evalRed > -300 -> "黑方稍优（${signed(evalRed)}）"
            evalRed > -1500 -> "黑方明显占优（${signed(evalRed)}）"
            else -> "黑方胜势（${signed(evalRed)}）"
        }

        /** Red-perspective evaluation of a search outcome whose side to move is [sideToMove]. */
        fun redEval(outcome: SearchOutcome?, sideToMove: Side): Int? {
            val line = outcome?.bestLine ?: return null
            val cp = line.score.toCp()
            return if (sideToMove == Side.RED) cp else -cp
        }

        fun classify(isBestMove: Boolean, loss: Int, beforeCp: Int, afterCp: Int): MoveQuality {
            var q = when {
                loss <= 25 -> if (isBestMove) MoveQuality.BEST else MoveQuality.GOOD
                loss <= 60 -> MoveQuality.OK
                loss <= 150 -> MoveQuality.INACCURATE
                loss <= 400 -> MoveQuality.MISTAKE
                else -> MoveQuality.BLUNDER
            }
            // When the game is already decided in the mover's favour, a small drop is not a blunder.
            if (afterCp > 800 && q == MoveQuality.BLUNDER) q = MoveQuality.MISTAKE
            if (afterCp > 800 && q == MoveQuality.MISTAKE) q = MoveQuality.INACCURATE
            if (afterCp > 1500 && q == MoveQuality.INACCURATE) q = MoveQuality.OK
            if (beforeCp < -800 && q.ordinal >= MoveQuality.MISTAKE.ordinal) q = MoveQuality.OK
            return q
        }
    }

    private fun cacheKey(positionCommand: String, depth: Int, movetimeMs: Long, multiPv: Int): String =
        "$multiPv|$depth|$movetimeMs|$positionCommand"

    suspend fun analyzeCached(
        positionCommand: String,
        depth: Int = ANNOTATION_DEPTH,
        movetimeMs: Long = ANNOTATION_TIME_MS,
        multiPv: Int = ANNOTATION_MULTIPV,
        threads: Int? = null,
        hashMb: Int? = null,
    ): SearchOutcome {
        val key = cacheKey(positionCommand, depth, movetimeMs, multiPv)
        cacheMutex.withLock { cache[key]?.let { return it } }
        val outcome = searcher.search(SearchRequest(positionCommand, depth, movetimeMs, multiPv, threads, hashMb))
        cacheMutex.withLock { cache[key] = outcome }
        return outcome
    }

    fun cached(positionCommand: String, depth: Int = ANNOTATION_DEPTH, movetimeMs: Long = ANNOTATION_TIME_MS, multiPv: Int = ANNOTATION_MULTIPV): SearchOutcome? {
        val key = cacheKey(positionCommand, depth, movetimeMs, multiPv)
        return cache[key]
    }

    /** Pre-analyzes a position with the annotation config (used for the eval display and cache warmth). */
    suspend fun preAnalyze(game: Game) {
        analyzeCached(game.positionCommand(), ANNOTATION_DEPTH, ANNOTATION_TIME_MS, ANNOTATION_MULTIPV)
    }

    fun currentRedEval(game: Game): Int? {
        val outcome = cached(game.positionCommand()) ?: return null
        return redEval(outcome, game.sideToMove)
    }

    /**
     * Annotates record [ply] (1-based). Requires the game to still contain the position;
     * uses cached analyses of the positions before and after the move.
     */
    suspend fun annotate(game: Game, ply: Int): Annotation? {
        val rec = game.records.getOrNull(ply - 1) ?: return null
        val beforeCmd = game.positionCommand(ply - 1)
        val afterCmd = game.positionCommand(ply)
        val beforeOutcome = analyzeCached(beforeCmd)
        val afterOutcome = try {
            analyzeCached(afterCmd)
        } catch (e: Exception) {
            null
        }
        return buildAnnotation(game, ply, rec, beforeOutcome, afterOutcome)
    }

    fun buildAnnotation(
        game: Game,
        ply: Int,
        rec: MoveRecord,
        beforeOutcome: SearchOutcome,
        afterOutcome: SearchOutcome?,
    ): Annotation? {
        val beforeLine = beforeOutcome.bestLine ?: return null
        val mover = rec.piece.side
        val beforeCp = beforeLine.score.toCp()
        val terminalWin = rec.mate || rec.stalemate
        val afterBest = afterOutcome?.bestLine
        val afterForMover = when {
            terminalWin -> MATE_SCORE
            afterBest != null -> -afterBest.score.toCp()
            else -> beforeCp
        }
        val loss = (beforeCp - afterForMover).coerceAtLeast(0).coerceAtMost(20000)
        val bestMoveUci = beforeLine.pv.firstOrNull()
        val isBest = bestMoveUci != null && bestMoveUci == rec.uci
        val quality = if (terminalWin) MoveQuality.BEST else classify(isBest, loss, beforeCp, afterForMover)

        // Red-perspective evaluation after the move.
        val afterSide = mover.other()
        val evalRed = when {
            terminalWin -> if (mover == Side.RED) MATE_SCORE else -MATE_SCORE
            afterBest != null -> {
                val cp = afterBest.score.toCp()
                if (afterSide == Side.RED) cp else -cp
            }
            else -> if (mover == Side.RED) beforeCp else -beforeCp
        }

        val beforePosition = game.positionAt(ply - 1)
        val afterPosition = game.positionAt(ply)

        val bestNotation = bestMoveUci?.let { Uci.parse(it) }?.let { m ->
            val p = beforePosition.pieceAt(m.from)
            if (p != null) Notation.of(beforePosition, m) else null
        }
        val bestPv: List<String> = beforeLine.pv.let { pv ->
            val list = Notation.pv(beforePosition, pv, 5)
            list
        }
        val nextPv: List<String> = afterBest?.pv?.let { Notation.pv(afterPosition, it, 5) } ?: emptyList()

        val comment = buildComment(
            rec = rec,
            quality = quality,
            isBest = isBest,
            loss = loss,
            evalRed = evalRed,
            bestNotation = bestNotation,
            bestPv = bestPv,
            nextPv = nextPv,
            terminal = terminalWin,
            afterLine = afterBest,
        )

        return Annotation(
            ply = ply,
            side = mover,
            notation = rec.notation,
            quality = quality,
            lossCp = loss,
            evalRed = evalRed,
            comment = comment,
            bestMoveUci = bestMoveUci,
            bestNotation = bestNotation,
            bestPv = bestPv,
            nextPv = nextPv,
            depth = maxOf(beforeOutcome.depth, afterOutcome?.depth ?: 0),
        )
    }

    private fun describeMove(rec: MoveRecord): String {
        val parts = ArrayList<String>(3)
        rec.captured?.let { parts.add("吃掉${it.displayName}") }
        if (rec.check) parts.add(if (rec.mate) "将死" else "将军")
        if (rec.piece.type == PieceType.PAWN) {
            val fromRank = Sq.rank(rec.move.from)
            val toRank = Sq.rank(rec.move.to)
            val crossedBefore = if (rec.piece.side == Side.RED) fromRank >= 5 else fromRank <= 4
            val crossedAfter = if (rec.piece.side == Side.RED) toRank >= 5 else toRank <= 4
            if (!crossedBefore && crossedAfter) parts.add("兵过河")
        }
        return parts.joinToString("，")
    }

    private fun buildComment(
        rec: MoveRecord,
        quality: MoveQuality,
        isBest: Boolean,
        loss: Int,
        evalRed: Int,
        bestNotation: String?,
        bestPv: List<String>,
        nextPv: List<String>,
        terminal: Boolean,
        afterLine: PvLine?,
    ): String {
        val sb = StringBuilder()
        val side = sideLabel(rec.piece.side)
        val desc = describeMove(rec)
        if (terminal) {
            val how = if (rec.mate) "将死对手" else "困毙对手"
            sb.append("${rec.notation} ${how}，${side}获胜！")
            return sb.toString()
        }
        if (isBest) {
            sb.append("与引擎首选一致。")
        } else if (bestNotation != null) {
            if (loss <= 15) {
                sb.append("与引擎首选 ").append(bestNotation).append(" 评价相当。")
            } else {
                sb.append("引擎首选 ").append(bestNotation).append("。")
                sb.append("本步损失约 ").append(loss).append(" 分（约 ")
                    .append(String.format(java.util.Locale.US, "%.1f", loss / 100.0)).append(" 兵的价值）。")
            }
        } else {
            sb.append("本步损失约 ").append(loss).append(" 分。")
        }
        if (desc.isNotEmpty()) sb.append(desc).append("。")

        val lineMate = afterLine?.score?.let { if (it.kind == ScoreKind.MATE) it.value else null }
        sb.append(when {
            lineMate != null && lineMate > 0 -> "${sideLabel(rec.piece.side.other())}可在 ${lineMate} 步内将死对方。"
            lineMate != null && lineMate < 0 -> "${side}可在 ${abs(lineMate)} 步内将死对方。"
            else -> evalPhrase(evalRed) + "。"
        })

        val plan = if (isBest) nextPv else bestPv.drop(1)
        if (plan.isNotEmpty()) {
            sb.append("后续：").append(plan.take(4).joinToString("、")).append("。")
        }
        return sb.toString()
    }

    /** Best move + explanation for the current position (the "hint" button). */
    suspend fun hint(game: Game): Hint? {
        val command = game.positionCommand()
        val outcome = analyzeCached(command, HINT_DEPTH, HINT_TIME_MS, 2)
        val line = outcome.bestLine ?: return null
        val uci = line.pv.firstOrNull() ?: return null
        val move = Uci.parse(uci) ?: return null
        val position = game.position
        if (position.pieceAt(move.from)?.side != position.sideToMove) return null
        val notation = Notation.of(position, move)
        val sideToMove = position.sideToMove
        val pvNotations = Notation.pv(position, line.pv, 6)
        val scoreText = when {
            line.score.kind == ScoreKind.MATE && line.score.value > 0 ->
                "${sideLabel(sideToMove)}可在 ${line.score.value} 步内将死对方"

            line.score.kind == ScoreKind.MATE && line.score.value < 0 ->
                "${sideLabel(sideToMove)}正被 ${abs(line.score.value)} 步杀棋，务必选择最顽强的防守"

            else -> evalPhrase(if (sideToMove == Side.RED) line.score.toCp() else -line.score.toCp())
        }
        val follow = pvNotations.drop(1).take(4)
        val text = buildString {
            append("推荐 ").append(notation).append("。").append(scoreText).append("。")
            if (follow.isNotEmpty()) append("后续：").append(follow.joinToString("、")).append("。")
        }
        return Hint(
            move = move,
            uci = uci,
            notation = notation,
            text = text,
            evalRed = if (sideToMove == Side.RED) line.score.toCp() else -line.score.toCp(),
            pv = follow,
        )
    }

    /** Evaluates the best line of an outcome from the mover's perspective. */
    fun moverScore(outcome: SearchOutcome): Int = outcome.bestLine?.score?.toCp() ?: 0
}
