package com.yixiang.xiangqi.core

/** One played move plus everything the UI and the coach need to explain it. */
data class MoveRecord(
    val move: Move,
    val uci: String,
    val notation: String,
    val piece: Piece,
    val captured: Piece?,
    val check: Boolean,
    val mate: Boolean,
    val stalemate: Boolean,
    val fenBefore: String,
)

enum class Termination { NONE, CHECKMATE, STALEMATE, RESIGN, REPETITION, MOVE_LIMIT, LONG_CHECK }

data class GameResult(val winner: Side?, val termination: Termination) {
    val isOver: Boolean get() = termination != Termination.NONE
}

/**
 * A game from the standard starting position. Validates moves, keeps move history
 * for undo and applies the common draw rules: threefold repetition, the 120-ply
 * no-capture rule and long-check loss (simplified). Niche perpetual-chase rulings
 * are deliberately approximated, like most online platforms.
 */
class Game(private val startFen: String = START_FEN) {
    var position: Position = Position.fromFen(startFen)
        private set

    val records: MutableList<MoveRecord> = ArrayList()

    var result: GameResult = GameResult(null, Termination.NONE)
        private set

    private val positionCounts = HashMap<String, Int>()
    private val positionOccurrences = HashMap<String, MutableList<Int>>()

    init {
        val key = position.positionKey()
        positionCounts[key] = 1
        positionOccurrences[key] = mutableListOf(0)
    }

    val isOver: Boolean get() = result.isOver
    val sideToMove: Side get() = position.sideToMove
    val ply: Int get() = records.size

    fun legalMoves(): List<Move> = position.legalMoves()

    fun reset() {
        position = Position.fromFen(startFen)
        records.clear()
        result = GameResult(null, Termination.NONE)
        positionCounts.clear()
        positionOccurrences.clear()
        val key = position.positionKey()
        positionCounts[key] = 1
        positionOccurrences[key] = mutableListOf(0)
    }

    /** Loads a position and its move list (used when restoring a saved game). */
    fun restore(moves: List<String>) {
        reset()
        for (text in moves) {
            val move = Uci.parse(text) ?: break
            if (makeMove(move) == null) break
            if (isOver) break
        }
    }

    /** UCI game history for `position startpos moves ...`. */
    fun movesText(upTo: Int = records.size): String =
        records.take(upTo.coerceIn(0, records.size)).joinToString(" ") { it.uci }

    fun positionCommand(upTo: Int = records.size): String {
        val text = movesText(upTo)
        return if (text.isEmpty()) "position startpos" else "position startpos moves $text"
    }

    fun positionAt(plyIndex: Int): Position {
        val clamped = plyIndex.coerceIn(0, records.size)
        if (clamped == records.size) return position
        return Position.fromFen(records[clamped].fenBefore)
    }

    fun makeMove(move: Move): MoveRecord? {
        if (isOver) return null
        val piece = position.pieceAt(move.from) ?: return null
        if (piece.side != position.sideToMove) return null
        // Validate against the legal move list (cheap enough for human and engine moves).
        if (position.legalMoves().none { it.from == move.from && it.to == move.to }) return null

        val fenBefore = position.toFen()
        val notation = Notation.of(position, move)
        val captured = position.makeMove(move)
        val check = position.inCheck(position.sideToMove)
        val replies = position.legalMoves()
        val mate = check && replies.isEmpty()
        val stalemate = !check && replies.isEmpty()

        val record = MoveRecord(
            move = move,
            uci = Uci.format(move),
            notation = notation,
            piece = piece,
            captured = captured,
            check = check,
            mate = mate,
            stalemate = stalemate,
            fenBefore = fenBefore,
        )
        records.add(record)

        val key = position.positionKey()
        val count = (positionCounts[key] ?: 0) + 1
        positionCounts[key] = count
        positionOccurrences.getOrPut(key) { ArrayList() }.add(records.size)

        result = when {
            replies.isEmpty() -> GameResult(
                winner = position.sideToMove.other(),
                termination = if (check) Termination.CHECKMATE else Termination.STALEMATE,
            )

            position.halfmoveClock >= 120 -> GameResult(null, Termination.MOVE_LIMIT)
            count >= 3 -> repetitionResult(key)
            else -> GameResult(null, Termination.NONE)
        }
        return record
    }

    private fun repetitionResult(key: String): GameResult {
        val occurrences = positionOccurrences[key] ?: return GameResult(null, Termination.REPETITION)
        if (occurrences.size < 3) return GameResult(null, Termination.REPETITION)
        val start = occurrences[occurrences.size - 2]
        val end = occurrences[occurrences.size - 1]
        // Moves in the cycle are records[start .. end-1]; side X's move number i-1 is records[i-1].
        var redAllCheck = true
        var blackAllCheck = true
        var redMoves = 0
        var blackMoves = 0
        for (i in (start + 1)..end) {
            val rec = records[i - 1]
            if (rec.piece.side == Side.RED) {
                redMoves++
                if (!rec.check) redAllCheck = false
            } else {
                blackMoves++
                if (!rec.check) blackAllCheck = false
            }
        }
        return when {
            redMoves > 0 && redAllCheck && !(blackMoves > 0 && blackAllCheck) ->
                GameResult(Side.BLACK, Termination.LONG_CHECK)

            blackMoves > 0 && blackAllCheck && !(redMoves > 0 && redAllCheck) ->
                GameResult(Side.RED, Termination.LONG_CHECK)

            else -> GameResult(null, Termination.REPETITION)
        }
    }

    fun canUndo(): Boolean = records.isNotEmpty()

    /** Undoes the last move. Any terminal result is re-opened. */
    fun undo(): MoveRecord? {
        if (records.isEmpty()) return null
        val rec = records.removeAt(records.size - 1)
        val keyAfter = position.positionKey()
        val count = (positionCounts[keyAfter] ?: 1) - 1
        if (count <= 0) positionCounts.remove(keyAfter) else positionCounts[keyAfter] = count
        positionOccurrences[keyAfter]?.let {
            if (it.isNotEmpty()) it.removeAt(it.size - 1)
            if (it.isEmpty()) positionOccurrences.remove(keyAfter)
        }
        position = Position.fromFen(rec.fenBefore)
        result = GameResult(null, Termination.NONE)
        return rec
    }

    fun resign(side: Side) {
        if (isOver) return
        result = GameResult(side.other(), Termination.RESIGN)
    }

    /** Number of identical positions seen so far (for tests / diagnostics). */
    fun repetitionCount(): Int = (positionCounts[position.positionKey()] ?: 1)

    fun lastRecord(): MoveRecord? = records.lastOrNull()
}
