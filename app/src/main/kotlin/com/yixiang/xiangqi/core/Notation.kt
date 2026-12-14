package com.yixiang.xiangqi.core

import kotlin.math.abs

/** UCI/ICCS move text, the wire format understood by Pikafish. */
object Uci {
    fun format(move: Move): String = Sq.uci(move.from) + Sq.uci(move.to)

    fun parse(text: String): Move? {
        if (text.length < 4) return null
        val fromFile = text[0] - 'a'
        val fromRank = text[1] - '0'
        val toFile = text[2] - 'a'
        val toRank = text[3] - '0'
        if (!Sq.onBoard(fromFile, fromRank) || !Sq.onBoard(toFile, toRank)) return null
        return Move(Sq.of(fromFile, fromRank), Sq.of(toFile, toRank))
    }
}

/**
 * Traditional Chinese move notation: Red counts files from its right (1..9),
 * Black counts from its left (1..9). Examples: 炮二平五, 马8进7, 前车进三.
 */
object Notation {
    private val CN = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")

    fun fileLabel(side: Side, file: Int): String =
        if (side == Side.RED) CN[9 - file] else (file + 1).toString()

    fun numberLabel(side: Side, n: Int): String =
        if (side == Side.RED) CN[n.coerceIn(0, 9)] else n.toString()

    fun of(position: Position, move: Move): String {
        val piece = position.pieceAt(move.from) ?: return "??"
        val side = piece.side
        val fromFile = Sq.file(move.from)
        val fromRank = Sq.rank(move.from)
        val toFile = Sq.file(move.to)
        val toRank = Sq.rank(move.to)

        // All same-type friendly pieces on the same file.
        val sameFile = ArrayList<Int>(4)
        for (rank in 0..9) {
            val sq = Sq.of(fromFile, rank)
            val p = position.pieceAt(sq)
            if (p != null && p.side == side && p.type == piece.type) sameFile.add(sq)
        }

        val body = if (sameFile.size >= 2) {
            val ordered = if (side == Side.RED) sameFile.sortedByDescending { Sq.rank(it) } else sameFile.sortedBy { Sq.rank(it) }
            val index = ordered.indexOf(move.from)
            val prefix = when {
                ordered.size == 2 -> if (index == 0) "前" else "后"
                index == 0 -> "前"
                index == ordered.size - 1 -> "后"
                else -> "中"
            }
            prefix + piece.displayName
        } else {
            piece.displayName + fileLabel(side, fromFile)
        }

        val direction = when {
            fromRank == toRank -> "平"
            (side == Side.RED && toRank > fromRank) || (side == Side.BLACK && toRank < fromRank) -> "进"
            else -> "退"
        }

        val target = when {
            direction == "平" -> fileLabel(side, toFile)
            piece.type == PieceType.HORSE ||
                piece.type == PieceType.ELEPHANT ||
                piece.type == PieceType.ADVISOR -> fileLabel(side, toFile)

            else -> numberLabel(side, abs(toRank - fromRank))
        }
        return body + direction + target
    }

    /** Converts an engine principal variation (UCI moves) to notation from [position]. */
    fun pv(position: Position, moves: List<String>, maxPlies: Int = 8): List<String> {
        val pos = position.copy()
        val result = ArrayList<String>(maxPlies)
        for (text in moves) {
            if (result.size >= maxPlies) break
            val move = Uci.parse(text) ?: break
            val piece = pos.pieceAt(move.from) ?: break
            if (piece.side != pos.sideToMove) break
            result.add(of(pos, move))
            pos.makeMove(move)
        }
        return result
    }
}
