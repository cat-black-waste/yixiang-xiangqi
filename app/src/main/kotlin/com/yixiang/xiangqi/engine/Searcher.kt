package com.yixiang.xiangqi.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.OutputStreamWriter
import java.util.TreeMap
import kotlin.math.abs

/** A search request accepted by a [Searcher]. */
data class SearchRequest(
    val positionCommand: String,
    val depth: Int = 0,
    val movetimeMs: Long = 0,
    val multiPv: Int = 1,
    val threads: Int? = null,
    val hashMb: Int? = null,
    val onProgress: ((List<PvLine>) -> Unit)? = null,
)

/** Anything that can run a Pikafish/UCI search (the Android engine runtime or a JVM test harness). */
interface Searcher {
    suspend fun search(request: SearchRequest): SearchOutcome
}

enum class ScoreKind { CP, MATE }

/** A score from the point of view of the side to move. */
data class UciScore(val kind: ScoreKind? = null, val value: Int = 0, val wdl: List<Int>? = null) {
    /** Numeric score used for comparisons; mates dominate every centipawn score. */
    fun toCp(): Int = when (kind) {
        ScoreKind.CP -> value
        ScoreKind.MATE -> {
            val v = 28000 + (100 - abs(value).coerceAtMost(99))
            if (value < 0) -v else v
        }
        null -> 0
    }

    val isMate: Boolean get() = kind == ScoreKind.MATE
    val mateMoves: Int? get() = if (kind == ScoreKind.MATE) value else null

    /** Win probability for the side to move, from the engine's score. */
    fun winProbability(): Double {
        val cp = toCp()
        return 1.0 / (1.0 + Math.pow(10.0, -cp / 400.0))
    }
}

data class PvLine(
    val multipv: Int = 1,
    val depth: Int = 0,
    val seldepth: Int = 0,
    val score: UciScore = UciScore(),
    val nodes: Long = 0,
    val timeMs: Long = 0,
    val pv: List<String> = emptyList(),
)

data class SearchOutcome(
    val bestMove: String?,
    val ponder: String?,
    val lines: List<PvLine>,
    val depth: Int = 0,
    val nodes: Long = 0,
    val nps: Long = 0,
    val timeMs: Long = 0,
) {
    /** Best line, by Multipv index. */
    val bestLine: PvLine? get() = lines.minByOrNull { it.multipv }
}

class EngineClosedException(message: String) : Exception(message)

/** Parsed pieces of a UCI `info` line. Exposed for unit tests. */
data class InfoUpdate(
    val depth: Int = -1,
    val seldepth: Int = -1,
    val multipv: Int = 1,
    val score: UciScore? = null,
    val nodes: Long = -1,
    val timeMs: Long = -1,
    val nps: Long = -1,
    val pv: List<String>? = null,
)

object UciParser {
    fun parseInfo(line: String): InfoUpdate? {
        if (!line.startsWith("info ")) return null
        val t = line.split(' ')
        var depth = -1
        var seldepth = -1
        var multipv = 1
        var score: UciScore? = null
        var nodes = -1L
        var time = -1L
        var nps = -1L
        var pv: List<String>? = null
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull() ?: depth; i += 2 }
                "seldepth" -> { seldepth = t.getOrNull(i + 1)?.toIntOrNull() ?: seldepth; i += 2 }
                "multipv" -> { multipv = t.getOrNull(i + 1)?.toIntOrNull() ?: multipv; i += 2 }
                "nodes" -> { nodes = t.getOrNull(i + 1)?.toLongOrNull() ?: nodes; i += 2 }
                "nps" -> { nps = t.getOrNull(i + 1)?.toLongOrNull() ?: nps; i += 2 }
                "time" -> { time = t.getOrNull(i + 1)?.toLongOrNull() ?: time; i += 2 }
                "score" -> {
                    var j = i + 1
                    val kindToken = t.getOrNull(j)
                    val v = t.getOrNull(j + 1)?.toIntOrNull()
                    if ((kindToken == "cp" || kindToken == "mate") && v != null) {
                        j += 2
                        val bound = t.getOrNull(j)
                        if (bound == "lowerbound" || bound == "upperbound") j++
                        var wdl: List<Int>? = null
                        val wdlParsed = readWdl(t, j)
                        if (wdlParsed != null) {
                            wdl = wdlParsed.first
                            j = wdlParsed.second
                        }
                        score = UciScore(
                            kind = if (kindToken == "cp") ScoreKind.CP else ScoreKind.MATE,
                            value = v,
                            wdl = wdl,
                        )
                    } else {
                        j++
                    }
                    i = j
                }
                "wdl" -> {
                    val wdl = readWdl(t, i)?.first
                    if (wdl != null && score != null) score = score.copy(wdl = wdl)
                    i += 4
                }
                "pv" -> { pv = t.subList(i + 1, t.size).toList(); i = t.size }
                else -> i++
            }
        }
        return InfoUpdate(depth, seldepth, multipv, score, nodes, time, nps, pv)
    }

    private fun readWdl(t: List<String>, start: Int): Pair<List<Int>, Int>? {
        if (t.getOrNull(start) != "wdl") return null
        val w = t.getOrNull(start + 1)?.toIntOrNull() ?: return null
        val d = t.getOrNull(start + 2)?.toIntOrNull() ?: return null
        val l = t.getOrNull(start + 3)?.toIntOrNull() ?: return null
        return listOf(w, d, l) to (start + 4)
    }

    fun parseBestMove(line: String): Pair<String?, String?>? {
        if (!line.startsWith("bestmove")) return null
        val t = line.split(' ')
        val best = t.getOrNull(1)?.takeIf { it != "(none)" && it != "none" }
        val pondering = t.indexOf("ponder").takeIf { it >= 0 }?.let { t.getOrNull(it + 1) }
        return best to pondering
    }
}

