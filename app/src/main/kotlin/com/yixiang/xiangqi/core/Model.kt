package com.yixiang.xiangqi.core

/**
 * Core xiangqi model. Coordinates follow the UCI/ICCS convention used by Pikafish:
 * squares are (file 0..8 = a..i, rank 0..9) where rank 0 is Red's home rank and
 * square = rank * 9 + file.
 */

enum class Side(val fenChar: Char) {
    RED('w'),
    BLACK('b');

    val isRed: Boolean get() = this == RED
    fun other(): Side = if (this == RED) BLACK else RED
}

enum class PieceType(val letter: Char, val redName: String, val blackName: String) {
    KING('k', "帅", "将"),
    ADVISOR('a', "仕", "士"),
    ELEPHANT('b', "相", "象"),
    HORSE('n', "马", "马"),
    ROOK('r', "车", "车"),
    CANNON('c', "炮", "炮"),
    PAWN('p', "兵", "卒");

    val value: Int
        get() = when (this) {
            ROOK -> 900
            CANNON -> 450
            HORSE -> 400
            ELEPHANT -> 200
            ADVISOR -> 200
            PAWN -> 100
            KING -> 100000
        }
}

data class Piece(val side: Side, val type: PieceType) {
    val fenChar: Char get() = if (side == Side.RED) type.letter.uppercaseChar() else type.letter
    val displayName: String get() = if (side == Side.RED) type.redName else type.blackName
}

/** A move between two square indices. */
data class Move(val from: Int, val to: Int)

object Sq {
    const val FILE_COUNT = 9
    const val RANK_COUNT = 10
    const val COUNT = 90

    fun of(file: Int, rank: Int): Int = rank * FILE_COUNT + file
    fun file(sq: Int): Int = sq % FILE_COUNT
    fun rank(sq: Int): Int = sq / FILE_COUNT
    fun onBoard(file: Int, rank: Int): Boolean = file in 0 until FILE_COUNT && rank in 0 until RANK_COUNT

    /** UCI text for a square, e.g. h2. */
    fun uci(sq: Int): String = buildString {
        append(('a'.code + file(sq)).toChar())
        append(('0'.code + rank(sq)).toChar())
    }

    fun inPalace(side: Side, file: Int, rank: Int): Boolean {
        if (file !in 3..5) return false
        return if (side == Side.RED) rank in 0..2 else rank in 7..9
    }
}

/** The nine starting-position FEN is shared with Pikafish. */
const val START_FEN = "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w - - 0 1"
