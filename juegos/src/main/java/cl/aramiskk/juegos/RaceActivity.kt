package cl.aramiskk.juegos

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.Locale

class RaceActivity : AppCompatActivity(), RaceView.Listener {
    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_PLAYER = "player"
        const val EXTRA_PLAYER2 = "player2"
    }

    private lateinit var root: FrameLayout
    private lateinit var loading: TextView
    private var raceView: RaceView? = null
    private var duelView: DuelView? = null
    private lateinit var sfx: Sfx
    private lateinit var voice: Voice
    private lateinit var all: List<HorseCfg>
    private lateinit var horses: List<HorseCfg>
    private lateinit var mode: GameMode
    private var p1 = 0
    private var p2 = -1
    private var playerIdx = 0
    private var done = false
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        all = GameSettings.horses(this)
        mode = try { GameMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: "CLASSIC") } catch (e: Exception) { GameMode.CLASSIC }
        p1 = intent.getIntExtra(EXTRA_PLAYER, 0).coerceIn(0, all.size - 1)
        p2 = intent.getIntExtra(EXTRA_PLAYER2, -1)
        when (mode) {
            GameMode.CLASSIC, GameMode.OBSTACLES -> { horses = all; playerIdx = p1 }
            GameMode.TIME_TRIAL, GameMode.RUNNER -> { horses = listOf(all[p1]); playerIdx = 0 }
            GameMode.DUEL -> {
                val second = if (p2 in all.indices && p2 != p1) p2 else (p1 + 1) % all.size
                horses = listOf(all[p1], all[second]); playerIdx = 0
            }
        }
        sfx = Sfx(this)
        voice = Voice(this)

        root = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        loading = Ui.label(this, "Preparando la carrera…", 26f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        root.addView(loading, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        root.post { prepare() }
    }

    private fun prepare() {
        val w = root.width
        val h = root.height
        val track = GameSettings.trackName(this)
        val race = GameSettings.raceName(this)
        val diff = GameSettings.difficulty(this)
        val best = GameSettings.bestTime(this, horses[playerIdx].name)
        val bestRun = GameSettings.bestRun(this)
        val ghost = if (mode == GameMode.TIME_TRIAL) GameSettings.ghost(this, horses[playerIdx].name) else ""
        Thread {
            val assets = try {
                RaceAssets(w, h, horses, playerIdx, track, mode)
            } catch (t: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (assets == null) {
                    loading.text = "No se pudo preparar la carrera."
                    return@runOnUiThread
                }
                val v: View = if (mode == GameMode.DUEL) {
                    DuelView(this, horses, assets, sfx, voice, { winner -> onDuelDone(winner) }, { onPauseRequested() }).also { duelView = it }
                } else {
                    RaceView(this, mode, horses, playerIdx, diff, assets, track, race, best, bestRun, ghost, sfx, voice, this).also { raceView = it }
                }
                root.removeView(loading)
                root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }.start()
    }

    private fun setPaused(p: Boolean) {
        raceView?.paused = p
        duelView?.paused = p
    }

    private val started get() = raceView != null || duelView != null

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) Ui.immersive(this)
    }

    override fun onPause() {
        super.onPause()
        if (!done && started && dialog == null) setPaused(true)
    }

    override fun onRestart() {
        super.onRestart()
        if (!done && started && dialog == null) onPauseRequested()
    }

    override fun onDestroy() {
        raceView?.release()
        duelView?.release()
        sfx.release()
        voice.release()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (done || !started) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else onPauseRequested()
    }

    override fun onPauseRequested() {
        if (!started) return
        setPaused(true)
        dialog = AlertDialog.Builder(this)
            .setTitle("Pausa")
            .setCancelable(false)
            .setPositiveButton("Seguir jugando") { _, _ ->
                dialog = null
                setPaused(false)
            }
            .setNegativeButton("Salir") { _, _ ->
                dialog = null
                finish()
            }
            .show()
    }

    // ---------------- Final ----------------

    override fun onRaceDone(result: RaceResult) {
        done = true
        when (mode) {
            GameMode.CLASSIC, GameMode.OBSTACLES -> {
                val photo = findPhoto()
                if (photo != null) showPhoto(photo) { showResults(result.order) } else showResults(result.order)
            }
            GameMode.TIME_TRIAL -> {
                val name = horses[playerIdx].name
                val best = GameSettings.bestTime(this, name)
                val record = best <= 0f || result.seconds < best
                if (record) {
                    GameSettings.setBestTime(this, name, result.seconds)
                    GameSettings.setGhost(this, name, result.ghost)
                }
                showSummary(
                    "⏱️ " + String.format(Locale.US, "%.1f segundos", result.seconds),
                    if (record) "🏆 ¡Nuevo récord con $name! Tu caballo fantasma correrá contigo la próxima vez" else "Récord de $name: " + String.format(Locale.US, "%.1f s", best)
                )
            }
            GameMode.RUNNER -> {
                val best = GameSettings.bestRun(this)
                val record = result.meters > best
                if (record) GameSettings.setBestRun(this, result.meters)
                showSummary(
                    "🏃 ${result.meters} metros   🧲 ${result.shoes} herraduras",
                    if (record) "🏆 ¡Nuevo récord!" else "Récord: $best metros"
                )
            }
            GameMode.DUEL -> {}
        }
    }

    private fun onDuelDone(winner: Int) {
        done = true
        showSummary("🥇 ¡Ganó el Jugador ${winner + 1}!", "con ${horses[winner].name}")
    }

    /** Foto del final: JuegosFamilia/Premiacion.jpg o una carpeta JuegosFamilia/Premiacion con varias. */
    private fun findPhoto(): File? {
        val dir = Family.root
        val exts = listOf("jpg", "jpeg", "png", "webp")
        for (e in exts) {
            listOf("Premiacion", "premiacion", "Premiación", "premiación").forEach { n ->
                val f = File(dir, "$n.$e")
                if (f.isFile) return f
            }
        }
        val folder = listOf("Premiacion", "premiacion", "Premiación").map { File(dir, it) }.firstOrNull { it.isDirectory }
        val imgs = folder?.listFiles()?.filter { it.isFile && it.extension.lowercase() in exts }
        return imgs?.randomOrNull()
    }

    private fun overlay(): FrameLayout {
        val o = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(235, 20, 16, 50))
            isClickable = true
        }
        root.addView(o, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        o.alpha = 0f
        o.animate().alpha(1f).setDuration(350).start()
        return o
    }

    private fun showPhoto(file: File, next: () -> Unit) {
        val o = overlay()
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val p = Ui.dp(c, 16)
            setPadding(p, p, p, p)
        }
        col.addView(Ui.label(c, "🏆 ¡Felicitaciones! 🏆", 30f, Ui.YELLOW, true).apply { gravity = Gravity.CENTER })
        val img = ImageView(c).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            val p = Ui.dp(c, 6)
            setPadding(p, p, p, p)
            background = Ui.rounded(Color.rgb(250, 196, 40), Ui.dp(c, 10).toFloat())
        }
        col.addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0, 1f).apply {
            topMargin = Ui.dp(c, 10); bottomMargin = Ui.dp(c, 10)
        })
        col.addView(Ui.button(c, "Ver resultados  ▶") {
            root.removeView(o)
            next()
        })
        o.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Thread {
            val bmp = Family.decode(file, 1280)
            runOnUiThread { if (bmp != null) img.setImageBitmap(bmp) }
        }.start()
    }

    private fun buttons(c: AppCompatActivity): LinearLayout {
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val actions: List<Triple<String, Int, () -> Unit>> = listOf(
            Triple("🔁  Otra vez", Ui.YELLOW, {
                startActivity(Intent(c, RaceActivity::class.java)
                    .putExtra(EXTRA_MODE, mode.name).putExtra(EXTRA_PLAYER, p1).putExtra(EXTRA_PLAYER2, p2))
                finish()
            }),
            Triple("🐴  Cambiar caballo", Color.rgb(96, 165, 250), { finish() }),
            Triple("🎮  Otro modo", Color.rgb(134, 239, 172), {
                startActivity(Intent(c, ModeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish()
            }),
            Triple("🏠  Menú", Color.rgb(196, 181, 253), {
                startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish()
            })
        )
        actions.forEach { (label, color, action) ->
            box.addView(Ui.button(c, label, color) { action() }, LinearLayout.LayoutParams(Ui.dp(c, 280), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(c, 10)
            })
        }
        return box
    }

    private fun showSummary(big: String, small: String) {
        val o = overlay()
        val c = this
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = Ui.dp(c, 24)
            setPadding(p, p, p, p)
        }
        val info = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        info.addView(Ui.label(c, big, 32f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        info.addView(Ui.label(c, small, 24f, Ui.YELLOW, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(c, 12) })
        row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f))
        row.addView(buttons(c), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        o.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun showResults(order: List<Int>) {
        val o = overlay()
        val c = this
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            val p = Ui.dp(c, 20)
            setPadding(p, p, p, p)
        }
        val list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        list.addView(Ui.label(c, "Resultados", 28f, Ui.YELLOW, true))
        order.forEachIndexed { pos, idx ->
            val h = horses[idx]
            val line = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val p = Ui.dp(c, 8)
                setPadding(p, p / 2, p, p / 2)
                if (idx == playerIdx) background = Ui.rounded(Color.argb(70, 255, 201, 60), Ui.dp(c, 10).toFloat())
            }
            val medal = when (pos) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${pos + 1}º" }
            line.addView(Ui.label(c, medal, 22f, Color.WHITE, true).apply { minWidth = Ui.dp(c, 48) })
            line.addView(TextView(c).apply {
                text = h.number.toString()
                textSize = 18f
                setTextColor(HorseArt.numberFg(h.number))
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(HorseArt.numberBg(h.number)); cornerRadius = Ui.dp(c, 4).toFloat() }
                minWidth = Ui.dp(c, 34)
            })
            line.addView(Ui.label(c, "   " + h.name + if (idx == playerIdx) "  (tú)" else "", 20f, Color.WHITE, idx == playerIdx))
            list.addView(line)
        }
        row.addView(ScrollView(c).apply { addView(list) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.2f))
        val right = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val pos = order.indexOf(playerIdx) + 1
        right.addView(Ui.label(c, if (pos == 1) "¡Ganaste!" else "Llegaste ${pos}º", 30f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        right.addView(buttons(c))
        row.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        o.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
