package com.yixiang.xiangqi

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yixiang.xiangqi.data.AppSettings
import com.yixiang.xiangqi.data.GameStore
import com.yixiang.xiangqi.data.SettingsStore
import com.yixiang.xiangqi.engine.EngineRuntime
import com.yixiang.xiangqi.game.Coach
import com.yixiang.xiangqi.game.GameController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class YixiangApp : Application() {
    lateinit var controller: AppController
        private set

    override fun onCreate() {
        super.onCreate()
        controller = AppController(this)
    }
}

/** Application-wide owner of settings, the engine process and the active game. */
class AppController(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val engine = EngineRuntime(app)
    val coach = Coach(engine)
    val store = GameStore(app)
    private val settingsStore = SettingsStore(app)

    var settings by mutableStateOf(settingsStore.load())
        private set

    val game = GameController(this)

    init {
        // Warm up the engine (first run copies the 50 MB NNUE network from assets).
        scope.launch { runCatching { engine.ensureStarted() } }
    }

    fun updateSettings(newSettings: AppSettings) {
        settings = newSettings
        settingsStore.save(newSettings)
    }
}
