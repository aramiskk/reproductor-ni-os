package cl.aramiskk.juegos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

/** ¿Quién es? La foto se va descubriendo y hay que adivinar quién es. */
class WhoActivity : AppCompatActivity() {
    private lateinit var reveal: RevealView
    private lateinit var options: LinearLayout
    private lateinit var stars: TextView
    private lateinit var sfx: Sfx
    private lateinit var voice: Voice
    private val handler = Handler(Looper.getMainLooper())
    private var people: List<Person> = emptyList()
    private var current: Person? = null
    private var last: Person? = null
    private var score = 0
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sfx = Sfx(this)
        voice = Voice(this)
        val c = this
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.rgb(30, 64, 130))
            val p = Ui.dp(c, 14)
            setPadding(p, p, p, p)
        }
        reveal = RevealView(c, sfx)
        root.addView(reveal, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f))

        val side = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = Ui.dp(c, 12)
            setPadding(p, 0, 0, 0)
        }
        val top = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.button(c, "◀", Color.argb(90, 255, 255, 255), Color.WHITE, 18f) { finish() })
        stars = Ui.label(c, "⭐ 0", 26f, Ui.YELLOW, true).apply { gravity = Gravity.END }
        top.addView(stars, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        side.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        side.addView(Ui.label(c, "¿Quién es?", 34f, Color.WHITE, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(c, 8) })
        options = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        side.addView(options, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(side, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        setContentView(root)

        Thread {
            val list = Family.load()
            runOnUiThread {
                people = list
                if (list.size < 2) {
                    options.addView(Ui.label(c, "Para jugar se necesitan fotos de al menos 2 personas en la carpeta JuegosFamilia/Fotos.", 18f, Color.WHITE))
                } else newRound()
            }
        }.start()
    }

    private fun newRound() {
        answered = false
        val pool = people.filter { it != last }.ifEmpty { people }
        val p = pool.random()
        current = p
        last = p
        val others = people.filter { it != p }.shuffled().take(3)
        val opts = (others + p).shuffled()
        options.removeAllViews()
        val colors = intArrayOf(Color.rgb(250, 204, 21), Color.rgb(74, 222, 128), Color.rgb(251, 146, 60), Color.rgb(244, 114, 182))
        opts.forEachIndexed { i, person ->
            lateinit var b: TextView
            b = Ui.button(this, person.name, colors[i % colors.size], Ui.TEXT_DARK, 24f) { answer(person, b) }
            options.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(this@WhoActivity, 10)
            })
        }
        val photo = p.photos.random()
        val secs = GameSettings.revealSeconds(this)
        Thread {
            val bmp = Family.decode(photo, 900)
            runOnUiThread { if (bmp != null) reveal.start(bmp, secs) }
        }.start()
        voice.say("¿Quién es?")
    }

    private fun answer(p: Person, b: TextView) {
        if (answered) return
        if (p == current) {
            answered = true
            score++
            stars.text = "⭐ $score"
            reveal.revealAll()
            sfx.play(sfx.win)
            voice.say("¡Muy bien! Es ${p.name}")
            b.background = Ui.rounded(Color.rgb(34, 197, 94), Ui.dp(this, 30).toFloat(), Ui.dp(this, 4), Color.WHITE)
            b.text = "✔ ${p.name}"
            handler.postDelayed({ if (!isFinishing) newRound() }, 3000)
        } else {
            sfx.play(sfx.wrong, 0.7f)
            voice.say("No es ${p.name}. ¡Intenta otra vez!")
            b.isEnabled = false
            b.alpha = 0.35f
        }
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        reveal.stop()
        sfx.release()
        voice.release()
        super.onDestroy()
    }
}

/** Foto tapada por cuadros de colores que se van quitando. */
@SuppressLint("ViewConstructor")
class RevealView(context: Context, private val sfx: Sfx) : View(context) {
    private val n = 4
    private var bmp: Bitmap? = null
    private val covered = BooleanArray(n * n)
    private val fade = FloatArray(n * n)
    private var interval = 1.5f
    private var acc = 0f
    private var last = 0L
    private var running = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val area = RectF()
    private val colors = intArrayOf(
        Color.rgb(239, 68, 68), Color.rgb(249, 115, 22), Color.rgb(234, 179, 8), Color.rgb(34, 197, 94),
        Color.rgb(20, 184, 166), Color.rgb(59, 130, 246), Color.rgb(139, 92, 246), Color.rgb(236, 72, 153)
    )

    fun start(b: Bitmap, seconds: Float) {
        bmp?.recycle()
        bmp = b
        interval = seconds
        covered.fill(true)
        fade.fill(1f)
        acc = 0f
        last = 0L
        running = true
        invalidate()
    }

    fun revealAll() {
        covered.fill(false)
        running = true
        invalidate()
    }

    fun stop() {
        running = false
    }

    private fun computeArea() {
        val b = bmp ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        val k = minOf(vw / b.width, vh / b.height)
        val w = b.width * k
        val h = b.height * k
        area.set((vw - w) / 2, (vh - h) / 2, (vw + w) / 2, (vh + h) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else minOf(0.05f, (now - last) / 1e9f)
        last = now
        computeArea()
        canvas.drawBitmap(b, null, area, p)
        if (running && covered.any { it }) {
            acc += dt
            if (acc >= interval) {
                acc = 0f
                val left = covered.indices.filter { covered[it] }
                if (left.size > 1) covered[left[Random.nextInt(left.size)]] = false
            }
        }
        val cw = area.width() / n
        val ch = area.height() / n
        tp.textSize = minOf(cw, ch) * 0.5f
        var animating = false
        for (i in 0 until n * n) {
            if (!covered[i] && fade[i] > 0f) {
                fade[i] = maxOf(0f, fade[i] - dt * 3f); animating = true
            }
            if (fade[i] <= 0f) continue
            val x = area.left + (i % n) * cw
            val y = area.top + (i / n) * ch
            p.color = colors[i % colors.size]
            p.alpha = (fade[i] * 255).toInt()
            val inset = cw * 0.03f
            canvas.drawRoundRect(RectF(x + inset, y + inset, x + cw - inset, y + ch - inset), cw * 0.12f, cw * 0.12f, p)
            p.alpha = 255
            tp.alpha = (fade[i] * 255).toInt()
            canvas.drawText("?", x + cw / 2, y + ch / 2 + tp.textSize * 0.35f, tp)
        }
        if (running && (covered.any { it } || animating)) postInvalidateOnAnimation()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN && bmp != null) {
            if (area.contains(e.x, e.y)) {
                val col = ((e.x - area.left) / (area.width() / n)).toInt().coerceIn(0, n - 1)
                val row = ((e.y - area.top) / (area.height() / n)).toInt().coerceIn(0, n - 1)
                val i = row * n + col
                if (covered[i] && covered.count { it } > 1) {
                    covered[i] = false
                    sfx.play(sfx.pop, 0.8f)
                    invalidate()
                }
            }
        }
        return true
    }
}
