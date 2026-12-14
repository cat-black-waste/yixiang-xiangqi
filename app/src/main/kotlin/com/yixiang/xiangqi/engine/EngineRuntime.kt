package com.yixiang.xiangqi.engine

import android.content.Context
import com.yixiang.xiangqi.game.LevelPolicy
import com.yixiang.xiangqi.game.LevelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

sealed interface EngineStatus {
    data object Idle : EngineStatus
    data object Starting : EngineStatus
    data class Ready(val name: String) : EngineStatus
    data class Failed(val message: String) : EngineStatus
}

class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Owns the Pikafish process inside the app. The engine executable is shipped as
 * jniLibs/arm64-v8a/libpikafish_engine.so (an Android PIE binary) and extracted into
 * nativeLibraryDir by the installer; the NNUE network is copied from assets to
 * filesDir/engine on first use and verified against its pinned SHA-256.
 */
class EngineRuntime(private val context: Context) : Searcher {

    private val startMutex = Mutex()

    @Volatile
    private var engine: UciEngine? = null

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Idle)
    val status: StateFlow<EngineStatus> = _status

    suspend fun ensureStarted(): UciEngine {
        engine?.let { if (it.isRunning) return it }
        return startMutex.withLock {
            engine?.let {
                if (it.isRunning) return@withLock it
                runCatching { it.close() }
                engine = null
            }
            _status.value = EngineStatus.Starting
            try {
                val started = withContext(Dispatchers.IO) {
                    val nnue = installNnue()
                    val exe = File(context.applicationInfo.nativeLibraryDir, ENGINE_LIB_NAME)
                    if (!exe.isFile) {
                        throw IllegalStateException("未找到引擎文件，请重新安装应用（仅支持 arm64 设备）")
                    }
                    if (!exe.canExecute()) {
                        exe.setExecutable(true)
                    }
                    if (!exe.canExecute()) {
                        throw IllegalStateException("引擎没有执行权限，无法启动")
                    }
                    UciEngine.start(exe, nnue.parentFile ?: context.filesDir, nnue)
                }
                engine = started
                _status.value = EngineStatus.Ready(started.engineName)
                started
            } catch (e: CancellationException) {
                _status.value = EngineStatus.Idle
                throw e
            } catch (e: Throwable) {
                _status.value = EngineStatus.Failed(e.message ?: e.javaClass.simpleName)
                engine = null
                throw EngineException(e.message ?: "引擎启动失败", e)
            }
        }
    }

    override suspend fun search(request: SearchRequest): SearchOutcome {
        val e = ensureStarted()
        return try {
            e.search(request)
        } catch (e: EngineClosedException) {
            engine = null
            _status.value = EngineStatus.Failed(e.message ?: "引擎已退出")
            throw e
        }
    }

    /** Plays one move at [spec] strength; see [LevelPolicy] for the selection rules. */
    suspend fun play(spec: LevelSpec, positionCommand: String, legalUci: List<String>): String? {
        val outcome = search(
            SearchRequest(
                positionCommand = positionCommand,
                depth = spec.depth,
                movetimeMs = spec.movetimeMs,
                multiPv = spec.multiPv,
                threads = spec.threads,
                hashMb = spec.hashMb,
            ),
        )
        return LevelPolicy.choose(spec, outcome, legalUci)
    }

    fun shutdown() {
        engine?.close()
        engine = null
        _status.value = EngineStatus.Idle
    }

    private fun installNnue(): File {
        val dir = File(context.filesDir, "engine").apply { mkdirs() }
        val dst = File(dir, NNUE_NAME)
        val marker = File(dir, "$NNUE_NAME.sha256")
        if (dst.isFile && dst.length() == NNUE_SIZE && marker.isFile && marker.readText().trim() == NNUE_SHA256) {
            return dst
        }
        val tmp = File(dir, "$NNUE_NAME.tmp")
        if (tmp.exists()) tmp.delete()
        context.assets.open("pikafish/$NNUE_NAME").use { input ->
            tmp.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        tmp.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (tmp.length() != NNUE_SIZE || sha != NNUE_SHA256) {
            tmp.delete()
            throw IllegalStateException("引擎权重校验失败")
        }
        if (dst.exists()) dst.delete()
        if (!tmp.renameTo(dst)) {
            tmp.copyTo(dst, overwrite = true)
            tmp.delete()
        }
        marker.writeText(NNUE_SHA256)
        return dst
    }

    companion object {
        const val ENGINE_LIB_NAME = "libpikafish_engine.so"
        const val NNUE_NAME = "pikafish.nnue"
        const val NNUE_SIZE = 50_706_378L
        const val NNUE_SHA256 = "7d13d73569a9b571ba0eb20cf1596247bc2a42738967e61afef6482b231e900e"
    }
}
