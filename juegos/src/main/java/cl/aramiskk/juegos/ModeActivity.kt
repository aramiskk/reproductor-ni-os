package cl.aramiskk.juegos

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Elegir el modo de juego de los caballos. */
class ModeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(c, 16)
            setPadding(p, p, p, p)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(90, 160, 230), Color.rgb(60, 130, 70)))
        }
        val top = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.button(c, "◀", Color.argb(90, 255, 255, 255), Color.WHITE, 20f) { finish() })
        top.addView(Ui.label(c, "  ¿A qué quieres jugar?", 30f, Color.WHITE, true))
        col.addView(top)

        val modes = listOf(
            Triple(GameMode.CLASSIC, "🏆", "Clásico" to "Carrera contra la tablet, con premiación"),
            Triple(GameMode.TIME_TRIAL, "⏱️", "Contrarreloj" to "Corre solo y bate tu récord"),
            Triple(GameMode.DUEL, "👫", "2 jugadores" to "Duelo en la misma tablet"),
            Triple(GameMode.OBSTACLES, "🚧", "Obstáculos" to "Salta las vallas a tiempo"),
            Triple(GameMode.RUNNER, "🏃", "Galope sin fin" to "Esquiva, salta y junta herraduras")
        )
        val colors = intArrayOf(Color.rgb(234, 88, 12), Color.rgb(37, 99, 235), Color.rgb(219, 39, 119), Color.rgb(22, 163, 74), Color.rgb(124, 58, 237))
        var row: LinearLayout? = null
        modes.forEachIndexed { i, (mode, emoji, texts) ->
            if (i == 0 || i == 3) {
                val r = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                row = r
                col.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(c, 8) })
            }
            val card = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = Ui.rounded(colors[i], Ui.dp(c, 24).toFloat(), Ui.dp(c, 3), Color.argb(100, 255, 255, 255))
                addView(TextView(c).apply { text = emoji; textSize = 46f; gravity = Gravity.CENTER })
                addView(TextView(c).apply {
                    text = texts.first; textSize = 24f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                })
                addView(TextView(c).apply {
                    text = texts.second; textSize = 14f; setTextColor(Color.argb(230, 255, 255, 255)); gravity = Gravity.CENTER
                })
                val p = Ui.dp(c, 8)
                setPadding(p, p, p, p)
                setOnClickListener {
                    startActivity(Intent(c, RaceSetupActivity::class.java).putExtra(RaceSetupActivity.EXTRA_MODE, mode.name))
                }
            }
            row?.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                val m = Ui.dp(c, 6); setMargins(m, m, m, m)
            })
        }
        setContentView(col)
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }
}
