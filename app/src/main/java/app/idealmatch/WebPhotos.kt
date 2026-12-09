package app.idealmatch

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Живые фото из Pexels: бесплатный сток настоящих фотографий (нужен бесплатный API-ключ pexels.com/api).
 * Запросы разные, чтобы типажи были разнообразными; берём только вертикальные кадры.
 */
object WebPhotos {
    val queries = listOf(
        "woman portrait",
        "young woman smiling",
        "girl portrait natural light",
        "woman street style portrait",
        "woman fashion portrait",
        "woman lifestyle outdoors",
        "woman close up face",
        "girl casual portrait",
        "woman cafe portrait",
        "woman model portrait",
        "brunette woman portrait",
        "blonde woman portrait",
        "redhead woman portrait",
        "asian woman portrait",
        "latina woman portrait",
        "black woman portrait",
    )

    fun fetchPexels(key: String, query: String, page: Int): List<String> {
        val url = "https://api.pexels.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("orientation", "portrait")
            .addQueryParameter("per_page", "40")
            .addQueryParameter("page", page.toString())
            .build()
        val req = Request.Builder().url(url).header("Authorization", key.trim()).build()
        val text = Media.http.newCall(req).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw IOException("ключ Pexels не подошёл, проверь его")
            if (!r.isSuccessful) throw IOException("Pexels ответил кодом ${r.code}")
            r.body?.string() ?: ""
        }
        val arr = JSONObject(text).optJSONArray("photos") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val src = arr.getJSONObject(i).optJSONObject("src") ?: continue
            val u = src.optString("portrait")
            if (u.startsWith("https://")) out.add(u)
        }
        out.shuffle()
        return out
    }
}
