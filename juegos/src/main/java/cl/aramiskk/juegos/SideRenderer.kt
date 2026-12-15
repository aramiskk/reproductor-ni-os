package cl.aramiskk.juegos

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Vista de costado de la pista (llegada y duelo de 2 jugadores). */
class SideRenderer(private val a: RaceAssets) {
    class Item(
        val idx: Int,
        val z: Float,
        val row: Float,
        val frame: Int,
        val whip: Boolean,
        val label: String?,
        val labelColor: Int
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val src = Rect()
    private val dst = RectF()
    private var dirtShader: LinearGradient? = null
    private var shaderH = 0f

    /** x en pantalla para una posición z de la pista. */
    fun screenX(w: Float, z: Float, camZ: Float, unitsPerScreen: Float) = w * 0.5f + (z - camZ) * (w / unitsPerScreen)

    fun draw(c: Canvas, w: Float, h: Float, items: List<Item>, camZ: Float, finishZ: Float, unitsPerScreen: Float) {
        val k = w / unitsPerScreen
        // cielo y cerros
        src.set(a.lw, 0, a.lw * 2, (a.horizon + 2).toInt())
        dst.set(0f, 0f, w, h * 0.36f)
        c.drawBitmap(a.bg, src, dst, bp)
        // tribunas con desplazamiento
        val sw = w * 0.6f
        val sh = sw * a.stand.height / a.stand.width
        val off = ((camZ * k * 0.5f) % sw + sw) % sw
        var x = -off
        while (x < w) {
            dst.set(x, h * 0.42f - sh, x + sw, h * 0.42f)
            c.drawBitmap(a.stand, null, dst, bp)
            x += sw
        }
        // banderas
        val fw = w * 0.05f
        val fh = fw * a.flagChile[0].height / a.flagChile[0].width
        val foff = ((camZ * k * 0.7f) % (w * 0.3f) + w * 0.3f) % (w * 0.3f)
        x = -foff
        var fi = 0
        while (x < w + fw) {
            dst.set(x, h * 0.44f - fh, x + fw, h * 0.44f)
            c.drawBitmap(a.flagChile[fi % 2], null, dst, bp)
            x += w * 0.3f; fi++
        }
        // pista
        if (dirtShader == null || shaderH != h) {
            shaderH = h
            dirtShader = LinearGradient(0f, h * 0.44f, 0f, h, Color.rgb(146, 104, 74), Color.rgb(170, 124, 88), Shader.TileMode.CLAMP)
        }
        p.shader = dirtShader
        c.drawRect(0f, h * 0.44f, w, h, p)
        p.shader = null
        // baranda lejana
        p.color = Color.WHITE
        c.drawRect(0f, h * 0.43f, w, h * 0.445f, p)
        // línea de meta y poste
        val fx = screenX(w, finishZ, camZ, unitsPerScreen)
        if (fx > -w * 0.1f && fx < w * 1.1f) {
            val cell = h * 0.025f
            var y = h * 0.445f
            var i = 0
            while (y < h * 0.93f) {
                val skew = (y - h * 0.445f) * 0.08f
                p.color = if (i % 2 == 0) Color.WHITE else Color.BLACK
                c.drawRect(fx + skew - cell / 2, y, fx + skew, y + cell, p)
                p.color = if (i % 2 == 0) Color.BLACK else Color.WHITE
                c.drawRect(fx + skew, y, fx + skew + cell / 2, y + cell, p)
                y += cell; i++
            }
            p.color = Color.rgb(240, 240, 240)
            c.drawRect(fx - w * 0.006f, h * 0.1f, fx + w * 0.006f, h * 0.445f, p)
            p.color = Color.rgb(220, 38, 38)
            c.drawCircle(fx, h * 0.12f, h * 0.045f, p)
            tp.color = Color.WHITE
            tp.textSize = h * 0.03f
            c.drawText("META", fx, h * 0.13f, tp)
        }
        // caballos (los lejanos primero)
        for (it in items.sortedBy { it.row }) {
            val scale = 0.62f + 0.42f * it.row
            val frames = if (it.whip && a.sideWhip.isNotEmpty()) a.sideWhip[it.idx] else a.side[it.idx]
            val bmp = frames[it.frame and 3]
            val dw = a.sideW * scale * (h / a.screenH)
            val dh = dw * bmp.height / bmp.width
            val nx = screenX(w, it.z, camZ, unitsPerScreen)
            val bottom = h * (0.52f + 0.42f * it.row)
            dst.set(nx - dw * 0.97f, bottom - dh, nx + dw * 0.03f, bottom)
            c.drawBitmap(bmp, null, dst, bp)
            if (it.label != null) {
                tp.textSize = h * 0.035f
                val tw = tp.measureText(it.label) + h * 0.03f
                val cx = nx - dw * 0.45f
                val ty = bottom - dh - h * 0.01f
                p.color = it.labelColor
                c.drawRoundRect(RectF(cx - tw / 2, ty - h * 0.045f, cx + tw / 2, ty), h * 0.01f, h * 0.01f, p)
                tp.color = Color.WHITE
                c.drawText(it.label, cx, ty - h * 0.012f, tp)
            }
        }
        // baranda cercana a rayas
        val post = w * 0.08f
        val poff = ((camZ * k) % post + post) % post
        var px = -poff
        var j = kotlin.math.floor(camZ * k / post).toInt()
        while (px < w) {
            p.color = if ((j and 1) == 0) Color.rgb(214, 40, 40) else Color.WHITE
            c.drawRect(px, h * 0.93f, px + post, h * 0.955f, p)
            p.color = Color.rgb(200, 200, 200)
            c.drawRect(px, h * 0.955f, px + w * 0.006f, h, p)
            px += post; j++
        }
    }
}
