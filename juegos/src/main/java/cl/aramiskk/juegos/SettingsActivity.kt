package cl.aramiskk.juegos

import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Ajustes para adultos: caballos, nombres, dificultad y fotos. */
class SettingsActivity : AppCompatActivity() {
    private lateinit var horses: MutableList<HorseCfg>
    private lateinit var horsesBox: LinearLayout
    private lateinit var trackEdit: EditText
    private lateinit var raceEdit: EditText

    private val MANES = intArrayOf(
        Color.rgb(40, 25, 15), Color.rgb(20, 20, 20), Color.rgb(90, 40, 20), Color.rgb(200, 170, 120),
        Color.rgb(250, 235, 200), Color.rgb(230, 230, 230), Color.rgb(140, 140, 140)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        horses = GameSettings.horses(this)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(c, 18)
            setPadding(p, p, p, p)
        }
        val top = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.button(c, "◀  Listo", Ui.YELLOW, Ui.TEXT_DARK, 17f) { finish() })
        top.addView(Ui.label(c, "   Ajustes para adultos", 26f, Color.WHITE, true))
        col.addView(top)

        section(col, "Hipódromo")
        trackEdit = edit(col, "Nombre del hipódromo (aparece en el arco de meta)", GameSettings.trackName(c))
        raceEdit = edit(col, "Nombre del clásico", GameSettings.raceName(c))

        section(col, "Juego")
        chipRow(col, "Dificultad de la carrera", listOf("Fácil", "Normal", "Difícil"), GameSettings.difficulty(c)) { GameSettings.setDifficulty(c, it) }
        val speeds = listOf(2.5f, 1.5f, 0.9f)
        val cur = speeds.indexOfFirst { kotlin.math.abs(it - GameSettings.revealSeconds(c)) < 0.05f }.coerceAtLeast(0)
        chipRow(col, "Velocidad de ¿Quién es?", listOf("Lento", "Normal", "Rápido"), cur) { GameSettings.setRevealSeconds(c, speeds[it]) }
        chipRow(col, "Voz del narrador", listOf("Sí", "No"), if (GameSettings.voiceOn(c)) 0 else 1) { GameSettings.setVoiceOn(c, it == 0) }

        section(col, "Fotos")
        val people = Family.load()
        col.addView(Ui.label(c,
            "Carpeta de fotos: ${Family.photosDir.absolutePath}\n" +
                    (if (people.isEmpty()) "Todavía no hay fotos." else "Personas: " + people.joinToString(", ") { it.name }) +
                    "\nFoto del final de la carrera: ${Family.root.absolutePath}/Premiacion.jpg" +
                    "\nLos dibujos se guardan en: ${Family.drawingsDir.absolutePath}",
            15f, Color.rgb(210, 205, 240)))

        section(col, "Versión")
        val ver = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ver.addView(Ui.label(c, "Versión instalada: ${Updater.currentName(c)}   ", 16f, Color.WHITE))
        ver.addView(Ui.button(c, "Buscar actualización", Ui.YELLOW, Ui.TEXT_DARK, 15f) { Updater.check(c, manual = true) })
        col.addView(ver)

        section(col, "Caballos")
        horsesBox = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(horsesBox)
        val actions = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.button(c, "+ Agregar caballo", Ui.YELLOW, Ui.TEXT_DARK, 16f) {
            if (horses.size < GameSettings.MAX_HORSES) {
                val n = horses.size + 1
                horses += HorseCfg("Caballo $n", n, Ui.COAT_COLORS[n % Ui.COAT_COLORS.size], MANES[0], Ui.KID_COLORS[n % 10], Color.WHITE, Pattern.PLAIN, Ui.KID_COLORS[n % 10])
                rebuildHorses()
            }
        })
        actions.addView(Ui.button(c, "Restaurar caballos de ejemplo", Color.argb(90, 255, 255, 255), Color.WHITE, 16f) {
            horses = GameSettings.defaults()
            rebuildHorses()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.dp(c, 10) })
        col.addView(actions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(c, 10) })

        setContentView(ScrollView(c).apply { setBackgroundColor(Ui.BG); addView(col) })
        rebuildHorses()
    }

    override fun onPause() {
        super.onPause()
        GameSettings.setTrackName(this, trackEdit.text.toString().trim().ifEmpty { "Gran Hipódromo" })
        GameSettings.setRaceName(this, raceEdit.text.toString().trim().ifEmpty { "Clásico Campeones" })
        GameSettings.saveHorses(this, horses)
    }

    private fun section(col: LinearLayout, title: String) {
        col.addView(Ui.label(this, title, 22f, Ui.YELLOW, true), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(this@SettingsActivity, 18) })
    }

    private fun edit(col: LinearLayout, hint: String, value: String): EditText {
        col.addView(Ui.label(this, hint, 14f, Color.rgb(210, 205, 240)))
        val e = EditText(this).apply {
            setText(value)
            setTextColor(Color.WHITE)
            textSize = 18f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        col.addView(e, LinearLayout.LayoutParams(Ui.dp(this, 420), ViewGroup.LayoutParams.WRAP_CONTENT))
        return e
    }

    private fun chipRow(col: LinearLayout, title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(Ui.label(this, title, 16f, Color.WHITE), LinearLayout.LayoutParams(Ui.dp(this, 230), ViewGroup.LayoutParams.WRAP_CONTENT))
        val chips = ArrayList<TextView>()
        fun paint(sel: Int) = chips.forEachIndexed { i, t ->
            t.background = Ui.rounded(if (i == sel) Ui.YELLOW else Color.argb(60, 255, 255, 255), Ui.dp(this, 20).toFloat())
            t.setTextColor(if (i == sel) Ui.TEXT_DARK else Color.WHITE)
        }
        labels.forEachIndexed { i, l ->
            val t = Ui.button(this, l, Color.WHITE, Ui.TEXT_DARK, 15f) { onPick(i); paint(i) }
            chips += t
            row.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.dp(this@SettingsActivity, 6) })
        }
        paint(selected)
        col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(this@SettingsActivity, 8) })
    }

    private fun rebuildHorses() {
        horsesBox.removeAllViews()
        horses.forEachIndexed { i, h -> horsesBox.addView(horseEditor(i, h)) }
    }

    private fun horseEditor(i: Int, h: HorseCfg): View {
        val c = this
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.rounded(Ui.SURFACE, Ui.dp(c, 16).toFloat())
            val p = Ui.dp(c, 12)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(c, 10) }
        }
        val preview = ImageView(c)
        fun refresh() = preview.setImageBitmap(HorseArt.rear(h, 0, Ui.dp(c, 110)))
        refresh()
        val left = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        left.addView(preview, LinearLayout.LayoutParams(Ui.dp(c, 110), Ui.dp(c, 138)))
        if (horses.size > 2) left.addView(Ui.button(c, "Quitar", Color.rgb(239, 68, 68), Color.WHITE, 14f) {
            horses.removeAt(i); rebuildHorses()
        })
        card.addView(left)

        val right = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(c, 12)
            setPadding(p, 0, 0, 0)
        }
        val names = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        names.addView(Ui.label(c, "Nombre", 14f, Color.rgb(210, 205, 240)))
        names.addView(EditText(c).apply {
            setText(h.name); setTextColor(Color.WHITE); textSize = 18f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            addTextChangedListener(watch { h.name = it.ifEmpty { "Caballo" } })
        }, LinearLayout.LayoutParams(Ui.dp(c, 220), ViewGroup.LayoutParams.WRAP_CONTENT))
        names.addView(Ui.label(c, "   Número", 14f, Color.rgb(210, 205, 240)))
        names.addView(EditText(c).apply {
            setText(h.number.toString()); setTextColor(Color.WHITE); textSize = 18f
            inputType = InputType.TYPE_CLASS_NUMBER
            addTextChangedListener(watch { s -> s.toIntOrNull()?.let { if (it in 1..99) { h.number = it; refresh() } } })
        }, LinearLayout.LayoutParams(Ui.dp(c, 70), ViewGroup.LayoutParams.WRAP_CONTENT))
        right.addView(names)

        right.addView(swatches("Pelaje", Ui.COAT_COLORS, h.coat) { h.coat = it; refresh() })
        right.addView(swatches("Crin y cola", MANES, h.mane) { h.mane = it; refresh() })
        right.addView(swatches("Camiseta 1", Ui.KID_COLORS, h.silks1) { h.silks1 = it; refresh() })
        right.addView(swatches("Camiseta 2", Ui.KID_COLORS, h.silks2) { h.silks2 = it; refresh() })
        right.addView(swatches("Casco", Ui.KID_COLORS, h.cap) { h.cap = it; refresh() })
        val pat = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        pat.addView(Ui.label(c, "Diseño", 14f, Color.rgb(210, 205, 240)), LinearLayout.LayoutParams(Ui.dp(c, 90), ViewGroup.LayoutParams.WRAP_CONTENT))
        val chips = ArrayList<TextView>()
        fun paintChips() = chips.forEachIndexed { k, t ->
            t.background = Ui.rounded(if (k == h.pattern) Ui.YELLOW else Color.argb(60, 255, 255, 255), Ui.dp(c, 16).toFloat())
            t.setTextColor(if (k == h.pattern) Ui.TEXT_DARK else Color.WHITE)
        }
        Pattern.NAMES.forEachIndexed { k, n ->
            val t = Ui.button(c, n, Color.WHITE, Ui.TEXT_DARK, 13f) { h.pattern = k; paintChips(); refresh() }
            t.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6))
            chips += t
            pat.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.dp(c, 4) })
        }
        paintChips()
        right.addView(pat)
        card.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return card
    }

    private fun swatches(title: String, colors: IntArray, selected: Int, onPick: (Int) -> Unit): View {
        val c = this
        val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(Ui.label(c, title, 14f, Color.rgb(210, 205, 240)), LinearLayout.LayoutParams(Ui.dp(c, 90), ViewGroup.LayoutParams.WRAP_CONTENT))
        val views = ArrayList<View>()
        var sel = selected
        fun paint() = views.forEachIndexed { i, v ->
            v.background = Ui.rounded(colors[i], Ui.dp(c, 14).toFloat(), Ui.dp(c, if (colors[i] == sel) 4 else 1),
                if (colors[i] == sel) Ui.YELLOW else Color.argb(120, 0, 0, 0))
        }
        val inner = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        colors.forEach { col ->
            val v = View(c).apply { setOnClickListener { sel = col; onPick(col); paint() } }
            views += v
            inner.addView(v, LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28)).apply { val m = Ui.dp(c, 3); setMargins(m, m, m, m) })
        }
        paint()
        row.addView(HorizontalScrollView(c).apply { addView(inner) })
        return row
    }

    private fun watch(onText: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) = onText(s?.toString()?.trim() ?: "")
    }
}
