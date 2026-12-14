package com.yixiang.xiangqi.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.core.Game
import com.yixiang.xiangqi.core.GameResult
import com.yixiang.xiangqi.core.Move
import com.yixiang.xiangqi.core.Side
import com.yixiang.xiangqi.core.Termination
import com.yixiang.xiangqi.core.Uci
import com.yixiang.xiangqi.data.SavedGame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Drives one human-vs-robot game: board interaction, the robot's turn, hints,
 * background annotations and persistence. All state is Compose snapshot state and
 * is mutated on the main dispatcher only.
 */
class GameController(private val app: AppController) {
    private val scope: CoroutineScope get() = app.scope

    var game: Game = Game()
        private set
    var level by mutableStateOf(app.settings.defaultLevel)
        private set
    var playerSide by mutableStateOf(app.settings.defaultPlayerSide)
        private set
    var started by mutableStateOf(false)
        private set
    var selectedSquare by mutableStateOf<Int?>(null)
        private set
    var legalTargets by mutableStateOf<List<Int>>(emptyList())
        private set
    var thinking by mutableStateOf(false)
        private set
    var hint by mutableStateOf<Hint?>(null)
        private set
    var hintLoading by mutableStateOf(false)
        private set
    val annotations = mutableStateMapOf<Int, Annotation>()
    var analyzingPly by mutableStateOf<Int?>(null)
        private set
    var engineError by mutableStateOf<String?>(null)
        private set
    var evalRed by mutableStateOf<Int?>(null)
        private set

    /** Incremented whenever the board position changes (Compose observes it). */
    var revision by mutableIntStateOf(0)
        private set

    private var robotJob: Job? = null
    private var backgroundJob: Job? = null
    private var hintJob: Job? = null
    private var version = 0

    val isPlayerTurn: Boolean
        get() = started && !game.isOver && game.sideToMove == playerSide && !thinking

    val lastMove: Move?
        get() = game.lastRecord()?.move

    val canUndo: Boolean
        get() = started && game.canUndo() && !thinking

    val robot: LevelSpec
        get() = Levels.of(level)

    init {
        restore()
    }

    private fun restore() {
        val saved = app.store.load() ?: return
        level = saved.level.coerceIn(1, 10)
        playerSide = saved.playerSide
        game.restore(saved.moves)
        if (saved.finished && !game.isOver) {
            // A resignation is not derivable from the move list.
            game.resign(playerSide)
        }
        started = true
        revision++
        if (game.isOver) {
            evalRed = terminalEval()
            scheduleBackground()
        } else if (game.sideToMove != playerSide) {
            robotTurn()
        } else {
            scheduleBackground()
        }
    }

    fun newGame(newLevel: Int, side: Side) {
        cancelAllJobs()
        version++
        thinking = false
        hint = null
        hintLoading = false
        analyzingPly = null
        engineError = null
        selectedSquare = null
        legalTargets = emptyList()
        level = newLevel.coerceIn(1, 10)
        playerSide = side
        game.reset()
        annotations.clear()
        evalRed = null
        started = true
        revision++
        persist()
        if (game.sideToMove != playerSide) robotTurn() else scheduleBackground()
    }

    private fun cancelAllJobs() {
        robotJob?.cancel(); robotJob = null
        backgroundJob?.cancel(); backgroundJob = null
        hintJob?.cancel(); hintJob = null
    }

    private fun persist() {
        if (!started) return
        app.store.save(
            SavedGame(
                moves = game.records.map { it.uci },
                level = level,
                playerSide = playerSide,
                finished = game.isOver,
            ),
        )
    }

    // ------------------------------------------------------------ interaction

    fun onSquareTap(sq: Int) {
        if (!started || game.isOver || thinking || game.sideToMove != playerSide) return
        if (sq !in 0 until 90) return
        val tapped = game.position.pieceAt(sq)
        val selected = selectedSquare
        when {
            selected == null -> {
                if (tapped != null && tapped.side == playerSide) select(sq)
            }
            sq == selected -> clearSelection()
            legalTargets.contains(sq) -> {
                val move = Move(selected, sq)
                clearSelection()
                playHuman(move)
            }
            tapped != null && tapped.side == playerSide -> select(sq)
            else -> clearSelection()
        }
    }

    private fun select(sq: Int) {
        val piece = game.position.pieceAt(sq)
        if (piece == null || piece.side != playerSide) return
        selectedSquare = sq
        legalTargets = game.legalMoves().filter { it.from == sq }.map { it.to }
    }

    private fun clearSelection() {
        selectedSquare = null
        legalTargets = emptyList()
    }

    private fun playHuman(move: Move) {
        if (!started || game.isOver || thinking || game.sideToMove != playerSide) return
        val rec = game.makeMove(move) ?: return
        version++
        revision++
        selectedSquare = null
        legalTargets = emptyList()
        hint = null
        hintLoading = false
        hintJob?.cancel(); hintJob = null
        backgroundJob?.cancel(); backgroundJob = null
        analyzingPly = null
        evalRed = null
        persist()
        if (game.isOver) onGameOver() else robotTurn()
    }

