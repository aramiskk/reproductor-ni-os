package cl.aramiskk.micine

import android.content.Context

/** Guarda las carpetas elegidas y el avance de cada video. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("micine", Context.MODE_PRIVATE)
    private val prog = context.getSharedPreferences("progreso", Context.MODE_PRIVATE)

    var folders: List<String>
        get() = (prefs.getString("folders", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(value) {
            prefs.edit().putString("folders", value.distinct().joinToString("\n")).apply()
        }

    data class Progress(val position: Long, val duration: Long, val time: Long) {
        val finished: Boolean get() = duration > 0 && position >= duration * 92 / 100
        val fraction: Float
            get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }

    fun progress(path: String): Progress? {
        val s = prog.getString(path, null) ?: return null
        val p = s.split("|")
        if (p.size < 3) return null
        return Progress(p[0].toLongOrNull() ?: 0L, p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L)
    }

    fun saveProgress(path: String, position: Long, duration: Long) {
        prog.edit().putString(path, "$position|$duration|${System.currentTimeMillis()}").apply()
    }

    fun markFinished(path: String, duration: Long) {
        val d = if (duration > 0) duration else 1L
        saveProgress(path, d, d)
    }

    fun setLastEpisode(seriesId: String, path: String) {
        prefs.edit().putString("last:$seriesId", path).apply()
    }

    fun lastEpisode(seriesId: String): String? = prefs.getString("last:$seriesId", null)
}
