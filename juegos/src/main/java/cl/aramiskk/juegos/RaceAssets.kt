package cl.aramiskk.juegos

import android.graphics.Bitmap
import android.graphics.Color

/** Imágenes de la carrera, generadas una vez antes de empezar (fuera del hilo principal). */
class RaceAssets(
    val screenW: Int,
    val screenH: Int,
    horses: List<HorseCfg>,
    playerIdx: Int,
    trackName: String
) {
    /** Resolución interna de la pista (se amplía a pantalla completa). */
    val lw = 480
    val lh = (480f * screenH / screenW).toInt().coerceAtLeast(200)
    val horizon = (lh * 0.40f)

    val bg: Bitmap = Scenery.background(lw, lh, horizon.toInt())

    val rear: Array<Array<Bitmap>>
    val playerRear: Array<Bitmap>
    val front: Array<Bitmap>

    val tree = Scenery.tree((screenW * 0.12f).toInt().coerceAtLeast(40))
    val flagChile = arrayOf(Scenery.flagChile((screenW * 0.06f).toInt().coerceAtLeast(24), 0), Scenery.flagChile((screenW * 0.06f).toInt().coerceAtLeast(24), 1))
    val flagWhite = Scenery.flagWhite((screenW * 0.06f).toInt().coerceAtLeast(24))
    val flowers = Scenery.flowers((screenW * 0.2f).toInt().coerceAtLeast(60))
    val stand = Scenery.grandstand((screenW * 0.6f).toInt().coerceAtLeast(120))
    val arch = Scenery.arch((screenW * 0.32f).toInt().coerceAtLeast(80), trackName)
    val poles = arrayOf(
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(220, 38, 38)),
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(37, 99, 235)),
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(22, 163, 74))
    )

    init {
        val ow = (screenW * 0.2f).toInt().coerceAtLeast(60)
        rear = Array(horses.size) { i -> Array(4) { f -> HorseArt.rear(horses[i], f, ow) } }
        val pw = (screenW * 0.3f).toInt().coerceAtLeast(90)
        playerRear = Array(4) { f -> HorseArt.rear(horses[playerIdx], f, pw) }
        val fw = (screenW * 0.8f / horses.size * 0.8f).toInt().coerceAtLeast(40)
        front = Array(horses.size) { i -> HorseArt.front(horses[i], fw) }
    }
}
