package cl.aramiskk.juegos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Duelo de 2 jugadores en la misma tablet, con vista de costado. */
@SuppressLint("ViewConstructor")
class DuelView(
    context: Context,
    private val horses: List<HorseCfg>,
    private val a: RaceAssets,
    private val sfx: Sfx,
    private val voice: Voice,
    private val onDone: (winner: Int) -> Unit,
    private val onPause: () -> Unit
) : View(context) {

    private enum class State { COUNTDOWN, RACE, PHOTO, DONE }

    private class P {
        var z = 0f
        var v = 0f
        var phase = 0f
        var charge = 0f
        var boostT = 0f
        var finished = false
        var finishTime = 0f
        var pulse = 0f
        var whips = 0
        val meter = TapMeter()
    }

    private val finishZ = 700f / RaceView.METERS_PER_UNIT
    private val ps = listOf(P(), P())
    private val colors = intArrayOf(Color.rgb(37, 99, 235), Color.rgb(220, 38, 38))
    private val sr = SideRenderer(a)
    private var state = State.COUNTDOWN
    private var t = 0f
    private var raceTime = 0f
    private var count = 0
    private var cam = 0f
    private var last = 0L
    private var gallop = 0
    private var winner = -1
    private var sent = false
    private var firstFinish = -1f
    private var bugle = false
    var paused = false
        set(value) {
            field = value
            last = 0L
            if (value && gallop != 0) { sfx.stop(gallop); gallop = 0 }
            if (!value && state == State.RACE && gallop == 0) gallop = sfx.play(sfx.gallop, 0.5f, loop = true)
            invalidate()
        }

    private val hp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ls = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val run = arrayOf(RectF(), RectF())
    private val whip = arrayOf(RectF(), RectF())
    private val pauseRect = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = h * 0.13f
        run[0].set(w * 0.03f, h - r * 2 - h * 0.04f, w * 0.03f + r * 2, h - h * 0.04f)
        run[1].set(w - w * 0.03f - r * 2, h - r * 2 - h * 0.04f, w - w * 0.03f, h - h * 0.04f)
        val wr = h * 0.08f
        whip[0].set(run[0].right + w * 0.02f, h - wr * 2 - h * 0.05f, run[0].right + w * 0.02f + wr * 2, h - h * 0.05f)
        whip[1].set(run[1].left - w * 0.02f - wr * 2, h - wr * 2 - h * 0.05f, run[1].left - w * 0.02f, h - h * 0.05f)
        val pr = h * 0.05f
        pauseRect.set(w / 2f - pr, h * 0.16f, w / 2f + pr, h * 0.16f + pr * 2)
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else min(0.05f, (now - last) / 1e9f)
        last = now
        if (!paused) update(dt)
        draw2(c)
        if (state != State.DONE && !paused) postInvalidateOnAnimation()
    }

    private fun update(dt: Float) {
        t += dt
        ps.forEach { it.pulse = max(0f, it.pulse - dt * 4f) }
        when (state) {
            State.COUNTDOWN -> {
                if (!bugle && t > 0.2f) { bugle = true; sfx.play(sfx.bugle, 1f) }
                val marks = floatArrayOf(7.2f, 7.9f, 8.6f)
                for (k in 0..2) if (t >= marks[k] && count == k) { count = k + 1; sfx.play(sfx.beep, 0.8f) }
                if (t >= 9.3f) {
                    state = State.RACE; t = 0f
                    sfx.play(sfx.go, 1f)
                    voice.say("¡Largaron!")
                    gallop = sfx.play(sfx.gallop, 0.5f, loop = true)
                }
            }
            State.RACE -> {
                raceTime += dt
                val slow = if (ps.any { finishZ - it.z < 200f }) 0.5f else 1f
                val d = dt * slow
                for (p in ps) {
                    if (p.boostT > 0f) p.boostT = max(0f, p.boostT - d)
                    p.v = TapMeter.approach(p.v, p.meter.rate(), RaceView.VMAX, p.boostT > 0f, RaceView.VBOOST, d)
                    if (p.finished) p.v = max(p.v, 100f)
                    p.z += p.v * d
                    p.phase += p.v * d * 0.045f
                    if (!p.finished && p.z >= finishZ) {
                        p.finished = true
                        p.finishTime = raceTime - (p.z - finishZ) / max(1f, p.v)
                    }
                }
                val target = min((ps[0].z + ps[1].z) / 2f + 80f, finishZ + 150f)
                cam += (target - cam) * min(1f, dt * 3f)
                if (firstFinish < 0f && ps.any { it.finished }) firstFinish = raceTime
                if (ps.all { it.finished } || (firstFinish >= 0f && raceTime - firstFinish > 1.5f)) {
                    winner = if (!ps[1].finished || (ps[0].finished && ps[0].finishTime <= ps[1].finishTime)) 0 else 1
                    state = State.PHOTO; t = 0f
                    if (gallop != 0) { sfx.stop(gallop); gallop = 0 }
                    sfx.play(sfx.win, 1f)
                    sfx.play(sfx.cheer, 0.8f)
                    voice.say("¡Ganó el jugador ${winner + 1}, con ${horses[winner].name}!")
                }
            }
            State.PHOTO -> if (t > 3f && !sent) {
                sent = true
                state = State.DONE
                onDone(winner)
            }
            State.DONE -> {}
        }
    }

    private fun draw2(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val items = ps.mapIndexed { i, p ->
            SideRenderer.Item(i, p.z, if (i == 0) 0.25f else 0.9f, p.phase.toInt(), p.boostT > 0f,
                if (state == State.PHOTO) (if (i == winner) "🥇 J${i + 1}" else "J${i + 1}") else "J${i + 1}", colors[i])
        }
        sr.draw(c, w, h, items, cam, finishZ, 1000f)

        // barra de avance
        val l = w * 0.25f
        val r = w * 0.75f
        val y = h * 0.06f
        hp.color = Color.argb(170, 0, 0, 0)
        c.drawRoundRect(RectF(l, y - h * 0.014f, r, y + h * 0.014f), h * 0.014f, h * 0.014f, hp)
        ps.forEachIndexed { i, p ->
            hp.color = colors[i]
            c.drawCircle(l + (r - l) * (p.z / finishZ).coerceIn(0f, 1f), y, h * 0.024f, hp)
        }
        tp.textSize = h * 0.035f
        tp.color = Color.WHITE
        tp.textAlign = Paint.Align.RIGHT
        c.drawText("J1 ${horses[0].name}", l - w * 0.01f, y + h * 0.012f, tp)
        tp.textAlign = Paint.Align.LEFT
        c.drawText("${horses[1].name} J2", r + w * 0.01f, y + h * 0.012f, tp)
        tp.textAlign = Paint.Align.CENTER

        if (state == State.RACE || state == State.COUNTDOWN) {
            for (i in 0..1) {
                val p = ps[i]
                val rr = run[i]
                val rad = rr.width() / 2 * (1f + p.pulse * 0.08f)
                hp.color = Color.argb(90, 0, 0, 0)
                c.drawCircle(rr.centerX() + 4, rr.centerY() + 6, rad, hp)
                hp.color = colors[i]
                c.drawCircle(rr.centerX(), rr.centerY(), rad, hp)
                tp.color = Color.WHITE
                tp.textSize = rad * 0.34f
                c.drawText("¡CORRE!", rr.centerX(), rr.centerY() - rad * 0.05f, tp)
                tp.textSize = rad * 0.26f
                c.drawText("J${i + 1}", rr.centerX(), rr.centerY() + rad * 0.35f, tp)
                val wr = whip[i]
                val wrad = wr.width() / 2
                val ready = p.charge >= 1f && p.boostT <= 0f && p.whips < RaceView.MAX_WHIPS
                hp.color = if (ready) Color.rgb(249, 115, 22) else Color.rgb(90, 90, 110)
                if (ready) {
                    hp.alpha = (180 + 75 * sin(t * 8f)).toInt().coerceIn(0, 255)
                }
                c.drawCircle(wr.centerX(), wr.centerY(), wrad, hp)
                hp.alpha = 255
                ls.strokeWidth = wrad * 0.16f
                ls.color = Ui.YELLOW
                val f = if (p.boostT > 0f) p.boostT / RaceView.BOOST_TIME else p.charge
                c.drawArc(RectF(wr.left - wrad * 0.1f, wr.top - wrad * 0.1f, wr.right + wrad * 0.1f, wr.bottom + wrad * 0.1f), -90f, 360f * f, false, ls)
                tp.textSize = wrad * 0.34f
                c.drawText("FUSTA", wr.centerX(), wr.centerY() + wrad * 0.02f, tp)
                tp.textSize = wrad * 0.24f
                c.drawText("quedan ${RaceView.MAX_WHIPS - p.whips}", wr.centerX(), wr.centerY() + wrad * 0.4f, tp)
            }
            hp.color = Color.argb(120, 0, 0, 0)
            c.drawCircle(pauseRect.centerX(), pauseRect.centerY(), pauseRect.width() / 2, hp)
            tp.color = Color.WHITE
            tp.textSize = pauseRect.width() * 0.45f
            c.drawText("II", pauseRect.centerX(), pauseRect.centerY() + tp.textSize * 0.35f, tp)
        }
        if (state == State.COUNTDOWN && count in 1..3) {
            tp.textSize = h * 0.22f
            tp.color = Ui.YELLOW
            c.drawText((4 - count).toString(), w / 2, h * 0.55f, tp)
        }
        if (state == State.PHOTO) {
            hp.color = Color.argb(210, 20, 24, 60)
            c.drawRoundRect(RectF(w * 0.2f, h * 0.18f, w * 0.8f, h * 0.36f), h * 0.03f, h * 0.03f, hp)
            tp.color = Ui.YELLOW
            tp.textSize = h * 0.07f
            c.drawText("📸 ¡Ganó el Jugador ${winner + 1}!", w / 2, h * 0.27f, tp)
            tp.color = Color.WHITE
            tp.textSize = h * 0.045f
            c.drawText(horses[winner].name, w / 2, h * 0.33f, tp)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val act = e.actionMasked
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            val i = e.actionIndex
            val x = e.getX(i)
            val y = e.getY(i)
            if (state == State.COUNTDOWN || state == State.RACE) {
                val cx = pauseRect.centerX(); val cy = pauseRect.centerY(); val pr = pauseRect.width()
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < pr * pr) { onPause(); return true }
            }
            if (state != State.RACE) return true
            val who = if (x < width / 2f) 0 else 1
            val p = ps[who]
            val wr = whip[who]
            val wx = wr.centerX(); val wy = wr.centerY(); val wrad = wr.width() * 0.7f
            if ((x - wx) * (x - wx) + (y - wy) * (y - wy) < wrad * wrad) {
                if (p.charge >= 1f && p.boostT <= 0f && p.whips < RaceView.MAX_WHIPS) {
                    p.charge = 0f; p.whips++; p.boostT = RaceView.BOOST_TIME; p.v = min(RaceView.VBOOST, p.v + 70f)
                    sfx.play(sfx.go, 0.7f, rate = 1.3f)
                }
            } else {
                p.meter.tap()
                if (p.whips < RaceView.MAX_WHIPS && p.charge < 1f) p.charge = min(1f, p.charge + RaceView.CHARGE_PER_TAP)
                p.pulse = 1f
            }
        }
        return true
    }

    fun release() {
        if (gallop != 0) { sfx.stop(gallop); gallop = 0 }
    }
}