    private fun robotTurn() {
        if (!started || game.isOver) return
        version++
        val token = version
        robotJob?.cancel()
        backgroundJob?.cancel(); backgroundJob = null
        hintJob?.cancel(); hintJob = null
        backgroundJob = null
        hint = null
        hintLoading = false
        analyzingPly = null
        selectedSquare = null
        legalTargets = emptyList()
        engineError = null
        thinking = true
        val spec = Levels.of(level)
        val positionCommand = game.positionCommand()
        val legalUci = game.legalMoves().map { Uci.format(it) }
        robotJob = scope.launch {
            try {
                val t0 = System.nanoTime()
                val chosen = app.engine.play(spec, positionCommand, legalUci)
                val elapsed = (System.nanoTime() - t0) / 1_000_000L
                val wait = spec.minThinkMs - elapsed
                if (wait > 0) delay(wait)
                if (version != token) return@launch
                var uci = chosen
                if (uci == null || !legalUci.contains(uci)) {
                    // Engine returned nothing usable: never leave the game stuck.
                    uci = legalUci.randomOrNull()
                }
                if (uci == null) {
                    thinking = false
                    return@launch
                }
                val move = Uci.parse(uci) ?: run {
                    thinking = false
                    return@launch
                }
                val rec = game.makeMove(move)
                thinking = false
                if (rec == null) {
                    engineError = "引擎给出了不合法的着法"
                    return@launch
                }
                revision++
                persist()
                if (game.isOver) onGameOver() else scheduleBackground()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (version == token) {
                    thinking = false
                    engineError = e.message ?: "引擎出错"
                }
            }
        }
    }

    private fun onGameOver() {
        thinking = false
        hint = null
        hintLoading = false
        analyzingPly = null
        selectedSquare = null
        legalTargets = emptyList()
        evalRed = terminalEval()
        persist()
        scheduleBackground()
    }

    private fun terminalEval(): Int? = when {
        game.result.winner == Side.RED -> Coach.MATE_SCORE
        game.result.winner == Side.BLACK -> -Coach.MATE_SCORE
        game.result.termination == Termination.REPETITION ||
            game.result.termination == Termination.MOVE_LIMIT ||
            game.result.termination == Termination.LONG_CHECK -> 0

        else -> evalRed
    }

    private fun scheduleBackground() {
        if (!started) return
        backgroundJob?.cancel()
        val token = version
        backgroundJob = scope.launch {
            try {
                val missing = (1..game.records.size).filter { !annotations.containsKey(it) }.sortedDescending()
                for (ply in missing) {
                    if (version != token) return@launch
                    analyzingPly = ply
                    val annotation = app.coach.annotate(game, ply)
                    if (version != token) return@launch
                    if (annotation != null) annotations[ply] = annotation
                }
                analyzingPly = null
                if (version != token) return@launch
                if (!game.isOver) {
                    val outcome = app.coach.analyzeCached(game.positionCommand())
                    if (version == token) evalRed = Coach.redEval(outcome, game.sideToMove)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (version == token) analyzingPly = null
            }
        }
    }

    /** (Re)starts background analysis; used by the review screen. */
    fun ensureAnnotations() {
        if (!started) return
        if (backgroundJob?.isActive == true) return
        scheduleBackground()
    }

    fun requestHint() {
        if (!started || game.isOver || thinking || game.sideToMove != playerSide) return
        if (hintLoading) return
        hintJob?.cancel()
        backgroundJob?.cancel(); backgroundJob = null
        analyzingPly = null
        val token = version
        hint = null
        hintLoading = true
        hintJob = scope.launch {
            try {
                val h = app.coach.hint(game)
                if (version == token) {
                    hintLoading = false
                    hint = h
                    if (h == null) engineError = "引擎没有给出建议"
                    scheduleBackground()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (version == token) {
                    hintLoading = false
                    engineError = e.message ?: "分析失败"
                }
            }
        }
    }

    fun undo() {
        if (!started) return
        robotJob?.cancel(); robotJob = null
        hintJob?.cancel(); hintJob = null
        backgroundJob?.cancel(); backgroundJob = null
        thinking = false
        hint = null
        hintLoading = false
        analyzingPly = null
        if (!game.canUndo()) {
            if (game.isOver) {
                // Undo of a resignation is not possible; nothing to do.
            }
            return
        }
        version++
        val remove = if (game.sideToMove == playerSide) 2 else 1
        repeat(remove) {
            if (game.canUndo()) game.undo()
        }
        revision++
        val plies = game.ply
        annotations.keys.filter { it > plies }.forEach { annotations.remove(it) }
        selectedSquare = null
        legalTargets = emptyList()
        engineError = null
        evalRed = if (game.isOver) terminalEval() else null
        persist()
        if (game.isOver) {
            scheduleBackground()
        } else if (game.sideToMove != playerSide) {
            robotTurn()
        } else {
            scheduleBackground()
        }
    }

    fun resign() {
        if (!started || game.isOver) return
        version++
        robotJob?.cancel(); robotJob = null
        hintJob?.cancel(); hintJob = null
        backgroundJob?.cancel(); backgroundJob = null
        thinking = false
        hint = null
        hintLoading = false
        analyzingPly = null
        selectedSquare = null
        legalTargets = emptyList()
        game.resign(playerSide)
        revision++
        onGameOver()
    }

    fun retryAfterEngineError() {
        engineError = null
        if (!started || game.isOver) return
        if (game.sideToMove != playerSide) robotTurn() else scheduleBackground()
    }

    fun clearEngineError() {
        engineError = null
    }

    /** Which side won, if the game is over. */
    fun winnerResult(): GameResult = game.result
}
