package cl.aramiskk.micine

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var sections: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var empty: View
    private lateinit var emptyText: TextView
    private lateinit var hero: View
    private lateinit var heroImage: ImageView
    private lateinit var heroLabel: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroSub: TextView
    private lateinit var btnHeroPlay: Button
    private var scanning = false

    private val permission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ImageLoader.init(this)
        store = Store(this)

        sections = findViewById(R.id.sections)
        loading = findViewById(R.id.loading)
        empty = findViewById(R.id.empty)
        emptyText = findViewById(R.id.emptyText)
        hero = findViewById(R.id.hero)
        heroImage = findViewById(R.id.heroImage)
        heroLabel = findViewById(R.id.heroLabel)
        heroTitle = findViewById(R.id.heroTitle)
        heroSub = findViewById(R.id.heroSub)
        btnHeroPlay = findViewById(R.id.btnHeroPlay)

        val openFolders = View.OnClickListener { startActivity(Intent(this, FoldersActivity::class.java)) }
        findViewById<View>(R.id.btnSettings).setOnClickListener(openFolders)
        findViewById<View>(R.id.btnEmptyAdd).setOnClickListener(openFolders)

        if (!hasPermission() && Build.VERSION.SDK_INT >= 23) {
            requestPermissions(arrayOf(permission), 1)
        }
    }

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasPermission()) rescan()
        else showEmpty("La app necesita permiso para ver tus videos.\nCierra y vuelve a abrir la app para permitirlo.")
    }

    override fun onResume() {
        super.onResume()
        if (!hasPermission()) return
        // Muestra al tiro lo que ya se conoce y vuelve a revisar las carpetas en segundo plano.
        App.library?.let { render(it) }
        rescan()
    }

    private fun rescan() {
        if (scanning) return
        val folders = store.folders
        if (folders.isEmpty()) {
            App.library = Library(emptyList(), emptyList())
            showEmpty("Todavía no hay videos.\nElige la carpeta donde guardas las series y películas.")
            return
        }
        scanning = true
        if (App.library == null) loading.visibility = View.VISIBLE
        Thread {
            val lib = try {
                Scanner.scan(folders.map { File(it) })
            } catch (t: Throwable) {
                Library(emptyList(), emptyList())
            }
            runOnUiThread {
                scanning = false
                loading.visibility = View.GONE
                if (isFinishing) return@runOnUiThread
                val changed = lib != App.library
                App.library = lib
                if (changed || sections.childCount == 0) render(lib)
            }
        }.start()
    }

    private fun showEmpty(msg: String) {
        sections.removeAllViews()
        hero.visibility = View.GONE
        emptyText.text = msg
        empty.visibility = View.VISIBLE
    }

    private fun render(lib: Library) {
        if (lib.isEmpty) {
            showEmpty("No encontré videos en las carpetas elegidas.\nRevisa que tengan archivos MP4.")
            return
        }
        empty.visibility = View.GONE
        sections.removeAllViews()

        val continueCards = buildContinue(lib)
        val seriesCards = lib.series.map { s ->
            Card(s.name, seriesInfo(s), s.poster, s.allEpisodes.firstOrNull()?.file, 0f) { App.openSeries(this, s) }
        }
        val movieCards = lib.movies.map { m ->
            val p = store.progress(m.file.absolutePath)
            val frac = if (p != null && !p.finished) p.fraction else 0f
            Card(m.name, null, m.poster, m.file, frac) { App.playMovie(this, m) }
        }

        // Banner principal
        when {
            continueCards.isNotEmpty() -> showHero("SEGUIR VIENDO", continueCards[0], "▶  Continuar")
            seriesCards.isNotEmpty() -> showHero("SERIES", seriesCards[0], "▶  Ver")
            else -> showHero("PELÍCULAS", movieCards[0], "▶  Ver")
        }

        if (continueCards.isNotEmpty()) addRow("Seguir viendo", continueCards)
        if (seriesCards.isNotEmpty()) addRow("Series", seriesCards)
        if (movieCards.isNotEmpty()) addRow("Películas", movieCards)
    }

    private fun seriesInfo(s: Series): String =
        if (s.seasons.size > 1) "${s.seasons.size} temporadas" else "${s.allEpisodes.size} episodios"

    private fun buildContinue(lib: Library): List<Card> {
        val entries = mutableListOf<Pair<Long, Card>>()
        for (s in lib.series) {
            val last = store.lastEpisode(s.id) ?: continue
            val next = App.nextFor(store, s) ?: continue
            val ep = s.allEpisodes[next.first]
            val p = next.second
            val time = store.progress(last)?.time ?: 0L
            val frac = if (p != null && !p.finished) p.fraction else 0f
            entries += Pair(time, Card(s.name, App.episodeLabel(s, ep), s.poster, ep.file, frac) {
                App.playSeries(this, s, next.first)
            })
        }
        for (m in lib.movies) {
            val p = store.progress(m.file.absolutePath) ?: continue
            if (p.finished || p.position < 10_000) continue
            entries += Pair(p.time, Card(m.name, "Película", m.poster, m.file, p.fraction) { App.playMovie(this, m) })
        }
        return entries.sortedByDescending { it.first }.map { it.second }
    }

    private fun showHero(label: String, card: Card, button: String) {
        hero.visibility = View.VISIBLE
        heroLabel.text = label
        heroTitle.text = card.title
        heroSub.text = card.subtitle ?: ""
        heroSub.visibility = if (card.subtitle.isNullOrEmpty()) View.GONE else View.VISIBLE
        btnHeroPlay.text = button
        btnHeroPlay.setOnClickListener { card.onClick() }
        val image = if (card.video == null) card.poster else null
        ImageLoader.load(heroImage, image, card.video, App.dp(this, 480))
    }

    private fun addRow(title: String, cards: List<Card>) {
        val row = LayoutInflater.from(this).inflate(R.layout.row_section, sections, false)
        row.findViewById<TextView>(R.id.rowTitle).text = title
        val list = row.findViewById<RecyclerView>(R.id.rowList)
        list.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        list.isNestedScrollingEnabled = false
        list.adapter = PosterAdapter(cards)
        sections.addView(row)
    }
}
