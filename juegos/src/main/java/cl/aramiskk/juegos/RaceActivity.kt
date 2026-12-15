package cl.aramiskk.juegos

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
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

class RaceActivity : AppCompatActivity(), RaceView.Listener {
    companion object {
        const val EXTRA_PLAYER = "player"
    }

    private lateinit var root: FrameLayout
    private lateinit var loading: TextView
    private var raceView: RaceView? = null
    private lateinit var sfx: Sfx
    private lateinit var voice: Voice
    private lateinit var horses: List<HorseCfg>
    private var playerIdx = 0
    private var done = false
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        horses = GameSettings.horses(this)
        playerIdx = intent.getIntExtra(EXTRA_PLAYER, 0).coerceIn(0, horses.size - 1)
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
        Thread {
            val assets = try {
                RaceAssets(w, h, horses, playerIdx, track)
            } catch (t: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (assets == null) {
                    loading.text = "No se pudo preparar la carrera."
                    return@runOnUiThread
                }
                val v = RaceView(this, horses, playerIdx, diff, assets, track, race, sfx, voice, this)
                raceView = v
                root.removeView(loading)
                root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }.start()
    }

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
        if (!done && raceView != null && dialog == null) {
            raceView?.paused = true
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (!done && raceView != null && dialog == null) onPauseRequested()
    }

    override fun onDestroy() {
        raceView?.release()
        sfx.release()
        voice.release()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (done || raceView == null) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else onPauseRequested()
    }

    override fun onPauseRequested() {
        val v = raceView ?: return
        v.paused = true
        dialog = AlertDialog.Builder(this)
            .setTitle("Pausa")
            .setCancelable(false)
            .setPositiveButton("Seguir corriendo") { _, _ ->
                dialog = null
                v.paused = false
            }
            .setNegativeButton("Salir") { _, _ ->
                dialog = null
                finish()
            }
            .show()
    }

    // ---------------- Final ----------------

    override fun onRaceDone(order: List<Int>) {
        done = true
        val photo = if (order.firstOrNull() == playerIdx) findPhoto() else null
        if (photo != null) showPhoto(photo, order) else showResults(order)
    }

    /** Foto de la premiación: JuegosFamilia/Premiacion.jpg o una carpeta JuegosFamilia/Premiacion con varias. */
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

    private fun showPhoto(file: File, order: List<Int>) {
        val o = overlay()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val p = Ui.dp(this@RaceActivity, 16)
            setPadding(p, p, p, p)
        }
        col.addView(Ui.label(this, "🏆 ¡Felicitaciones, campeón! 🏆", 30f, Ui.YELLOW, true).apply { gravity = Gravity.CENTER })
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            val p = Ui.dp(this@RaceActivity, 6)
            setPadding(p, p, p, p)
            background = Ui.rounded(Color.rgb(250, 196, 40), Ui.dp(this@RaceActivity, 10).toFloat())
        }
        col.addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0, 1f).apply {
            topMargin = Ui.dp(this@RaceActivity, 10); bottomMargin = Ui.dp(this@RaceActivity, 10)
        })
        col.addView(Ui.button(this, "Ver resultados  ▶") {
            root.removeView(o)
            showResults(order)
        })
        o.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Thread {
            val bmp = Family.decode(file, 1280)
            runOnUiThread { if (bmp != null) img.setImageBitmap(bmp) }
        }.start()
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
        val scroll = ScrollView(c).apply { addView(list) }
        row.addView(scroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.2f))

        val buttons = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val pos = order.indexOf(playerIdx) + 1
        buttons.addView(Ui.label(c, if (pos == 1) "¡Ganaste!" else "Llegaste ${pos}º", 30f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        val actions: List<Triple<String, Int, () -> Unit>> = listOf(
            Triple("🔁  Otra carrera", Ui.YELLOW, {
                startActivity(Intent(c, RaceActivity::class.java).putExtra(EXTRA_PLAYER, playerIdx)); finish()
            }),
            Triple("🐴  Cambiar caballo", Color.rgb(96, 165, 250), { finish() }),
            Triple("🏠  Menú", Color.rgb(196, 181, 253), {
                startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish()
            })
        )
        actions.forEach { (label, color, action) ->
            val b = Ui.button(c, label, color) { action() }
            buttons.addView(b, LinearLayout.LayoutParams(Ui.dp(c, 280), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(c, 12)
            })
        }
        row.addView(buttons, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        o.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
