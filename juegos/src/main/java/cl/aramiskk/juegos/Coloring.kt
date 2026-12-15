package cl.aramiskk.juegos

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.media.MediaScannerConnection
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Convierte una foto en un dibujo a lápiz para colorear. */
object LineArt {
    /** sketch: dibujo a lápiz; smooth: colores suavizados de la foto (para el balde). */
    class Result(val w: Int, val h: Int, val sketch: Bitmap, val smooth: IntArray)

    fun make(src: Bitmap, maxSide: Int = 720): Result {
        val k = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
        val w = (src.width * k).toInt().coerceAtLeast(8)
        val h = (src.height * k).toInt().coerceAtLeast(8)
        val bmp = if (k < 1f) Bitmap.createScaledBitmap(src, w, h, true) else src
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        if (bmp != src) bmp.recycle()
        val r = IntArray(w * h) { (px[it] shr 16) and 255 }
        val g = IntArray(w * h) { (px[it] shr 8) and 255 }
        val b = IntArray(w * h) { px[it] and 255 }
        val gray = IntArray(w * h) { (r[it] * 299 + g[it] * 587 + b[it] * 114) / 1000 }
        var inv = IntArray(w * h) { 255 - gray[it] }
        repeat(3) { inv = boxBlur(inv, w, h, 4) }
        val out = IntArray(w * h)
        for (i in out.indices) {
            var s = minOf(255, gray[i] * 255 / (256 - inv[i]))
            s = (255 - (255 - s) * 16 / 10).coerceIn(0, 255)
            out[i] = Color.rgb(s, s, s)
        }
        val sketch = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        var rs = r; var gs = g; var bs = b
        repeat(2) { rs = boxBlur(rs, w, h, 2); gs = boxBlur(gs, w, h, 2); bs = boxBlur(bs, w, h, 2) }
        val smooth = IntArray(w * h) { (rs[it] shl 16) or (gs[it] shl 8) or bs[it] }
        return Result(w, h, sketch, smooth)
    }

    private fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val ii = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var row = 0L
            for (x in 0 until w) {
                row += src[y * w + x]
                ii[(y + 1) * (w + 1) + x + 1] = ii[y * (w + 1) + x + 1] + row
            }
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = maxOf(0, y - r); val y1 = minOf(h - 1, y + r)
            for (x in 0 until w) {
                val x0 = maxOf(0, x - r); val x1 = minOf(w - 1, x + r)
                val s = ii[(y1 + 1) * (w + 1) + x1 + 1] - ii[y0 * (w + 1) + x1 + 1] - ii[(y1 + 1) * (w + 1) + x0] + ii[y0 * (w + 1) + x0]
                out[y * w + x] = (s / ((y1 - y0 + 1) * (x1 - x0 + 1))).toInt()
            }
        }
        return out
    }

    private fun near(a: Int, b: Int, tol: Int): Boolean =
        abs(((a shr 16) and 255) - ((b shr 16) and 255)) + abs(((a shr 8) and 255) - ((b shr 8) and 255)) + abs((a and 255) - (b and 255)) < tol

    /** Rellena la zona de color parecido donde se tocó (como el balde de pintura). */
    fun fill(px: IntArray, w: Int, h: Int, smooth: IntArray, sx: Int, sy: Int, color: Int, tol: Int = 45): Boolean {
        if (sx !in 0 until w || sy !in 0 until h) return false
        val ref = smooth[sy * w + sx]
        val seen = BooleanArray(w * h)
        var stack = IntArray(4096)
        var sp = 0
        fun ok(i: Int) = !seen[i] && near(smooth[i], ref, tol)
        fun push(v: Int) {
            if (sp == stack.size) stack = stack.copyOf(stack.size * 2)
            stack[sp++] = v
        }
        push(sy * w + sx)
        while (sp > 0) {
            val v = stack[--sp]
            if (!ok(v)) continue
            val y = v / w
            var x = v % w
            while (x > 0 && ok(y * w + x - 1)) x--
            var up = false
            var down = false
            while (x < w && ok(y * w + x)) {
                val i = y * w + x
                seen[i] = true
                px[i] = color
                if (y > 0) {
                    val o = ok(i - w)
                    if (o && !up) push(i - w)
                    up = o
                }
                if (y < h - 1) {
                    val o = ok(i + w)
                    if (o && !down) push(i + w)
                    down = o
                }
                x++
            }
        }
        return true
    }
}

