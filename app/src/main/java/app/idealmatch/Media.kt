package app.idealmatch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.max

object Media {
    const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    const val WIKI_UA = "IdealMatch/1.0 (personal Android app)"

    fun uaForUrl(url: String): String = if (url.contains("wikimedia.org")) WIKI_UA else UA

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    /** Загружает картинку (по ссылке или из галереи) в уменьшенном виде. Возвращает null при ошибке. */
    private fun fetchBytes(ctx: Context, url: String): ByteArray? {
        if (url.startsWith("content://")) {
            val stream = ctx.contentResolver.openInputStream(Uri.parse(url)) ?: return null
            return stream.use { it.readBytes() }
        }
        val req = Request.Builder().url(url).header("User-Agent", uaForUrl(url)).build()
        return http.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body?.bytes() else null
        }
    }

    suspend fun loadBitmap(ctx: Context, url: String, maxSide: Int = 512): Bitmap? {
        try {
            if (!url.startsWith("content://")) {
                // Через Coil: картинка скачивается один раз и для ленты, и для анализа
                val req = ImageRequest.Builder(ctx).data(url).size(maxSide, maxSide).allowHardware(false).build()
                val res = ctx.imageLoader.execute(req)
                val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return null
                return bmp.copy(Bitmap.Config.ARGB_8888, false)
            }
            val bytes = fetchBytes(ctx, url) ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (e: Exception) {
            return null
        }
    }
}
