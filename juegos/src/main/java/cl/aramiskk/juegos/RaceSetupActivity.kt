package cl.aramiskk.juegos

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Elegir caballo (y dificultad). En 2 jugadores eligen los dos. */
class RaceSetupActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_MODE = "mode"
    }

    private lateinit var horses: List<HorseCfg>
    private lateinit var mode: GameMode
    private lateinit var title: TextView
    private val images = ArrayList<ImageView>()
    private val cards = ArrayList<View>()
    private val chips = ArrayList<TextView>()
    private var first = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        horses = GameSettings.horses(this)
        mode = try { GameMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: "CLASSIC") } catch (e: Exception) { GameMode.CLASSIC }
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = Ui.dp(c, 16)
            setPadding(p, p, p, p)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(90, 160, 230), Color.rgb(60, 130, 70)))
        }
        val top = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.button(c, "◀", Color.argb(90, 255, 255, 255), Color.WHITE, 20f) { finish() })
        title = Ui.label(c, "", 28f, Color.WHITE, true)
        top.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = Ui.dp(c, 12) })
        if (mode == GameMode.CLASSIC || mode == GameMode.OBSTACLES) {
            val diff = GameSettings.difficulty(c)
            listOf("Fácil", "Normal", "Difícil").forEachIndexed { i, s ->
                val chip = Ui.button(c, s, Color.WHITE, Ui.TEXT_DARK, 16f) { selectDifficulty(i) }
                chips += chip
                top.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = Ui.dp(c, 6)
                })
            }
            selectDifficulty(diff)
        }
        col.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        updateTitle()

        val perRow = if (horses.size > 4) (horses.size + 1) / 2 else horses.size
        var row: LinearLayout? = null
        horses.forEachIndexed { i, h ->
            if (i % perRow == 0) {
                val r = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                row = r
                col.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(c, 8) })
            }
            row?.addView(card(i, h), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                val m = Ui.dp(c, 6); setMargins(m, m, m, m)
            })
        }
        if (horses.size % perRow != 0) repeat(perRow - horses.size % perRow) { row?.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f)) }
        setContentView(col)

        Thread {
            val size = Ui.dp(c, 110)
            val bmps: List<Bitmap> = horses.map { HorseArt.front(it, size) }
            runOnUiThread { bmps.forEachIndexed { i, b -> images.getOrNull(i)?.setImageBitmap(b) } }
        }.start()
    }

    private fun updateTitle() {
        title.text = when {
            mode != GameMode.DUEL -> "Elige tu caballo"
            first < 0 -> "Jugador 1: elige tu caballo"
            else -> "Jugador 2: elige tu caballo"
        }
        title.setTextColor(if (mode == GameMode.DUEL) (if (first < 0) Color.rgb(191, 219, 254) else Color.rgb(254, 202, 202)) else Color.WHITE)
    }

    private fun card(i: Int, h: HorseCfg): LinearLayout {
        val c = this
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.rounded(Color.argb(200, 30, 24, 70), Ui.dp(c, 20).toFloat(), Ui.dp(c, 3), h.silks1)
            val img = ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            images += img
            addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            val name = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            name.addView(TextView(c).apply {
                text = h.number.toString()
                textSize = 18f
                setTextColor(HorseArt.numberFg(h.number))
                gravity = Gravity.CENTER
                minWidth = Ui.dp(c, 30)
                background = GradientDrawable().apply { setColor(HorseArt.numberBg(h.number)); cornerRadius = Ui.dp(c, 4).toFloat() }
            })
            name.addView(Ui.label(c, "  " + h.name, 18f, Color.WHITE, true))
            addView(name)
            val p = Ui.dp(c, 8)
            setPadding(p, p, p, p)
            cards += this
            setOnClickListener { pick(i) }
        }
    }

    private fun pick(i: Int) {
        if (mode == GameMode.DUEL) {
            if (first < 0) {
                first = i
                cards[i].alpha = 0.35f
                cards[i].isEnabled = false
                updateTitle()
                return
            }
            if (i == first) return
            start(first, i)
            return
        }
        start(i, -1)
    }

    private fun start(p1: Int, p2: Int) {
        startActivity(
            Intent(this, RaceActivity::class.java)
                .putExtra(RaceActivity.EXTRA_MODE, mode.name)
                .putExtra(RaceActivity.EXTRA_PLAYER, p1)
                .putExtra(RaceActivity.EXTRA_PLAYER2, p2)
        )
        if (mode == GameMode.DUEL) {
            cards.getOrNull(first)?.let { it.alpha = 1f; it.isEnabled = true }
            first = -1
            updateTitle()
        }
    }

    private fun selectDifficulty(i: Int) {
        GameSettings.setDifficulty(this, i)
        chips.forEachIndexed { k, chip ->
            chip.background = Ui.rounded(if (k == i) Ui.YELLOW else Color.argb(110, 255, 255, 255), Ui.dp(this, 30).toFloat())
            chip.setTextColor(if (k == i) Ui.TEXT_DARK else Color.WHITE)
        }
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }
}