/** Elegir qué foto colorear. */
class ColorPickActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 101, 52))
            val p = Ui.dp(c, 16)
            setPadding(p, p, p, p)
        }
        val top = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.button(c, "◀", Color.argb(90, 255, 255, 255), Color.WHITE, 18f) { finish() })
        top.addView(Ui.label(c, "  ¿Qué foto quieres colorear?", 28f, Color.WHITE, true))
        col.addView(top)
        val grid = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(ScrollView(c).apply { addView(grid) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = Ui.dp(c, 10)
        })
        setContentView(col)

        Thread {
            val photos = Family.load().flatMap { p -> p.photos.map { Pair(p.name, it) } }
            runOnUiThread {
                if (photos.isEmpty()) {
                    grid.addView(Ui.label(c, "Copia fotos a la carpeta JuegosFamilia/Fotos de la tablet para colorearlas.", 20f, Color.WHITE))
                    return@runOnUiThread
                }
                val perRow = 4
                var row: LinearLayout? = null
                photos.forEachIndexed { i, (name, file) ->
                    if (i % perRow == 0) {
                        val r = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                        row = r
                        grid.addView(r)
                    }
                    val cell = LinearLayout(c).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        background = Ui.rounded(Color.argb(60, 255, 255, 255), Ui.dp(c, 16).toFloat())
                        val p = Ui.dp(c, 8)
                        setPadding(p, p, p, p)
                        setOnClickListener {
                            startActivity(Intent(c, ColorActivity::class.java).putExtra(ColorActivity.EXTRA_FILE, file.absolutePath))
                        }
                    }
                    val img = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                    cell.addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 130)))
                    cell.addView(Ui.label(c, name, 16f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
                    row?.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        val m = Ui.dp(c, 6); setMargins(m, m, m, m)
                    })
                    Thread {
                        val b = Family.decode(file, 300)
                        runOnUiThread { if (b != null) img.setImageBitmap(b) }
                    }.start()
                }
                val rest = photos.size % perRow
                if (rest != 0) repeat(perRow - rest) { row?.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f)) }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }
}

