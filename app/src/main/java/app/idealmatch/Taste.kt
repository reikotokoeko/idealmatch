package app.idealmatch

data class Photo(val id: String, val url: String, val source: String)

/**
 * Модель вкуса: сравнивает фото с теми, что понравились, и теми, что нет.
 * Эмбеддинги L2-нормализованы, поэтому скалярное произведение = косинусная близость.
 */
class Taste(
    private val likes: List<FloatArray>,
    private val dislikes: List<FloatArray>,
) {
    fun score(e: FloatArray): Float {
        val pos = if (likes.isEmpty()) 0f else knn(e, likes)
        val neg = if (dislikes.isEmpty()) 0f else knn(e, dislikes)
        return pos - 0.6f * neg
    }

    // Среднее по трём ближайшим соседям: так модель понимает несколько "типажей", а не один усреднённый.
    private fun knn(e: FloatArray, set: List<FloatArray>): Float {
        val sims = ArrayList<Float>()
        for (s in set) {
            if (s === e || s.size != e.size) continue
            sims.add(dot(e, s))
        }
        if (sims.isEmpty()) return 0f
        sims.sortDescending()
        val k = minOf(3, sims.size)
        var sum = 0f
        for (i in 0 until k) sum += sims[i]
        return sum / k
    }

    companion object {
        fun dot(a: FloatArray, b: FloatArray): Float {
            var s = 0f
            for (i in a.indices) s += a[i] * b[i]
            return s
        }
    }
}
