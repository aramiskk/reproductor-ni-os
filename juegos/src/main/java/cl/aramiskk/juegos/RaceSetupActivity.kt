package cl.aramiskk.juegos

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Elegir caballo y dificultad. */
class RaceSetupActivity : AppCompatActivity() {
    private lateinit var horses: List<HorseCfg>
    private val images = ArrayList<ImageView>()
    private val chips = ArrayList<TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        horses = GameSettings.horses(this)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = Ui.dp(c, 16)
            setPadding(p, p, p, p)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(90, 160, 230), Color.rgb(60, 130, 70)))
        }
        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(Ui.button(c, "◀", Color.argb(90, 255, 255, 255), Color.WHITE, 20f) { finish() })
        top.addView(Ui.label(c, "  Elige tu caballo", 30f, Color.WHITE, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val diff = GameSettings.difficulty(c)
        listOf("Fácil", "Normal", "Difícil").forEachIndexed { i, s ->
            val chip = Ui.button(c, s, Color.WHITE, Ui.TEXT_DARK, 16f) { selectDifficulty(i) }
            chips += chip
            top.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = Ui.dp(c, 6)
            })
        }
        col.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        selectDifficulty(diff)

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
        if (horses.size % perRow != 0) {
            repeat(perRow - horses.size % perRow) {
                row?.addView(android.view.View(c), LinearLayout.LayoutParams(0, 1, 1f))
            }
        }
        setContentView(col)

        Thread {
            val size = Ui.dp(c, 110)
            val bmps: List<Bitmap> = horses.map { HorseArt.front(it, size) }
            runOnUiThread { bmps.forEachIndexed { i, b -> images.getOrNull(i)?.setImageBitmap(b) } }
        }.start()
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
            val name = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            name.addView(TextView(c).apply {
                text = h.number.toString()
                textSize = 18f
                setTextColor(HorseArt.numberFg(h.number))
                gravity = Gravity.CENTER
                minWidth = Ui.dp(c, 30)
                background = GradientDrawable().apply { setColor(HorseArt.numberBg(h.number)); cornerRadius = Ui.dp(c, 4).toFloat() }
            })
            name.addView(Ui.label(c, "  " + h.name, 19f, Color.WHITE, true))
            addView(name)
            val p = Ui.dp(c, 8)
            setPadding(p, p, p, p)
            isClickable = true
            setOnClickListener {
                animate().scaleX(0.93f).scaleY(0.93f).setDuration(80).withEndAction {
                    scaleX = 1f; scaleY = 1f
                    startActivity(Intent(c, RaceActivity::class.java).putExtra(RaceActivity.EXTRA_PLAYER, i))
                }.start()
            }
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