/** Pantalla de colorear. */
class ColorActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_FILE = "file"
    }

    private lateinit var board: ColoringView
    private lateinit var sfx: Sfx
    private val toolViews = ArrayList<TextView>()
    private val swatches = ArrayList<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sfx = Sfx(this)
        val c = this
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.rgb(250, 240, 220))
        }
        val tools = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(59, 42, 122))
            val p = Ui.dp(c, 6)
            setPadding(p, p, p, p)
        }
        board = ColoringView(c, sfx)
        fun tool(label: String, onClick: () -> Unit): TextView {
            val t = TextView(c).apply {
                text = label
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                val p = Ui.dp(c, 6)
                setPadding(p, p, p, p)
                background = Ui.rounded(Color.argb(50, 255, 255, 255), Ui.dp(c, 12).toFloat())
                setOnClickListener { onClick() }
            }
            tools.addView(t, LinearLayout.LayoutParams(Ui.dp(c, 92), 0, 1f).apply { val m = Ui.dp(c, 3); setMargins(m, m, m, m) })
            return t
        }
        toolViews += tool("🪣\nRellenar") { selectTool(ColoringView.FILL) }
        toolViews += tool("🖌️\nPintar") { selectTool(ColoringView.BRUSH) }
        toolViews += tool("🧽\nBorrar") { selectTool(ColoringView.ERASE) }
        tool("↩️\nDeshacer") { board.undo() }
        tool("💾\nGuardar") { save() }
        tool("⬅️\nSalir") { finish() }
        root.addView(tools, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val center = FrameLayout(c)
        center.addView(board, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val loading = Ui.label(c, "Preparando tu dibujo…", 24f, Ui.TEXT_DARK, true).apply { gravity = Gravity.CENTER }
        center.addView(loading, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(center, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        val palette = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(59, 42, 122))
            val p = Ui.dp(c, 6)
            setPadding(p, p, p, p)
        }
        val cols = 3
        var row: LinearLayout? = null
        Ui.KID_COLORS.forEachIndexed { i, color ->
            if (i % cols == 0) {
                val r = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                row = r
                palette.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0, 1f))
            }
            val sw = View(c).apply {
                background = Ui.rounded(color, Ui.dp(c, 22).toFloat(), Ui.dp(c, 2), Color.argb(90, 0, 0, 0))
                setOnClickListener { selectColor(i) }
            }
            swatches += sw
            row?.addView(sw, LinearLayout.LayoutParams(Ui.dp(c, 44), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val m = Ui.dp(c, 3); setMargins(m, m, m, m)
            })
        }
        root.addView(palette, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        selectTool(ColoringView.FILL)
        selectColor(0)

        val path = intent.getStringExtra(EXTRA_FILE)
        Thread {
            val src = path?.let { Family.decode(File(it), 900) }
            val art = src?.let { LineArt.make(it) }
            runOnUiThread {
                if (art == null) {
                    loading.text = "No se pudo abrir la foto."
                } else {
                    center.removeView(loading)
                    board.setArt(art)
                }
            }
        }.start()
    }

    private fun selectTool(t: Int) {
        board.tool = t
        toolViews.forEachIndexed { i, v ->
            v.background = Ui.rounded(if (i == t) Ui.YELLOW else Color.argb(50, 255, 255, 255), Ui.dp(this, 12).toFloat())
            v.setTextColor(if (i == t) Ui.TEXT_DARK else Color.WHITE)
        }
    }

    private fun selectColor(i: Int) {
        board.color = Ui.KID_COLORS[i]
        if (board.tool == ColoringView.ERASE) selectTool(ColoringView.FILL)
        swatches.forEachIndexed { k, v ->
            v.background = Ui.rounded(Ui.KID_COLORS[k], Ui.dp(this, 22).toFloat(),
                Ui.dp(this, if (k == i) 5 else 2), if (k == i) Color.WHITE else Color.argb(90, 0, 0, 0))
        }
    }

    private fun save() {
        val bmp = board.compose() ?: return
        Thread {
            val ok = try {
                val dir = Family.drawingsDir
                dir.mkdirs()
                val f = File(dir, "Dibujo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg")
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                MediaScannerConnection.scanFile(this, arrayOf(f.absolutePath), null, null)
                true
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (ok) sfx.play(sfx.win)
                Toast.makeText(this, if (ok) "¡Dibujo guardado!" else "No se pudo guardar", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        Ui.immersive(this)
    }

    override fun onDestroy() {
        sfx.release()
        super.onDestroy()
    }
}

@SuppressLint("ViewConstructor")
class ColoringView(context: Context, private val sfx: Sfx) : View(context) {
    companion object {
        const val FILL = 0
        const val BRUSH = 1
        const val ERASE = 2
    }

    var tool = FILL
    var color = Color.RED
    private var art: LineArt.Result? = null
    private var paintBmp: Bitmap? = null
    private var paintCanvas: Canvas? = null
    private val undo = ArrayDeque<IntArray>()
    private val m = Matrix()
    private val inv = Matrix()
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val mul = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f

    fun setArt(a: LineArt.Result) {
        art = a
        val b = Bitmap.createBitmap(a.w, a.h, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.WHITE)
        paintBmp = b
        paintCanvas = Canvas(b)
        brush.strokeWidth = maxOf(a.w, a.h) * 0.03f
        layoutMatrix()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutMatrix()
    }

    private fun layoutMatrix() {
        val a = art ?: return
        if (width == 0) return
        val k = minOf(width * 0.96f / a.w, height * 0.96f / a.h)
        m.reset()
        m.postScale(k, k)
        m.postTranslate((width - a.w * k) / 2, (height - a.h * k) / 2)
        m.invert(inv)
    }

    override fun onDraw(canvas: Canvas) {
        val a = art ?: return
        val pb = paintBmp ?: return
        canvas.drawBitmap(a.sketch, m, bp)
        canvas.drawBitmap(pb, m, mul)
    }

    private fun pushUndo() {
        val pb = paintBmp ?: return
        val px = IntArray(pb.width * pb.height)
        pb.getPixels(px, 0, pb.width, 0, 0, pb.width, pb.height)
        undo.addLast(px)
        while (undo.size > 6) undo.removeFirst()
    }

    fun undo() {
        val pb = paintBmp ?: return
        val px = undo.removeLastOrNull() ?: return
        pb.setPixels(px, 0, pb.width, 0, 0, pb.width, pb.height)
        invalidate()
    }

    fun compose(): Bitmap? {
        val a = art ?: return null
        val pb = paintBmp ?: return null
        val out = Bitmap.createBitmap(a.w, a.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(a.sketch, 0f, 0f, null)
        c.drawBitmap(pb, 0f, 0f, mul)
        return out
    }

    private fun map(x: Float, y: Float): FloatArray {
        val pts = floatArrayOf(x, y)
        inv.mapPoints(pts)
        return pts
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = art ?: return true
        val pb = paintBmp ?: return true
        val pc = paintCanvas ?: return true
        val pt = map(e.x, e.y)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y
                if (tool != FILL) {
                    pushUndo()
                    brush.color = if (tool == ERASE) Color.WHITE else color
                    pc.drawPoint(pt[0], pt[1], brush)
                    lastX = pt[0]; lastY = pt[1]
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> if (tool != FILL) {
                pc.drawLine(lastX, lastY, pt[0], pt[1], brush)
                lastX = pt[0]; lastY = pt[1]
                invalidate()
            }
            MotionEvent.ACTION_UP -> if (tool == FILL && abs(e.x - downX) < 30 && abs(e.y - downY) < 30) {
                val x = pt[0].toInt()
                val y = pt[1].toInt()
                if (x in 0 until a.w && y in 0 until a.h) {
                    pushUndo()
                    val px = IntArray(a.w * a.h)
                    pb.getPixels(px, 0, a.w, 0, 0, a.w, a.h)
                    if (LineArt.fill(px, a.w, a.h, a.smooth, x, y, color)) {
                        pb.setPixels(px, 0, a.w, 0, 0, a.w, a.h)
                        sfx.play(sfx.pop, 0.7f)
                        invalidate()
                    } else undo.removeLastOrNull()
                }
            }
        }
        return true
    }
}
