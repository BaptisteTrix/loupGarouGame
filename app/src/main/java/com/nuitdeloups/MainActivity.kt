package com.nuitdeloups

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nuitdeloups.engine.Role
import com.nuitdeloups.engine.Setup
import com.nuitdeloups.ui.App
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fonds toujours sombres : icônes système claires.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // Le maître du jeu garde le téléphone en main pendant les débats.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val store = Store(this)
        setContent { App(store) }
    }
}

/** Sauvegarde : la composition et la suite des réponses suffisent à reconstruire la partie. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("nuit", Context.MODE_PRIVATE)

    fun loadNames(): List<String> =
        prefs.getString("names", null)?.let { strings(JSONArray(it)) } ?: emptyList()

    fun saveNames(names: List<String>) = prefs.edit().putString("names", JSONArray(names).toString()).apply()

    fun hasGame() = prefs.contains("game")

    fun clearGame() = prefs.edit().remove("game").apply()

    fun saveGame(setup: Setup, answers: List<List<Int>>) {
        val roles = JSONObject()
        setup.roles.forEach { (role, count) -> roles.put(role.name, count) }
        val json = JSONObject()
            .put("names", JSONArray(setup.names))
            .put("roles", roles)
            .put("captain", setup.captain)
            .put("seed", setup.seed)
            .put("answers", JSONArray(answers.map { JSONArray(it) }))
        prefs.edit().putString("game", json.toString()).apply()
    }

    fun loadGame(): Pair<Setup, List<List<Int>>>? = runCatching {
        val json = JSONObject(prefs.getString("game", null) ?: return null)
        val saved = json.getJSONObject("roles")
        val roles = Role.entries.filter { saved.has(it.name) }.associateWith { saved.getInt(it.name) }
        val setup = Setup(strings(json.getJSONArray("names")), roles, json.getBoolean("captain"), json.getLong("seed"))
        val array = json.getJSONArray("answers")
        val answers = List(array.length()) { i ->
            val a = array.getJSONArray(i)
            List(a.length()) { a.getInt(it) }
        }
        setup to answers
    }.getOrNull()

    private fun strings(array: JSONArray) = List(array.length()) { array.getString(it) }
}
