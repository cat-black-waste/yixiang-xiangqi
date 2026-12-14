package com.yixiang.xiangqi.data

import android.content.Context
import com.yixiang.xiangqi.core.Side
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultLevel: Int = 5,
    val defaultPlayerSide: Side = Side.RED,
    val legalMoveMarkers: Boolean = true,
    val coordinates: Boolean = true,
    val animateBoard: Boolean = true,
    val showEval: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("yixiang_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val mode = runCatching { ThemeMode.valueOf(prefs.getString("themeMode", ThemeMode.SYSTEM.name) ?: "SYSTEM") }
            .getOrDefault(ThemeMode.SYSTEM)
        val side = if (prefs.getString("defaultPlayerSide", "RED") == "BLACK") Side.BLACK else Side.RED
        return AppSettings(
            themeMode = mode,
            defaultLevel = prefs.getInt("defaultLevel", 5).coerceIn(1, 10),
            defaultPlayerSide = side,
            legalMoveMarkers = prefs.getBoolean("legalMoveMarkers", true),
            coordinates = prefs.getBoolean("coordinates", true),
            animateBoard = prefs.getBoolean("animateBoard", true),
            showEval = prefs.getBoolean("showEval", true),
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString("themeMode", settings.themeMode.name)
            .putInt("defaultLevel", settings.defaultLevel)
            .putString("defaultPlayerSide", settings.defaultPlayerSide.name)
            .putBoolean("legalMoveMarkers", settings.legalMoveMarkers)
            .putBoolean("coordinates", settings.coordinates)
            .putBoolean("animateBoard", settings.animateBoard)
            .putBoolean("showEval", settings.showEval)
            .apply()
    }
}

data class SavedGame(
    val moves: List<String>,
    val level: Int,
    val playerSide: Side,
    val finished: Boolean,
)

class GameStore(context: Context) {
    private val prefs = context.getSharedPreferences("yixiang_game", Context.MODE_PRIVATE)

    fun save(game: SavedGame) {
        val json = JSONObject()
        json.put("v", 1)
        json.put("moves", JSONArray(game.moves))
        json.put("level", game.level)
        json.put("playerSide", game.playerSide.name)
        json.put("finished", game.finished)
        prefs.edit().putString("current", json.toString()).apply()
    }

    fun load(): SavedGame? {
        val text = prefs.getString("current", null) ?: return null
        return runCatching {
            val json = JSONObject(text)
            val arr = json.optJSONArray("moves") ?: JSONArray()
            val moves = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) moves.add(arr.getString(i))
            SavedGame(
                moves = moves,
                level = json.optInt("level", 5).coerceIn(1, 10),
                playerSide = if (json.optString("playerSide", "RED") == "BLACK") Side.BLACK else Side.RED,
                finished = json.optBoolean("finished", false),
            )
        }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove("current").apply()
    }
}
