package com.yixiang.xiangqi.game

import com.yixiang.xiangqi.engine.SearchOutcome
import kotlin.random.Random
import kotlin.math.exp

/**
 * The ten robot levels. Pikafish 2026-09-06 no longer exposes Skill Level / UCI_Elo, so
 * strength is shaped here instead: each level has its own search budget (depth + time),
 * MultiPV width, a temperature for choosing among engine-approved moves and, at the
 * lowest levels, a chance of a random legal move. Level 10 plays the engine's best move
 * with the full budget.
 */
data class LevelSpec(
    val level: Int,
    val name: String,
    val tagline: String,
    val description: String,
    val depth: Int,
    val movetimeMs: Long,
    val multiPv: Int,
    /** Softmax temperature in centipawns; 0 means always play the best move. */
    val temperature: Double,
    /** Probability of picking a uniformly random legal move (novice levels only). */
    val randomProbability: Double,
    val threads: Int,
    val hashMb: Int,
    val minThinkMs: Long,
)

object Levels {
    val all: List<LevelSpec> = listOf(
        LevelSpec(
            level = 1,
            name = "初识",
            tagline = "刚学会走子",
            description = "看得很浅，经常随手走棋，适合第一次接触象棋。",
            depth = 2, movetimeMs = 300, multiPv = 4, temperature = 800.0, randomProbability = 0.30,
            threads = 1, hashMb = 16, minThinkMs = 320,
        ),
        LevelSpec(
            level = 2,
            name = "入门",
            tagline = "会吃子，也会送子",
            description = "能发现明显的吃子，但常常漏看对手的反击。",
            depth = 3, movetimeMs = 300, multiPv = 4, temperature = 450.0, randomProbability = 0.15,
            threads = 1, hashMb = 16, minThinkMs = 320,
        ),
        LevelSpec(
            level = 3,
            name = "新秀",
            tagline = "渐入佳境",
            description = "开始有简单的计划，偶尔能抓住你的失误。",
            depth = 4, movetimeMs = 350, multiPv = 4, temperature = 300.0, randomProbability = 0.06,
            threads = 1, hashMb = 16, minThinkMs = 320,
        ),
        LevelSpec(
            level = 4,
            name = "棋士",
            tagline = "有板有眼",
            description = "布局规整，不会轻易丢子。",
            depth = 6, movetimeMs = 400, multiPv = 4, temperature = 180.0, randomProbability = 0.02,
            threads = 1, hashMb = 16, minThinkMs = 320,
        ),
        LevelSpec(
            level = 5,
            name = "好手",
            tagline = "攻守兼备",
            description = "算路清晰，能完成基本的战术组合。",
            depth = 8, movetimeMs = 500, multiPv = 4, temperature = 110.0, randomProbability = 0.0,
            threads = 1, hashMb = 32, minThinkMs = 320,
        ),
        LevelSpec(
            level = 6,
            name = "高手",
            tagline = "算路渐深",
            description = "中局计算扎实，会主动制造威胁。",
            depth = 11, movetimeMs = 700, multiPv = 3, temperature = 65.0, randomProbability = 0.0,
            threads = 1, hashMb = 32, minThinkMs = 320,
        ),
        LevelSpec(
            level = 7,
            name = "名手",
            tagline = "步步为营",
            description = "很少出现低级失误，善于积小优为大优。",
            depth = 14, movetimeMs = 900, multiPv = 3, temperature = 35.0, randomProbability = 0.0,
            threads = 1, hashMb = 32, minThinkMs = 320,
        ),
        LevelSpec(
            level = 8,
            name = "国手",
            tagline = "深谋远虑",
            description = "多线程搜索，能看穿大多数陷阱。",
            depth = 18, movetimeMs = 1200, multiPv = 2, temperature = 15.0, randomProbability = 0.0,
            threads = 2, hashMb = 64, minThinkMs = 320,
        ),
        LevelSpec(
            level = 9,
            name = "大师",
            tagline = "洞察入微",
            description = "接近引擎上限的强度，任何松懈都会被惩罚。",
            depth = 24, movetimeMs = 1600, multiPv = 2, temperature = 5.0, randomProbability = 0.0,
            threads = 3, hashMb = 96, minThinkMs = 320,
        ),
        LevelSpec(
            level = 10,
            name = "宗师",
            tagline = "引擎全开",
            description = "四线程、完整 NNUE 评估与全部搜索预算，职业级强度。",
            depth = 34, movetimeMs = 2200, multiPv = 1, temperature = 0.0, randomProbability = 0.0,
            threads = 4, hashMb = 128, minThinkMs = 320,
        ),
    )

    fun of(level: Int): LevelSpec = all[(level - 1).coerceIn(0, all.lastIndex)]
}

object LevelPolicy {
    /**
     * Picks a move for the given level from the engine's MultiPV outcome.
     * Returns null when the engine reported no move.
     */
    fun choose(
        spec: LevelSpec,
        outcome: SearchOutcome,
        legalUci: List<String>,
        random: Random = Random.Default,
    ): String? {
        val best = outcome.bestMove ?: return null
        if (legalUci.isEmpty()) return best
        if (spec.randomProbability > 0.0 && random.nextDouble() < spec.randomProbability) {
            return legalUci[random.nextInt(legalUci.size)]
        }
        val lines = outcome.lines
            .filter { it.pv.isNotEmpty() && legalUci.contains(it.pv[0]) }
            .sortedBy { it.multipv }
        if (lines.isEmpty()) return best
        if (spec.temperature <= 0.01 || lines.size == 1) {
            return lines.first().pv[0]
        }
        val bestCp = lines.maxOf { it.score.toCp() }
        val weights = DoubleArray(lines.size) { idx ->
            val loss = (bestCp - lines[idx].score.toCp()).coerceAtLeast(0)
            exp(-loss / spec.temperature)
        }
        val total = weights.sum()
        if (total <= 0.0) return best
        var r = random.nextDouble() * total
        for (i in weights.indices) {
            r -= weights[i]
            if (r <= 0.0) return lines[i].pv[0]
        }
        return lines.last().pv[0]
    }
}
