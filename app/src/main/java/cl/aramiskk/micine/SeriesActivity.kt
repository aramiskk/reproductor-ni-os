package cl.aramiskk.micine

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SeriesActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_ID = "id"
    }

    private lateinit var store: Store
    private lateinit var series: Series
    private lateinit var btnPlay: Button
    private lateinit var seasonsList: RecyclerView
    private lateinit var episodesList: RecyclerView
    private lateinit var chips: ChipAdapter
    private lateinit var episodes: EpisodeAdapter
    private var firstResume = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)
        val s = App.library?.series?.firstOrNull { it.id == id }
        if (s == null) {
            finish()
            return
        }
        series = s
        store = Store(this)
        ImageLoader.init(this)
        setContentView(R.layout.activity_series)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.title).text = s.name
        val nEps = s.allEpisodes.size
        findViewById<TextView>(R.id.info).text =
            if (s.seasons.size > 1) "${s.seasons.size} temporadas  ·  $nEps episodios" else "$nEps episodios"

        val poster = findViewById<ImageView>(R.id.poster)
        poster.clipToOutline = true
        ImageLoader.load(poster, s.poster, s.allEpisodes.firstOrNull()?.file, App.dp(this, 108))

        btnPlay = findViewById(R.id.btnPlay)
        seasonsList = findViewById(R.id.seasons)
        episodesList = findViewById(R.id.episodes)

        chips = ChipAdapter(s.seasons.map { it.name }, 0) { selectSeason(it) }
        seasonsList.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        seasonsList.adapter = chips
        seasonsList.visibility = if (s.seasons.size > 1) View.VISIBLE else View.GONE

        episodes = EpisodeAdapter(s, store) { ep ->
            App.playSeries(this, s, s.allEpisodes.indexOf(ep))
        }
        episodesList.layoutManager = LinearLayoutManager(this)
        episodesList.adapter = episodes
    }

    override fun onResume() {
        super.onResume()
        if (!::series.isInitialized) return
        val next = App.nextFor(store, series)
        val eps = series.allEpisodes
        if (next == null) {
            val everWatched = store.lastEpisode(series.id) != null
            btnPlay.text = if (everWatched) "▶  Ver de nuevo" else "▶  Ver  ${App.episodeLabel(series, eps[0])}"
            btnPlay.setOnClickListener { App.playSeries(this, series, 0) }
        } else {
            val ep = eps[next.first]
            val started = next.second?.let { it.position > 0 && !it.finished } ?: false
            btnPlay.text = (if (started) "▶  Continuar  " else "▶  Ver  ") + App.episodeLabel(series, ep)
            btnPlay.setOnClickListener { App.playSeries(this, series, next.first) }
        }
        if (firstResume) {
            firstResume = false
            val seasonIdx = next?.let { eps[it.first].seasonIndex } ?: 0
            selectSeason(seasonIdx)
            next?.let { n ->
                val pos = series.seasons[seasonIdx].episodes.indexOf(eps[n.first])
                if (pos > 0) episodesList.scrollToPosition(pos)
            }
        } else {
            episodes.notifyDataSetChanged()
        }
    }

    private fun selectSeason(i: Int) {
        chips.selected = i
        chips.notifyDataSetChanged()
        episodes.episodes = series.seasons[i].episodes
        episodes.notifyDataSetChanged()
        episodesList.scrollToPosition(0)
        seasonsList.scrollToPosition(i)
    }
}
