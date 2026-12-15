package cl.aramiskk.micine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Carga portadas e imágenes de los videos en segundo plano.
 * Las imágenes sacadas de un video se guardan en caché para no volver a generarlas.
 */
object ImageLoader {
    private val mem = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val exec = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private var cacheDir: File? = null

    fun init(context: Context) {
        if (cacheDir == null) {
            cacheDir = File(context.applicationContext.cacheDir, "miniaturas").apply { mkdirs() }
        }
    }

    /**
     * @param image imagen de portada (si existe)
     * @param video video del que sacar un cuadro cuando no hay portada
     * @param onResult avisa si se pudo mostrar algo
     */
    fun load(
        view: ImageView,
        image: File?,
        video: File?,
        widthPx: Int,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val key = (image?.absolutePath ?: video?.absolutePath ?: "") + "@" + widthPx
        view.tag = key
        val cached = mem.get(key)
        if (cached != null) {
            view.setImageBitmap(cached)
            onResult?.invoke(true)
            return
        }
        view.setImageDrawable(null)
        if (image == null && video == null) {
            onResult?.invoke(false)
            return
        }
        exec.execute {
            val bmp = try {
                decode(image, video, widthPx)
            } catch (t: Throwable) {
                null
            }
            if (bmp != null) mem.put(key, bmp)
            main.post {
                if (view.tag == key) {
                    if (bmp != null) view.setImageBitmap(bmp)
                    onResult?.invoke(bmp != null)
                }
            }
        }
    }

    private fun decode(image: File?, video: File?, w: Int): Bitmap? {
        if (image != null && image.isFile) {
            decodeFile(image, w)?.let { return it }
        }
        val src = video ?: return null
        val dir = cacheDir
        val disk = if (dir != null) File(dir, md5(src.absolutePath + src.lastModified() + w) + ".jpg") else null
        if (disk != null && disk.isFile) {
            decodeFile(disk, w)?.let { return it }
        }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(src.absolutePath)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val t = if (dur > 0) minOf(dur / 5, 300_000L) else 5_000L
            val frame = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val h = (frame.height * w.toFloat() / frame.width).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(frame, w, h, true)
            if (scaled != frame) frame.recycle()
            if (disk != null) {
                try {
                    FileOutputStream(disk).use { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                } catch (e: Exception) {
                    // sin caché, no importa
                }
            }
            return scaled
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
                // ignorar
            }
        }
    }

    private fun decodeFile(f: File, w: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(f.absolutePath, opts)
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
