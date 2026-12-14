package com.yixiang.xiangqi.core

/**
 * A complete xiangqi position (board, side to move and move clocks) with full
 * legal move generation. The search itself runs in Pikafish; this rule engine is
 * used for the board UI, move validation, notation and game termination.
 */
class Position(
    val board: Array<Piece?>,
    var sideToMove: Side,
    var halfmoveClock: Int = 0,
    var fullmoveNumber: Int = 1,
) {
    init {
        require(board.size == Sq.COUNT) { "board must hold 90 squares" }
    }

    fun copy(): Position = Position(board.copyOf(), sideToMove, halfmoveClock, fullmoveNumber)

    fun pieceAt(sq: Int): Piece? = board[sq]

    fun kingSquare(side: Side): Int {
        for (sq in 0 until Sq.COUNT) {
            val p = board[sq]
            if (p != null && p.type == PieceType.KING && p.side == side) return sq
        }
        return -1
    }

    // ------------------------------------------------------------------ FEN

    fun toFen(): String = buildString {
        for (rank in 9 downTo 0) {
            var empty = 0
            for (file in 0..8) {
                val p = board[Sq.of(file, rank)]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(p.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
        append(' ')
        append(sideToMove.fenChar)
        append(" - - ")
        append(halfmoveClock)
        append(' ')
        append(fullmoveNumber)
    }

    // --------------------------------------------------------------- attacks

    /**
     * True when [bySide] attacks [target] with a pseudo-legal move, including the
     * flying-general rule (a general attacks the opposing general along an open file).
     */
    fun isAttacked(target: Int, bySide: Side): Boolean {
        if (target !in 0 until Sq.COUNT) return false
        val tf = Sq.file(target)
        val tr = Sq.rank(target)
        val enemy = bySide

        // Rooks and kings (adjacent orthogonal) along the four rays, plus cannons.
        for (k in 0 until 4) {
            val df = ORTH_DF[k]
            val dr = ORTH_DR[k]
            var f = tf + df
            var r = tr + dr
            var first = -1
            while (Sq.onBoard(f, r)) {
                val sq = Sq.of(f, r)
                val p = board[sq]
                if (p != null) {
                    if (first < 0) {
                        first = sq
                        if (p.side == enemy) {
                            if (p.type == PieceType.ROOK) return true
                            if (p.type == PieceType.KING && (f - tf == df && r - tr == dr)) return true
                        }
                    }
                    break
                }
                f += df
                r += dr
            }
            // Cannon: walk past the first piece to find the screen, then the next piece must be an enemy cannon.
            if (first >= 0) {
                f = Sq.file(first) + df
                r = Sq.rank(first) + dr
                while (Sq.onBoard(f, r)) {
                    val sq = Sq.of(f, r)
                    val p = board[sq]
                    if (p != null) {
                        if (p.side == enemy && p.type == PieceType.CANNON) return true
                        break
                    }
                    f += df
                    r += dr
                }
            }
        }

        // Flying general: an enemy king on the same file with no piece in between.
        if (board[target]?.type == PieceType.KING && board[target]?.side != bySide) {
            val enemyKing = kingSquare(bySide)
            if (enemyKing >= 0 && Sq.file(enemyKing) == tf) {
                val top = maxOf(tr, Sq.rank(enemyKing))
                val bottom = minOf(tr, Sq.rank(enemyKing))
                var clear = true
                for (r in (bottom + 1) until top) {
                    if (board[Sq.of(tf, r)] != null) {
                        clear = false
                        break
                    }
                }
                if (clear) return true
            }
        }

        // Horses.
        for (k in 0 until 8) {
            val df = HORSE_DF[k]
            val dr = HORSE_DR[k]
            val f = tf - df
            val r = tr - dr
            if (!Sq.onBoard(f, r)) continue
            val p = board[Sq.of(f, r)]
            if (p == null || p.side != enemy || p.type != PieceType.HORSE) continue
            // Leg square relative to the horse: one step in the direction of the long leg.
            val legFile = f + if (df == 2) 1 else if (df == -2) -1 else 0
            val legRank = r + if (dr == 2) 1 else if (dr == -2) -1 else 0
            if (board[Sq.of(legFile, legRank)] == null) return true
        }

        // Pawns.
        val pawnDir = if (enemy == Side.RED) -1 else 1 // where an enemy pawn would come from
        run {
            val f = tf
            val r = tr + pawnDir
            if (Sq.onBoard(f, r)) {
                val p = board[Sq.of(f, r)]
                if (p != null && p.side == enemy && p.type == PieceType.PAWN) return true
            }
        }
        run {
            // Pawn that has crossed the river can attack sideways.
            val crossed = if (enemy == Side.RED) tr >= 5 else tr <= 4
            if (crossed) {
                for (df in intArrayOf(-1, 1)) {
                    val f = tf + df
                    if (!Sq.onBoard(f, tr)) continue
                    val p = board[Sq.of(f, tr)]
                    if (p != null && p.side == enemy && p.type == PieceType.PAWN) return true
                }
            }
        }

        // Advisors and elephants can never reach a general's square, so they are skipped.
        return false
    }

    fun inCheck(side: Side): Boolean {
        val king = kingSquare(side)
        return king < 0 || isAttacked(king, side.other())
    }

    // ------------------------------------------------------------ move gen

    fun pseudoMoves(side: Side = sideToMove): List<Move> {
        val moves = ArrayList<Move>(60)
        for (sq in 0 until Sq.COUNT) {
            val p = board[sq] ?: continue
            if (p.side != side) continue
            val f = Sq.file(sq)
            val r = Sq.rank(sq)
            when (p.type) {
                PieceType.ROOK -> {
                    for (k in 0 until 4) {
                        var nf = f + ORTH_DF[k]
                        var nr = r + ORTH_DR[k]
                        while (Sq.onBoard(nf, nr)) {
                            val t = Sq.of(nf, nr)
                            val q = board[t]
                            if (q == null) {
                                moves.add(Move(sq, t))
                            } else {
                                if (q.side != side) moves.add(Move(sq, t))
                                break
                            }
                            nf += ORTH_DF[k]
                            nr += ORTH_DR[k]
                        }
                    }
                }

                PieceType.CANNON -> {
                    for (k in 0 until 4) {
                        var nf = f + ORTH_DF[k]
                        var nr = r + ORTH_DR[k]
                        var jumped = false
                        while (Sq.onBoard(nf, nr)) {
                            val t = Sq.of(nf, nr)
                            val q = board[t]
                            if (!jumped) {
                                if (q == null) moves.add(Move(sq, t)) else jumped = true
                            } else if (q != null) {
                                if (q.side != side) moves.add(Move(sq, t))
                                break
                            }
                            nf += ORTH_DF[k]
                            nr += ORTH_DR[k]
                        }
                    }
                }

                PieceType.HORSE -> {
                    for (k in 0 until 8) {
                        val nf = f + HORSE_DF[k]
                        val nr = r + HORSE_DR[k]
                        if (!Sq.onBoard(nf, nr)) continue
                        val df = HORSE_DF[k]
                        val dr = HORSE_DR[k]
                        val legFile = f + if (df == 2) 1 else if (df == -2) -1 else 0
                        val legRank = r + if (dr == 2) 1 else if (dr == -2) -1 else 0
                        if (board[Sq.of(legFile, legRank)] != null) continue
                        val q = board[Sq.of(nf, nr)]
                        if (q == null || q.side != side) moves.add(Move(sq, Sq.of(nf, nr)))
                    }
                }

                PieceType.ELEPHANT -> {
                    for (k in 0 until 4) {
                        val df = DIAG_DF[k] * 2
                        val dr = DIAG_DR[k] * 2
                        val nf = f + df
                        val nr = r + dr
                        if (!Sq.onBoard(nf, nr)) continue
                        if (board[Sq.of(f + DIAG_DF[k], r + DIAG_DR[k])] != null) continue
                        if (side == Side.RED && nr > 4) continue
                        if (side == Side.BLACK && nr < 5) continue
                        val q = board[Sq.of(nf, nr)]
                        if (q == null || q.side != side) moves.add(Move(sq, Sq.of(nf, nr)))
                    }
                }

                PieceType.ADVISOR -> {
                    for (k in 0 until 4) {
                        val nf = f + DIAG_DF[k]
                        val nr = r + DIAG_DR[k]
                        if (!Sq.inPalace(side, nf, nr)) continue
                        val q = board[Sq.of(nf, nr)]
                        if (q == null || q.side != side) moves.add(Move(sq, Sq.of(nf, nr)))
                    }
                }

                PieceType.KING -> {
                    for (k in 0 until 4) {
                        val nf = f + ORTH_DF[k]
                        val nr = r + ORTH_DR[k]
                        if (!Sq.inPalace(side, nf, nr)) continue
                        val q = board[Sq.of(nf, nr)]
                        if (q == null || q.side != side) moves.add(Move(sq, Sq.of(nf, nr)))
                    }
                    // Flying general capture: only along the file towards the opposing palace.
                    val dir = if (side == Side.RED) 1 else -1
                    var nr = r + dir
                    while (nr in 0..9) {
                        val q = board[Sq.of(f, nr)]
                        if (q != null) {
                            if (q.side != side && q.type == PieceType.KING) moves.add(Move(sq, Sq.of(f, nr)))
                            break
                        }
                        nr += dir
                    }
                }

                PieceType.PAWN -> {
                    val forward = if (side == Side.RED) 1 else -1
                    val nr = r + forward
                    if (nr in 0..9) {
                        val q = board[Sq.of(f, nr)]
                        if (q == null || q.side != side) moves.add(Move(sq, Sq.of(f, nr)))
                    }
                    val crossed = if (side == Side.RED) r >= 5 else r <= 4
                    if (crossed) {
                        for (df in intArrayOf(-1, 1)) {
                            val nf = f + df
                            if (nf !in 0..8) continue
                            val q = board[Sq.of(nf, r)]
                            if (q == null || q.side != side) moves.add(Move(sq, Sq.of(nf, r)))
                        }
                    }
                }
            }
        }
        return moves
    }

    fun legalMoves(side: Side = sideToMove): List<Move> {
        val result = ArrayList<Move>(48)
        for (m in pseudoMoves(side)) {
            val moving = board[m.from] ?: continue
            val captured = board[m.to]
            if (captured != null && captured.type == PieceType.KING) continue
            board[m.to] = moving
            board[m.from] = null
            val ok = !inCheck(side)
            board[m.from] = moving
            board[m.to] = captured
            if (ok) result.add(m)
        }
        return result
    }

    fun isLegal(move: Move, side: Side = sideToMove): Boolean {
        val p = board[move.from] ?: return false
        if (p.side != side) return false
        return legalMoves(side).contains(move)
    }

    /**
     * Applies a (presumably legal) move, updates the move clocks and switches the side
     * to move. Returns the captured piece.
     */
    fun makeMove(move: Move): Piece? {
        val moving = board[move.from] ?: error("no piece on ${Sq.uci(move.from)}")
        val captured = board[move.to]
        board[move.to] = moving
        board[move.from] = null
        if (captured != null || moving.type == PieceType.PAWN) halfmoveClock = 0 else halfmoveClock++
        if (sideToMove == Side.BLACK) fullmoveNumber++
        sideToMove = sideToMove.other()
        return captured
    }

    /** Reverts [makeMove]. */
    fun unapplyMove(move: Move, captured: Piece?, prevHalfmove: Int, prevFullmove: Int, prevSide: Side) {
        val moving = board[move.to] ?: error("no piece to restore on ${Sq.uci(move.to)}")
        board[move.from] = moving
        board[move.to] = captured
        halfmoveClock = prevHalfmove
        fullmoveNumber = prevFullmove
        sideToMove = prevSide
    }

    /** Key identifying repetitions: board plus side to move. */
    fun positionKey(): String = buildString(91) {
        for (sq in 0 until Sq.COUNT) append(board[sq]?.fenChar ?: '.')
        append(' ')
        append(sideToMove.fenChar)
    }

    companion object {
        private val ORTH_DF = intArrayOf(1, -1, 0, 0)
        private val ORTH_DR = intArrayOf(0, 0, 1, -1)
        private val DIAG_DF = intArrayOf(1, 1, -1, -1)
        private val DIAG_DR = intArrayOf(1, -1, 1, -1)

        // Horse deltas: (df, dr) with |df|=2 => leg is one file step, otherwise one rank step.
        private val HORSE_DF = intArrayOf(1, 2, 2, 1, -1, -2, -2, -1)
        private val HORSE_DR = intArrayOf(2, 1, -1, -2, -2, -1, 1, 2)

        fun start(): Position = fromFen(START_FEN)

        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 2) { "invalid fen: $fen" }
            val board = arrayOfNulls<Piece>(Sq.COUNT)
            val rows = parts[0].split('/')
            require(rows.size == 10) { "invalid fen rows: $fen" }
            for (row in 0 until 10) {
                val rank = 9 - row
                var file = 0
                for (ch in rows[row]) {
                    if (ch.isDigit()) {
                        file += ch.digitToInt()
                    } else {
                        require(file < 9) { "invalid fen row: ${rows[row]}" }
                        val side = if (ch.isUpperCase()) Side.RED else Side.BLACK
                        val type = when (ch.lowercaseChar()) {
                            'k' -> PieceType.KING
                            'a' -> PieceType.ADVISOR
                            'b' -> PieceType.ELEPHANT
                            'n' -> PieceType.HORSE
                            'r' -> PieceType.ROOK
                            'c' -> PieceType.CANNON
                            'p' -> PieceType.PAWN
                            else -> error("invalid piece '$ch' in fen")
                        }
                        board[Sq.of(file, rank)] = Piece(side, type)
                        file++
                    }
                }
                require(file == 9) { "invalid fen row width: ${rows[row]}" }
            }
            val side = when (parts[1].lowercase()) {
                "w", "r" -> Side.RED
                "b" -> Side.BLACK
                else -> error("invalid side in fen: ${parts[1]}")
            }
            val half = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val full = parts.getOrNull(5)?.toIntOrNull() ?: 1
            return Position(board, side, half.coerceIn(0, 120), full)
        }
    }
}
