package cl.aramiskk.juegos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Shader
import android.media.ExifInterface
import android.media.FaceDetector
import android.os.Environment
import android.util.LruCache
import java.io.File

data class Person(val name: String, val photos: List<File>)

/** Fotos de la familia: /JuegosFamilia/Fotos en la memoria interna. */
object Family {
    private val IMG_EXT = setOf("jpg", "jpeg", "png", "webp")

    val root: File get() = File(Environment.getExternalStorageDirectory(), "JuegosFamilia")
    val photosDir: File get() = File(root, "Fotos")
    val drawingsDir: File get() = File(root, "Dibujos")

    @Volatile
    var people: List<Person> = emptyList()
        private set

    private val faces = LruCache<String, Bitmap>(24)

    private fun isImage(f: File) = f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in IMG_EXT

    fun load(): List<Person> {
        try {
            photosDir.mkdirs()
        } catch (e: Exception) {
            // sin permiso todavía
        }
        val list = mutableListOf<Person>()
        photosDir.listFiles()?.forEach { f ->
            if (isImage(f)) {
                list += Person(clean(f.nameWithoutExtension), listOf(f))
            } else if (f.isDirectory && !f.name.startsWith(".")) {
                val imgs = f.listFiles()?.filter { isImage(it) }?.sortedBy { it.name } ?: emptyList()
                if (imgs.isNotEmpty()) list += Person(clean(f.name), imgs)
            }
        }
        val merged = list.groupBy { it.name.lowercase() }.map { (_, ps) ->
            Person(ps[0].name, ps.flatMap { it.photos })
        }.sortedBy { it.name.lowercase() }
        people = merged
        return merged
    }

    fun find(name: String): Person? = people.firstOrNull { it.name.equals(name, ignoreCase = true) }

    private fun clean(s: String) = s.replace('_', ' ').replace(Regex("\\s+"), " ").trim()

    /** Abre una foto reducida y girada según la orientación de la cámara. */
    fun decode(f: File, maxSide: Int): Bitmap? {
        return try {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, b)
            if (b.outWidth <= 0) return null
            var s = 1
            while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= maxSide) s *= 2
            val raw = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
            var bmp = raw
            val big = maxOf(bmp.width, bmp.height)
            if (big > maxSide) {
                val k = maxSide.toFloat() / big
                bmp = Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true)
                if (bmp != raw) raw.recycle()
            }
            val deg = rotationOf(f)
            if (deg != 0) {
                val m = Matrix().apply { postRotate(deg.toFloat()) }
                val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (r != bmp) bmp.recycle()
                bmp = r
            }
            bmp
        } catch (t: Throwable) {
            null
        }
    }

    private fun rotationOf(f: File): Int = try {
        when (ExifInterface(f.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: Exception) {
        0
    }

    /** Cara redonda de la persona (detecta la cara en la primera foto). Llamar fuera del hilo principal. */
    fun face(p: Person, sizePx: Int): Bitmap? {
        val key = p.name + "@" + sizePx
        faces.get(key)?.let { return it }
        val photo = p.photos.firstOrNull() ?: return null
        val bmp = decode(photo, 640) ?: return null
        val rect = faceRect(bmp)
        val out = circleCrop(bmp, rect, sizePx)
        bmp.recycle()
        faces.put(key, out)
        return out
    }

    fun faceRect(bmp: Bitmap): Rect {
        val w = bmp.width
        val h = bmp.height
        var center: PointF? = null
        var eyes = 0f
        try {
            val dw = w and 1.inv()
            val copy = Bitmap.createBitmap(dw, h, Bitmap.Config.RGB_565)
            Canvas(copy).drawBitmap(bmp, 0f, 0f, null)
            val found = arrayOfNulls<FaceDetector.Face>(3)
            val n = FaceDetector(dw, h, 3).findFaces(copy, found)
            copy.recycle()
            var best: FaceDetector.Face? = null
            for (i in 0 until n) {
                val fc = found[i] ?: continue
                if (best == null || fc.eyesDistance() > best.eyesDistance()) best = fc
            }
            if (best != null) {
                val pt = PointF()
                best.getMidPoint(pt)
                center = pt
                eyes = best.eyesDistance()
            }
        } catch (t: Throwable) {
            // sin detección: se usa la parte de arriba al centro
        }
        val side: Int
        val cx: Float
        val cy: Float
        if (center != null && eyes > 4f) {
            side = (eyes * 3.0f).toInt()
            cx = center.x
            cy = center.y + eyes * 0.35f
        } else {
            side = (minOf(w, h) * 0.6f).toInt()
            cx = w / 2f
            cy = h * 0.38f
        }
        val s = side.coerceIn(8, minOf(w, h))
        val l = (cx - s / 2f).toInt().coerceIn(0, w - s)
        val t = (cy - s / 2f).toInt().coerceIn(0, h - s)
        return Rect(l, t, l + s, t + s)
    }

    fun circleCrop(src: Bitmap, r: Rect, size: Int): Bitmap {
        val crop = Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())
        val scaled = Bitmap.createScaledBitmap(crop, size, size, true)
        if (crop != scaled && crop != src) crop.recycle()
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        val rad = size / 2f
        c.drawCircle(rad, rad, rad - 1f, paint)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.06f
            color = Color.WHITE
        }
        c.drawCircle(rad, rad, rad - ring.strokeWidth / 2f, ring)
        return out
    }
}
