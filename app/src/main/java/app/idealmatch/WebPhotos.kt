package app.idealmatch

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Автоподгрузка фото из интернета: Wikimedia Commons (открытые лицензии, без ключей и регистрации).
 * Берём только вертикальные JPEG нормального размера.
 */
object WebPhotos {
    val queries = listOf(
        "woman portrait",
        "girl portrait photograph",
        "young woman",
        "woman smiling portrait",
        "woman fashion photograph",
        "model portrait woman",
        "woman outdoors photograph",
        "woman street portrait",
    )

    fun fetch(query: String, offset: Int): List<String> {
        val url = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("format", "json")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrnamespace", "6")
            .addQueryParameter("gsrsearch", "$query filetype:bitmap")
            .addQueryParameter("gsrlimit", "40")
            .addQueryParameter("gsroffset", offset.toString())
            .addQueryParameter("prop", "imageinfo")
            .addQueryParameter("iiprop", "url|size|mime")
            .addQueryParameter("iiurlwidth", "960")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "IdealMatch/1.0 (personal Android app)")
            .build()
        val text = Media.http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body?.string() ?: ""
        }
        val pages = JSONObject(text).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = ArrayList<String>()
        for (k in pages.keys()) {
            val info = pages.getJSONObject(k).optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            if (info.optString("mime") != "image/jpeg") continue
            val w = info.optInt("width")
            val h = info.optInt("height")
            if (w < 600 || h < w) continue
            val thumb = info.optString("thumburl")
            if (thumb.startsWith("https://")) out.add(thumb)
        }
        out.shuffle()
        return out
    }
}
