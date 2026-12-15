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
        HorseCfg("Humor Político", 1, Color.rgb(78, 42, 26), Color.rgb(20, 16, 14), Color.rgb(25, 25, 30), Color.WHITE, Pattern.STRIPES, Color.WHITE),
        HorseCfg("Qué Barbaridad", 2, Color.rgb(176, 88, 40), Color.rgb(120, 55, 25), Color.rgb(250, 204, 21), Color.rgb(220, 38, 38), Pattern.DOTS, Color.rgb(220, 38, 38)),
        HorseCfg("Sub Star", 3, Color.rgb(168, 168, 172), Color.rgb(235, 235, 235), Color.rgb(37, 99, 235), Color.WHITE, Pattern.STAR, Color.rgb(37, 99, 235)),
        HorseCfg("El Huaso", 4, Color.rgb(139, 90, 43), Color.rgb(25, 20, 18), Color.rgb(220, 38, 38), Color.WHITE, Pattern.CHECKS, Color.WHITE),
        HorseCfg("Milenio", 5, Color.rgb(38, 36, 36), Color.rgb(15, 15, 15), Color.rgb(22, 163, 74), Color.rgb(250, 204, 21), Pattern.PLAIN, Color.rgb(250, 204, 21)),
        HorseCfg("Gran Mustang", 6, Color.rgb(214, 164, 72), Color.rgb(250, 238, 205), Color.rgb(249, 115, 22), Color.rgb(30, 41, 99), Pattern.STRIPES, Color.rgb(249, 115, 22))
    )

    fun horses(c: Context): MutableList<HorseCfg> {
        val s = prefs(c).getString("horses3", null) ?: return defaults()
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
        prefs(c).edit().putString("horses3", arr.toString()).apply()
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

    /** Mejor tiempo en contrarreloj (segundos) para un caballo; 0 si no hay. */
    fun bestTime(c: Context, horse: String) = prefs(c).getFloat("best_$horse", 0f)
    fun setBestTime(c: Context, horse: String, v: Float) = prefs(c).edit().putFloat("best_$horse", v).apply()

    /** Recorrido del récord (para el caballo fantasma). */
    fun ghost(c: Context, horse: String) = prefs(c).getString("ghost_$horse", "") ?: ""
    fun setGhost(c: Context, horse: String, v: String) = prefs(c).edit().putString("ghost_$horse", v).apply()

    /** Récord de Galope sin fin (metros). */
    fun bestRun(c: Context) = prefs(c).getInt("best_run", 0)
    fun setBestRun(c: Context, v: Int) = prefs(c).edit().putInt("best_run", v).apply()

    fun voiceOn(c: Context) = prefs(c).getBoolean("voice", true)
    fun setVoiceOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("voice", v).apply()
}