/**
 * A live Pikafish (UCI) process. All commands are serialized through [mutex]; a cancelled
 * search sends `stop` and waits for `bestmove` before the next command is allowed, so the
 * engine stream can never desynchronize.
 */
class UciEngine private constructor(private val process: Process) {

    private val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
    private val mutex = Mutex()
    private val writeLock = Any()

    @Volatile
    private var closed = false

    private var uciOk = CompletableDeferred<Unit>()
    private var readyOk: CompletableDeferred<Unit>? = null

    @Volatile
    private var current: SearchState? = null

    @Volatile
    var engineName: String = "Pikafish"
        private set

    val isRunning: Boolean
        get() = !closed && process.isAlive

    val optionNames: MutableList<String> = ArrayList()

    private var configuredThreads = -1
    private var configuredHash = -1
    private var configuredMultiPv = -1
    private var wdlEnabled = false

    private val readerThread: Thread = Thread({
        try {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    handleLine(line)
                }
            }
        } catch (_: IOException) {
            // Stream closed.
        } finally {
            closed = true
            uciOk.completeExceptionally(EngineClosedException("engine exited"))
            readyOk?.completeExceptionally(EngineClosedException("engine exited"))
            current?.let { st ->
                if (!st.done.isCompleted) st.done.completeExceptionally(EngineClosedException("engine exited"))
            }
        }
    }, "pikafish-reader").apply {
        isDaemon = true
        start()
    }

    private class SearchState {
        val done = CompletableDeferred<SearchOutcome>()
        val lines = TreeMap<Int, PvLine>()
        var maxDepth = 0
        var nodes = 0L
        var nps = 0L
        var timeMs = 0L
        var listener: ((List<PvLine>) -> Unit)? = null
    }

    private fun send(command: String) {
        synchronized(writeLock) {
            try {
                writer.write(command)
                writer.write("\n")
                writer.flush()
            } catch (e: IOException) {
                throw EngineClosedException("cannot write to engine: ${e.message}")
            }
        }
    }

    private fun handleLine(line: String) {
        when {
            line == "uciok" -> uciOk.complete(Unit)
            line == "readyok" -> readyOk?.complete(Unit)
            line.startsWith("id name ") -> engineName = line.removePrefix("id name ").trim()
            line.startsWith("option name ") -> {
                val name = line.removePrefix("option name ").substringBefore(" type ").trim()
                if (!optionNames.contains(name)) optionNames.add(name)
            }
            line.startsWith("info ") -> {
                val state = current ?: return
                val info = UciParser.parseInfo(line) ?: return
                if (info.depth >= 0) {
                    state.maxDepth = maxOf(state.maxDepth, info.depth)
                }
                if (info.nodes >= 0) state.nodes = info.nodes
                if (info.nps >= 0) state.nps = info.nps
                if (info.timeMs >= 0) state.timeMs = info.timeMs
                val pv = info.pv
                if (pv != null && pv.isNotEmpty()) {
                    val existing = state.lines[info.multipv]
                    if (existing == null || info.depth >= existing.depth) {
                        state.lines[info.multipv] = PvLine(
                            multipv = info.multipv,
                            depth = if (info.depth >= 0) info.depth else (existing?.depth ?: 0),
                            seldepth = if (info.seldepth >= 0) info.seldepth else (existing?.seldepth ?: 0),
                            score = info.score ?: existing?.score ?: UciScore(),
                            nodes = if (info.nodes >= 0) info.nodes else (existing?.nodes ?: 0),
                            timeMs = if (info.timeMs >= 0) info.timeMs else (existing?.timeMs ?: 0),
                            pv = pv,
                        )
                    }
                    state.listener?.invoke(state.lines.values.toList())
                }
            }
            line.startsWith("bestmove") -> {
                val state = current ?: return
                val parsed = UciParser.parseBestMove(line)
                if (parsed != null) {
                    val outcome = SearchOutcome(
                        bestMove = parsed.first,
                        ponder = parsed.second,
                        lines = state.lines.values.toList(),
                        depth = state.maxDepth,
                        nodes = state.nodes,
                        nps = state.nps,
                        timeMs = state.timeMs,
                    )
                    state.done.complete(outcome)
                }
            }
        }
    }

    suspend fun search(request: SearchRequest): SearchOutcome = mutex.withLock {
        check(!closed) { "engine process is not running" }
        val mpv = request.multiPv.coerceIn(1, 128)
        if (mpv != configuredMultiPv) {
            send("setoption name MultiPV value $mpv")
            configuredMultiPv = mpv
        }
        val threads = request.threads
        if (threads != null && threads != configuredThreads) {
            send("setoption name Threads value ${threads.coerceIn(1, 8)}")
            configuredThreads = threads
        }
        val hash = request.hashMb
        if (hash != null && hash != configuredHash) {
            send("setoption name Hash value ${hash.coerceIn(1, 1024)}")
            configuredHash = hash
        }
        val state = SearchState()
        state.listener = request.onProgress
        current = state

        val go = buildString {
            append("go")
            if (request.depth > 0) append(" depth ${request.depth}")
            if (request.movetimeMs > 0) append(" movetime ${request.movetimeMs}")
            if (request.depth <= 0 && request.movetimeMs <= 0) append(" depth 16")
        }

        try {
            send(request.positionCommand)
            send(go)
            val overall = (if (request.movetimeMs > 0) request.movetimeMs else 20_000L) + 15_000L
            try {
                withTimeout(overall) { state.done.await() }
            } catch (e: TimeoutCancellationException) {
                // Should never happen, but never leave a search running.
                send("stop")
                withTimeout(5_000) { state.done.await() }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                if (!state.done.isCompleted) {
                    try {
                        send("stop")
                    } catch (_: Exception) {
                    }
                    withTimeoutOrNull(5_000) { try { state.done.await() } catch (_: Exception) { null } }
                }
            }
            throw e
        } finally {
            if (current === state) current = null
        }
    }

    suspend fun ping(): String? = run {
        val waiter = CompletableDeferred<Unit>()
        readyOk = waiter
        try {
            send("isready")
            withTimeoutOrNull(15_000) { waiter.await() }
        } finally {
            if (readyOk === waiter) readyOk = null
        }
        engineName
    }

    fun close() {
        if (closed) return
        try {
            send("quit")
        } catch (_: Exception) {
        }
        try {
            if (!process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroy()
                if (!process.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly()
            }
        } catch (_: Exception) {
            process.destroyForcibly()
        }
        closed = true
    }

    companion object {
        /**
         * Starts the engine executable, performs the UCI handshake, points it at [evalFile]
         * and waits for `readyok`.
         */
        suspend fun start(executable: File, workDir: File, evalFile: File): UciEngine {
            require(executable.isFile) { "engine executable not found: ${executable.absolutePath}" }
            require(evalFile.isFile) { "NNUE file not found: ${evalFile.absolutePath}" }
            if (!workDir.exists()) workDir.mkdirs()
            val builder = ProcessBuilder(executable.absolutePath)
                .directory(workDir)
                .redirectErrorStream(true)
            val process = try {
                builder.start()
            } catch (e: IOException) {
                throw EngineClosedException("cannot start engine: ${e.message}")
            }
            val engine = UciEngine(process)
            try {
                engine.send("uci")
                withTimeout(20_000) { engine.uciOk.await() }
                engine.send("setoption name UCI_ShowWDL value true")
                engine.wdlEnabled = true
                engine.send("setoption name Move Overhead value 30")
                engine.send("setoption name EvalFile value ${evalFile.absolutePath}")
                engine.send("setoption name Threads value 1")
                engine.configuredThreads = 1
                engine.send("setoption name Hash value 32")
                engine.configuredHash = 32
                engine.send("setoption name MultiPV value 1")
                engine.configuredMultiPv = 1
                val waiter = CompletableDeferred<Unit>()
                engine.readyOk = waiter
                engine.send("isready")
                val ok = withTimeoutOrNull(30_000) { waiter.await() }
                if (ok == null) throw EngineClosedException("engine did not become ready")
            } catch (e: Exception) {
                engine.close()
                throw e
            }
            return engine
        }
    }
}
