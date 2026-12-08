package app.idealmatch

import android.net.Uri
import okhttp3.Request
import java.io.IOException

/**
 * Берёт картинки из публичной доски Pinterest через её RSS-ленту (без ключей и входа в аккаунт).
 * Работает только для публичных досок: pinterest.com/имя/доска
 */
object Pinterest {
    private val imageRx =
        Regex("https://i\\.pinimg\\.com/\\d+x/[A-Za-z0-9_/\\-.]+?\\.(?:jpg|jpeg|png|webp)")
    private val sizeRx = Regex("^https://i\\.pinimg\\.com/\\d+x/")

    fun boardRssUrl(input: String): String? {
        var u = input.trim()
        if (u.isEmpty()) return null
        if (!u.startsWith("http")) u = "https://$u"
        val uri = Uri.parse(u)
        val host = uri.host ?: return null
        if (!host.contains("pinterest.")) return null
        val segs = uri.pathSegments.filter { it.isNotEmpty() }
        if (segs.size < 2) return null
        val user = segs[0]
        if (user == "pin" || user == "search" || user == "ideas") return null
        val board = segs[1].removeSuffix(".rss")
        return "https://$host/${Uri.encode(user)}/${Uri.encode(board)}.rss"
    }

    /** Возвращает ссылки на картинки в хорошем размере. Бросает исключение при сетевой ошибке. */
    fun fetch(rssUrl: String): List<String> {
        val req = Request.Builder().url(rssUrl).header("User-Agent", Media.UA).build()
        val text = Media.http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Pinterest ответил кодом ${r.code}")
            r.body?.string() ?: ""
        }
        val out = LinkedHashSet<String>()
        for (m in imageRx.findAll(text)) {
            out.add(sizeRx.replace(m.value, "https://i.pinimg.com/736x/"))
        }
        return out.toList()
    }
}
