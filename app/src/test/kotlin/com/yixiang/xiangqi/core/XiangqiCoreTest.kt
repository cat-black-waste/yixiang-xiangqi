package com.yixiang.xiangqi.core

import com.yixiang.xiangqi.engine.PvLine
import com.yixiang.xiangqi.engine.ScoreKind
import com.yixiang.xiangqi.engine.SearchOutcome
import com.yixiang.xiangqi.engine.UciParser
import com.yixiang.xiangqi.engine.UciScore
import com.yixiang.xiangqi.game.LevelPolicy
import com.yixiang.xiangqi.game.Levels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class XiangqiCoreTest {

    private fun perft(position: Position, depth: Int): Long {
        if (depth == 0) return 1
        var nodes = 0L
        for (move in position.legalMoves()) {
            val prevHalf = position.halfmoveClock
            val prevFull = position.fullmoveNumber
            val prevSide = position.sideToMove
            val captured = position.makeMove(move)
            nodes += perft(position, depth - 1)
            position.unapplyMove(move, captured, prevHalf, prevFull, prevSide)
        }
        return nodes
    }

    @Test
    fun startPositionMatchesPikafishPerft() {
        // Reference values from Pikafish 2026-09-06 `go perft` on the start position.
        assertEquals(44L, perft(Position.start(), 1))
        assertEquals(1920L, perft(Position.start(), 2))
        assertEquals(79666L, perft(Position.start(), 3))
    }

    @Test
    fun fenRoundTrip() {
        val pos = Position.start()
        assertEquals(START_FEN, pos.toFen())
        val parsed = Position.fromFen(START_FEN)
        assertEquals(pos.positionKey(), parsed.positionKey())
        assertEquals(44, parsed.legalMoves().size)
    }

    @Test
    fun notationMatchesTraditionalNames() {
        val start = Position.start()
        assertEquals("炮二平五", Notation.of(start, Uci.parse("h2e2")!!))
        assertEquals("马8进7", Notation.of(start, Uci.parse("h9g7")!!))
        assertEquals("马八进七", Notation.of(start, Uci.parse("b0c2")!!))
    }

    @Test
    fun duplicatedRooksUseFrontAndBack() {
        val pos = Position.fromFen("4k4/9/R8/9/9/9/9/9/9/R2K5 w - - 0 1")
        val front = Move(Sq.of(0, 7), Sq.of(0, 8))
        val back = Move(Sq.of(0, 0), Sq.of(0, 1))
        assertEquals("前车进一", Notation.of(pos, front))
        assertEquals("后车进一", Notation.of(pos, back))
    }

    @Test
    fun checkAndFlyingGeneralAreDetected() {
        val check = Position.fromFen("3k5/9/9/9/9/9/9/9/9/3RK4 w - - 0 1")
        assertTrue(check.inCheck(Side.BLACK))
        assertFalse(check.inCheck(Side.RED))

        val facing = Position.fromFen("4k4/9/9/9/9/9/9/9/9/4K4 w - - 0 1")
        assertTrue(facing.inCheck(Side.RED))
        assertTrue(facing.inCheck(Side.BLACK))
    }

    @Test
    fun threefoldRepetitionIsDraw() {
        val game = Game()
        game.restore(listOf("h2e2", "h9g7", "e2h2", "g7h9", "h2e2", "h9g7", "e2h2", "g7h9"))
        assertEquals(Termination.REPETITION, game.result.termination)
        assertNull(game.result.winner)
        assertEquals(8, game.ply)
    }

    @Test
    fun halfmoveClockAdvancesOnQuietMoves() {
        val pos = Position.fromFen("4k4/9/9/9/9/9/9/9/9/R2K5 w - - 119 1")
        assertTrue(pos.legalMoves().any { Uci.format(it) == "a0a1" })
        pos.makeMove(Move(Sq.of(0, 0), Sq.of(0, 1)))
        assertEquals(120, pos.halfmoveClock)
    }

    @Test
    fun sixtyMoveRuleDraws() {
        val game = Game("4k4/9/9/9/9/9/9/9/9/R2K5 w - - 119 1")
        val record = game.makeMove(Move(Sq.of(0, 0), Sq.of(0, 1)))
        assertNotNull(record)
        assertEquals(1, game.ply)
        assertEquals(Termination.MOVE_LIMIT, game.result.termination)
        assertNull(game.result.winner)
    }

    @Test
    fun illegalMoveIsRejectedAndUndoRestoresStart() {
        val game = Game()
        assertNull(game.makeMove(Uci.parse("a3a2")!!)) // pawns cannot move backwards
        assertNotNull(game.makeMove(Uci.parse("h2e2")!!))
        assertNull(game.makeMove(Uci.parse("h2e2")!!)) // cannon has already left h2
        assertNotNull(game.makeMove(Uci.parse("h9g7")!!))
        assertEquals(2, game.ply)
        game.undo()
        game.undo()
        assertEquals(0, game.ply)
        assertEquals(START_FEN, game.position.toFen())
        assertFalse(game.isOver)
    }

    @Test
    fun resignationEndsGame() {
        val game = Game()
        game.makeMove(Uci.parse("h2e2")!!)
        game.resign(Side.RED)
        assertEquals(Side.BLACK, game.result.winner)
        assertEquals(Termination.RESIGN, game.result.termination)
    }

    @Test
    fun uciRoundTrip() {
        assertEquals("h2e2", Uci.format(Uci.parse("h2e2")!!))
        assertEquals(Move(Sq.of(7, 2), Sq.of(4, 2)), Uci.parse("h2e2"))
        assertNull(Uci.parse("z9z9"))
    }
}

