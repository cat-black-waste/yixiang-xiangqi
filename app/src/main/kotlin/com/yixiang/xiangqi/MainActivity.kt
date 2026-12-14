package com.yixiang.xiangqi

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.yixiang.xiangqi.ui.YixiangNav
import com.yixiang.xiangqi.ui.theme.YixiangTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as YixiangApp
        setContent {
            val controller = remember { app.controller }
            val mode = controller.settings.themeMode
            val motionEnabled = remember {
                runCatching {
                    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
                }.getOrDefault(true)
            }
            YixiangTheme(mode = mode, motionEnabled = motionEnabled) {
                YixiangNav(controller)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            // The process is going away; the engine process exits with it. Keep the
            // singleton engine alive across configuration changes.
        }
    }
}
