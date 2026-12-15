package cl.aramiskk.micine

import java.io.File
import java.text.Normalizer

data class Episode(val file: File, val name: String, val number: Int, val seasonIndex: Int)

data class Season(val name: String, val episodes: List<Episode>)

sealed class Title {
    abstract val id: String
    abstract val name: String
    abstract val poster: File?
}

data class Series(
    override val id: String,
    override val name: String,
    override val poster: File?,
    val seasons: List<Season>
) : Title() {
    val allEpisodes: List<Episode> = seasons.flatMap { it.episodes }
}

data class Movie(
    override val id: String,
    override val name: String,
    override val poster: File?,
    val file: File
) : Title()

data class Library(val series: List<Series>, val movies: List<Movie>) {
    val isEmpty: Boolean get() = series.isEmpty() && movies.isEmpty()
}

/** Ordena "Episodio 2" antes que "Episodio 10". */
object NaturalOrder : Comparator<String> {
    private val chunk = Regex("\\d+|\\D+")
    override fun compare(a: String, b: String): Int {
        val ca = chunk.findAll(a.lowercase()).map { it.value }.toList()
        val cb = chunk.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(ca.size, cb.size)) {
            val x = ca[i]
            val y = cb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) {
                val nx = x.trimStart('0')
                val ny = y.trimStart('0')
                if (nx.length != ny.length) nx.length - ny.length else nx.compareTo(ny)
            } else {
                x.compareTo(y)
            }
            if (c != 0) return c
        }
        return ca.size - cb.size
    }
}

/**
 * Recorre las carpetas elegidas y arma series y películas.
 *  - Carpeta con subcarpetas que tienen videos  -> serie con temporadas
 *  - Carpeta con 2 o más videos                 -> serie de una temporada
 *  - Carpeta con 1 solo video                   -> película
 *  - Video suelto, o dentro de "Peliculas"       -> película
 */
object Scanner {
    private val VIDEO_EXT = setOf("mp4", "m4v", "mkv", "webm", "3gp", "mov")
    private val IMG_EXT = setOf("jpg", "jpeg", "png", "webp")
    private val POSTER_NAMES = setOf("poster", "cover", "folder", "portada", "caratula")
    private val CATEGORY_DIRS = setOf(
        "peliculas", "pelicula", "movies", "movie", "films", "cine",
        "series", "dibujos", "caricaturas", "tv", "videos", "infantil", "ninos"
    )

    fun isVideo(f: File): Boolean =
        f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in VIDEO_EXT

    private fun isImage(f: File): Boolean = f.isFile && f.extension.lowercase() in IMG_EXT

    private fun list(dir: File): List<File> =
        dir.listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedWith(compareBy(NaturalOrder) { it.name })
            ?: emptyList()

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .trim()

    fun cleanName(s: String): String =
        s.replace('_', ' ').replace('.', ' ').replace(Regex("\\s+"), " ").trim()

    fun scan(roots: List<File>): Library {
        val series = LinkedHashMap<String, Series>()
        val movies = LinkedHashMap<String, Movie>()
        for (root in roots) {
            if (!root.isDirectory) continue
            for (c in list(root)) {
                if (c.isDirectory) classify(c, 0, series, movies)
                else if (isVideo(c)) movieFromFile(c).let { movies[it.id] = it }
            }
        }
        return Library(
            series.values.sortedWith(compareBy(NaturalOrder) { it.name }),
            movies.values.sortedWith(compareBy(NaturalOrder) { it.name })
        )
    }

    private fun classify(
        dir: File,
        depth: Int,
        series: MutableMap<String, Series>,
        movies: MutableMap<String, Movie>
    ) {
        if (depth > 4) return
        val children = list(dir)
        val videos = children.filter { isVideo(it) }
        val subdirs = children.filter { it.isDirectory }

        if (normalize(dir.name) in CATEGORY_DIRS) {
            videos.forEach { val m = movieFromFile(it); movies[m.id] = m }
            subdirs.forEach { classify(it, depth + 1, series, movies) }
            return
        }

        val seasonDirs = subdirs.filter { sd -> list(sd).any { isVideo(it) } }
        when {
            seasonDirs.isNotEmpty() -> {
                val seasons = mutableListOf<Season>()
                if (videos.isNotEmpty()) seasons += makeSeason("Episodios", videos, seasons.size)
                for (sd in seasonDirs) {
                    seasons += makeSeason(cleanName(sd.name), list(sd).filter { isVideo(it) }, seasons.size)
                }
                val s = Series(dir.absolutePath, cleanName(dir.name), findPoster(dir), seasons)
                series[s.id] = s
            }
            videos.size >= 2 -> {
                val s = Series(
                    dir.absolutePath, cleanName(dir.name), findPoster(dir),
                    listOf(makeSeason("Episodios", videos, 0))
                )
                series[s.id] = s
            }
            videos.size == 1 -> {
                val f = videos[0]
                val m = Movie(f.absolutePath, cleanName(dir.name), findPoster(dir) ?: siblingPoster(f), f)
                movies[m.id] = m
            }
            else -> subdirs.forEach { classify(it, depth + 1, series, movies) }
        }
    }

    private fun makeSeason(name: String, videos: List<File>, index: Int) =
        Season(name, videos.mapIndexed { i, f -> Episode(f, cleanName(f.nameWithoutExtension), i + 1, index) })

    private fun movieFromFile(f: File) =
        Movie(f.absolutePath, cleanName(f.nameWithoutExtension), siblingPoster(f), f)

    private fun findPoster(dir: File): File? {
        val imgs = list(dir).filter { isImage(it) }
        return imgs.firstOrNull { normalize(it.nameWithoutExtension) in POSTER_NAMES } ?: imgs.firstOrNull()
    }

    private fun siblingPoster(video: File): File? {
        val dir = video.parentFile ?: return null
        return IMG_EXT.asSequence()
            .map { File(dir, video.nameWithoutExtension + "." + it) }
            .firstOrNull { it.isFile }
    }
}