class UciParserTest {
    @Test
    fun parsesCentipawnScoreWithWdlAndPv() {
        val info = UciParser.parseInfo(
            "info depth 14 seldepth 24 multipv 2 score cp -32 wdl 500 300 200 nodes 76825 nps 124715 hashfull 19 tbhits 0 time 616 pv b2e2 b9c7",
        )
        assertNotNull(info)
        assertEquals(14, info!!.depth)
        assertEquals(2, info.multipv)
        assertEquals(UciScore(ScoreKind.CP, -32, listOf(500, 300, 200)), info.score)
        assertEquals(listOf("b2e2", "b9c7"), info.pv)
        assertEquals(76825L, info.nodes)
        assertEquals(616L, info.timeMs)
    }

    @Test
    fun parsesMateScoreAndBounds() {
        val mate = UciParser.parseInfo("info depth 8 score mate -3 lowerbound nodes 10 nps 10 time 10 pv a0a1")
        assertEquals(UciScore(ScoreKind.MATE, -3, null), mate!!.score)
        assertTrue(UciScore(ScoreKind.MATE, 3).toCp() > UciScore(ScoreKind.CP, 20000).toCp())
        assertTrue(UciScore(ScoreKind.MATE, -3).toCp() < UciScore(ScoreKind.CP, -20000).toCp())
    }

    @Test
    fun parsesBestMove() {
        assertEquals("h7e7" to "h0g2", UciParser.parseBestMove("bestmove h7e7 ponder h0g2"))
        assertEquals(null to null, UciParser.parseBestMove("bestmove (none)"))
        assertNull(UciParser.parseBestMove("info depth 1"))
    }
}

class LevelPolicyTest {
    private val legal = listOf("h7e7", "h9g7", "a9a8")
    private val outcome = SearchOutcome(
        bestMove = "h7e7",
        ponder = null,
        lines = listOf(
            PvLine(multipv = 1, depth = 10, score = UciScore(ScoreKind.CP, 30), pv = listOf("h7e7")),
            PvLine(multipv = 2, depth = 10, score = UciScore(ScoreKind.CP, 10), pv = listOf("h9g7")),
            PvLine(multipv = 3, depth = 10, score = UciScore(ScoreKind.CP, -200), pv = listOf("a9a8")),
        ),
    )

    @Test
    fun levelTenAlwaysPlaysBestMove() {
        val spec = Levels.of(10)
        repeat(100) {
            assertEquals("h7e7", LevelPolicy.choose(spec, outcome, legal, Random(it)))
        }
    }

    @Test
    fun zeroTemperaturePlaysBestMultiPvMove() {
        val spec = Levels.of(7).copy(temperature = 0.0, randomProbability = 0.0)
        assertEquals("h7e7", LevelPolicy.choose(spec, outcome, legal, Random(1)))
    }

    @Test
    fun randomNovicePicksALegalMove() {
        val spec = Levels.of(1).copy(randomProbability = 1.0, temperature = 0.0, multiPv = 4)
        repeat(100) {
            val pick = LevelPolicy.choose(spec, outcome, legal, Random(it))
            assertTrue(legal.contains(pick))
        }
    }

    @Test
    fun softmaxStillPrefersTheBestMove() {
        val spec = Levels.of(2).copy(temperature = 20.0, randomProbability = 0.0)
        val rng = Random(1234)
        var best = 0
        repeat(500) {
            if (LevelPolicy.choose(spec, outcome, legal, rng) == "h7e7") best++
        }
        assertTrue(best > 250)
    }

    @Test
    fun missingBestMoveReturnsNull() {
        assertNull(LevelPolicy.choose(Levels.of(5), outcome.copy(bestMove = null), legal, Random(0)))
    }
}
