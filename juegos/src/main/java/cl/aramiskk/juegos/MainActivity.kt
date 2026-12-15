package cl.aramiskk.juegos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var footer: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val root = FrameLayout(c).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(58, 40, 130), Color.rgb(30, 20, 70))
            )
        }

        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = Ui.dp(c, 24)
            setPadding(p, p, p, p)
        }
        col.addView(Ui.label(c, "Juegos de la Familia", 34f, Ui.YELLOW, true).apply { gravity = Gravity.CENTER })

        val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(card("🏇", "Carrera de\ncaballos", Color.rgb(239, 98, 68)) {
            startActivity(Intent(c, ModeActivity::class.java))
        })
        row.addView(card("🔍", "¿Quién es?", Color.rgb(59, 130, 246)) {
            startActivity(Intent(c, WhoActivity::class.java))
        })
        row.addView(card("🎨", "Colorear\nfotos", Color.rgb(34, 177, 94)) {
            startActivity(Intent(c, ColorPickActivity::class.java))
        })
        col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = Ui.dp(c, 18)
            bottomMargin = Ui.dp(c, 12)
        })

        footer = Ui.label(c, "", 15f, Color.rgb(200, 195, 235)).apply { gravity = Gravity.CENTER }
        col.addView(footer)
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val gear = TextView(c).apply {
            text = "⚙"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = Ui.rounded(Color.argb(60, 255, 255, 255), Ui.dp(c, 26).toFloat())
            setOnClickListener {
                Ui.parentGate(c) { startActivity(Intent(c, SettingsActivity::class.java)) }
            }
        }
        root.addView(gear, FrameLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52), Gravity.TOP or Gravity.END).apply {
            setMargins(0, Ui.dp(c, 16), Ui.dp(c, 16), 0)
        })
        setContentView(root)

        askPermissions()
        Updater.check(this)
    }

    private fun card(emoji: String, title: String, color: Int, onClick: () -> Unit): LinearLayout {
        val c = this
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.rounded(color, Ui.dp(c, 28).toFloat(), Ui.dp(c, 4), Color.argb(90, 255, 255, 255))
            addView(TextView(c).apply {
                text = emoji
                textSize = 72f
                gravity = Gravity.CENTER
            })
            addView(TextView(c).apply {
                text = title
                textSize = 24f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            isClickable = true
            setOnClickListener {
                animate().scaleX(0.95f).scaleY(0.95f).setDuration(70).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(70).start()
                    onClick()
                }.start()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                val m = Ui.dp(c, 10)
                setMargins(m, m, m, m)
            }
        }
    }

    private fun needed(): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun hasPermissions(): Boolean =
        Build.VERSION.SDK_INT < 23 || needed().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun askPermissions() {
        if (!hasPermissions() && Build.VERSION.SDK_INT >= 23) requestPermissions(needed(), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
        refresh()
    }

    private fun refresh() {
        if (!hasPermissions()) {
            footer.text = "La app necesita permiso para ver las fotos de la familia."
            return
        }
        Thread {
            val people = Family.load()
            runOnUiThread {
                footer.text = if (people.isEmpty()) {
                    "Para jugar con la familia, copia fotos a la carpeta JuegosFamilia/Fotos de la tablet."
                } else {
                    "Familia: " + people.joinToString(", ") { it.name }
                }
            }
        }.start()
    }
}
