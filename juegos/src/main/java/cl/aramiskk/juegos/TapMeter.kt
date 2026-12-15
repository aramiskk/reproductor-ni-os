package cl.aramiskk.juegos

/**
 * Mide qué tan rápido se está tocando el botón (toques por segundo).
 * La velocidad del caballo depende de este ritmo: al llegar al ritmo máximo corre a su máxima velocidad.
 */
class TapMeter(private val window: Float = 1.0f) {
    private val times = LongArray(32)
    private var n = 0
    private var head = 0

    fun tap() {
        times[head] = System.nanoTime()
        head = (head + 1) % times.size
        if (n < times.size) n++
    }

    /** Toques por segundo en la última ventana de tiempo. */
    fun rate(): Float {
        val now = System.nanoTime()
        val limit = (window * 1e9).toLong()
        var count = 0
        for (i in 0 until n) {
            val t = times[(head - 1 - i + times.size) % times.size]
            if (now - t <= limit) count++ else break
        }
        return count / window
    }

    fun reset() {
        n = 0; head = 0
    }

    companion object {
        /** Ritmo (toques por segundo) con el que se alcanza la velocidad máxima. */
        const val RATE_MAX = 6f
        const val ACCEL = 2.4f
        const val DECEL = 1.6f

        /** Lleva la velocidad hacia la que corresponde al ritmo actual. */
        fun approach(v: Float, rate: Float, vmax: Float, boost: Boolean, vboost: Float, dt: Float): Float {
            val target = if (boost) vboost else vmax * minOf(1f, rate / RATE_MAX)
            val k = if (target > v) ACCEL else DECEL
            return v + (target - v) * minOf(1f, k * dt)
        }
    }
}
