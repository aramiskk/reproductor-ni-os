package cl.aramiskk.micine

import android.content.Context
import android.content.Intent

object App {
    /** Biblioteca escaneada, compartida entre pantallas. */
    @Volatile
    var library: Library? = null

    fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun episodeLabel(s: Series, ep: Episode): String =
        if (s.seasons.size > 1) "T${ep.seasonIndex + 1} · E${ep.number}" else "Episodio ${ep.number}"

    /** Episodio que toca ver: índice y avance guardado. Null si nunca se ha visto. */
    fun nextFor(store: Store, s: Series): Pair<Int, Store.Progress?>? {
        val last = store.lastEpisode(s.id) ?: return null
        val eps = s.allEpisodes
        val idx = eps.indexOfFirst { it.file.absolutePath == last }
        if (idx < 0) return null
        val p = store.progress(last)
        return if (p != null && p.finished) {
            if (idx + 1 < eps.size) Pair(idx + 1, store.progress(eps[idx + 1].file.absolutePath)) else null
        } else {
            Pair(idx, p)
        }
    }

    fun playSeries(context: Context, s: Series, index: Int) {
        val eps = s.allEpisodes
        if (eps.isEmpty()) return
        val paths = ArrayList(eps.map { it.file.absolutePath })
        val titles = ArrayList(eps.map { "${s.name}  ·  ${episodeLabel(s, it)}  ·  ${it.name}" })
        context.startActivity(
            Intent(context, PlayerActivity::class.java)
                .putStringArrayListExtra(PlayerActivity.EXTRA_PATHS, paths)
                .putStringArrayListExtra(PlayerActivity.EXTRA_TITLES, titles)
                .putExtra(PlayerActivity.EXTRA_INDEX, index.coerceIn(0, eps.size - 1))
                .putExtra(PlayerActivity.EXTRA_SERIES, s.id)
        )
    }

    fun playMovie(context: Context, m: Movie) {
        context.startActivity(
            Intent(context, PlayerActivity::class.java)
                .putStringArrayListExtra(PlayerActivity.EXTRA_PATHS, arrayListOf(m.file.absolutePath))
                .putStringArrayListExtra(PlayerActivity.EXTRA_TITLES, arrayListOf(m.name))
                .putExtra(PlayerActivity.EXTRA_INDEX, 0)
        )
    }

    fun openSeries(context: Context, s: Series) {
        context.startActivity(Intent(context, SeriesActivity::class.java).putExtra(SeriesActivity.EXTRA_ID, s.id))
    }
}
