package app.idealmatch

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory

/** Общий загрузчик картинок: ставит нормальный User-Agent (Wikimedia отклоняет запросы без него). */
class IdealApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val client = Media.http.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request()
                val ua = Media.uaForUrl(req.url.toString())
                chain.proceed(req.newBuilder().header("User-Agent", ua).build())
            }
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(client)
            .crossfade(true)
            .build()
    }
}
