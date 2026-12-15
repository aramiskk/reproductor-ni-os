package cl.aramiskk.juegos

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/** Diseños de camiseta del jinete. */
object Pattern {
    const val PLAIN = 0
    const val CHECKS = 1
    const val STRIPES = 2
    const val DOTS = 3
    const val STAR = 4
    val NAMES = arrayOf("Lisa", "Cuadros", "Rayas", "Lunares", "Estrella")
}

data class HorseCfg(
    var name: String,
    var number: Int,
    var coat: Int,
    var mane: Int,
    var silks1: Int,
    var silks2: Int,
    var pattern: Int,
    var cap: Int
)

object GameSettings {
    const val MAX_HORSES = 8
    private const val PREFS = "juegos"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaults(): MutableList<HorseCfg> = mutableListOf(
        HorseCfg("Relámpago", 1, Color.rgb(139, 90, 43), Color.rgb(40, 25, 15), Color.rgb(239, 68, 68), Color.WHITE, Pattern.CHECKS, Color.rgb(239, 68, 68)),
        HorseCfg("Galleta", 2, Color.rgb(240, 232, 218), Color.rgb(200, 170, 120), Color.rgb(59, 130, 246), Color.rgb(250, 204, 21), Pattern.STRIPES, Color.rgb(250, 204, 21)),
        HorseCfg("Trueno", 3, Color.rgb(43, 43, 43), Color.rgb(20, 20, 20), Color.rgb(250, 204, 21), Color.rgb(30, 30, 30), Pattern.STAR, Color.rgb(30, 30, 30)),
        HorseCfg("Canela", 4, Color.rgb(160, 82, 45), Color.rgb(90, 40, 20), Color.rgb(34, 197, 94), Color.WHITE, Pattern.DOTS, Color.rgb(34, 197, 94)),
        HorseCfg("Cometa", 5, Color.rgb(158, 158, 158), Color.rgb(230, 230, 230), Color.rgb(168, 85, 247), Color.rgb(250, 204, 21), Pattern.PLAIN, Color.rgb(250, 204, 21)),
        HorseCfg("Chispita", 6, Color.rgb(217, 164, 65), Color.rgb(250, 235, 200), Color.rgb(236, 72, 153), Color.WHITE, Pattern.CHECKS, Color.WHITE)
    )

    fun horses(c: Context): MutableList<HorseCfg> {
        val s = prefs(c).getString("horses2", null) ?: return defaults()
        return try {
            val arr = JSONArray(s)
            val list = mutableListOf<HorseCfg>()
            for (i in 0 until minOf(arr.length(), MAX_HORSES)) {
                val o = arr.getJSONObject(i)
                list += HorseCfg(
                    o.optString("name", "Caballo ${i + 1}"),
                    o.optInt("number", i + 1),
                    o.optInt("coat", Color.rgb(139, 90, 43)),
                    o.optInt("mane", Color.rgb(40, 25, 15)),
                    o.optInt("silks1", Color.RED),
                    o.optInt("silks2", Color.WHITE),
                    o.optInt("pattern", Pattern.PLAIN),
                    o.optInt("cap", Color.RED)
                )
            }
            if (list.size < 2) defaults() else list
        } catch (e: Exception) {
            defaults()
        }
    }

    fun saveHorses(c: Context, list: List<HorseCfg>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("name", it.name)
                put("number", it.number)
                put("coat", it.coat)
                put("mane", it.mane)
                put("silks1", it.silks1)
                put("silks2", it.silks2)
                put("pattern", it.pattern)
                put("cap", it.cap)
            })
        }
        prefs(c).edit().putString("horses2", arr.toString()).apply()
    }

    /** 0 fácil, 1 normal, 2 difícil */
    fun difficulty(c: Context) = prefs(c).getInt("difficulty", 1)
    fun setDifficulty(c: Context, v: Int) = prefs(c).edit().putInt("difficulty", v).apply()

    /** Segundos entre cada cuadro que se descubre en ¿Quién es? */
    fun revealSeconds(c: Context) = prefs(c).getFloat("reveal", 1.5f)
    fun setRevealSeconds(c: Context, v: Float) = prefs(c).edit().putFloat("reveal", v).apply()

    /** Nombre que aparece en el arco de meta y en los letreros. */
    fun trackName(c: Context) = prefs(c).getString("track", "Gran Hipódromo") ?: "Gran Hipódromo"
    fun setTrackName(c: Context, v: String) = prefs(c).edit().putString("track", v).apply()

    /** Nombre del clásico que se corre. */
    fun raceName(c: Context) = prefs(c).getString("race", "Clásico Campeones") ?: "Clásico Campeones"
    fun setRaceName(c: Context, v: String) = prefs(c).edit().putString("race", v).apply()

    fun voiceOn(c: Context) = prefs(c).getBoolean("voice", true)
    fun setVoiceOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("voice", v).apply()
}
