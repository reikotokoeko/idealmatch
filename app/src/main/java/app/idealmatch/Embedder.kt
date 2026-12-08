package app.idealmatch

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.sqrt

/**
 * Превращает фото в вектор признаков (эмбеддинг) на самом телефоне.
 * Модель MobileNetV3 (~4 МБ) скачивается один раз при первом запуске.
 * Если скачать не удалось, работает простой режим по цветам.
 */
object Embedder {
    private const val MODEL_URL =
        "https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/latest/mobilenet_v3_small.tflite"
    const val FALLBACK_DIM = 192

    private var embedder: ImageEmbedder? = null
    private var tried = false

    var usingModel = false
        private set

    @Synchronized
    fun init(ctx: Context) {
        if (tried) return
        tried = true
        try {
            val f = File(ctx.filesDir, "mobilenet_v3_small.tflite")
            if (!f.exists() || f.length() < 100_000) {
                val req = Request.Builder().url(MODEL_URL).build()
                Media.http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    val tmp = File(f.path + ".part")
                    r.body!!.byteStream().use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                    tmp.renameTo(f)
                }
            }
            val bytes = f.readBytes()
            val buf = ByteBuffer.allocateDirect(bytes.size)
            buf.put(bytes)
            buf.rewind()
            val options = ImageEmbedder.ImageEmbedderOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buf).build())
                .setRunningMode(RunningMode.IMAGE)
                .setL2Normalize(true)
                .build()
            embedder = ImageEmbedder.createFromOptions(ctx, options)
            usingModel = true
        } catch (t: Throwable) {
            embedder = null
            usingModel = false
        }
    }

    fun embed(bmp: Bitmap): FloatArray? {
        val e = embedder ?: return fallback(bmp)
        return try {
            val res = e.embed(BitmapImageBuilder(bmp).build())
            res.embeddingResult().embeddings()[0].floatEmbedding().copyOf()
        } catch (t: Throwable) {
            null
        }
    }

    private fun fallback(bmp: Bitmap): FloatArray {
        val s = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val px = IntArray(64)
        s.getPixels(px, 0, 8, 0, 0, 8, 8)
        val out = FloatArray(FALLBACK_DIM)
        for (i in 0 until 64) {
            val c = px[i]
            out[i * 3] = ((c shr 16) and 0xFF) / 255f
            out[i * 3 + 1] = ((c shr 8) and 0xFF) / 255f
            out[i * 3 + 2] = (c and 0xFF) / 255f
        }
        var mean = 0f
        for (v in out) mean += v
        mean /= out.size
        var n = 0f
        for (i in out.indices) {
            out[i] -= mean
            n += out[i] * out[i]
        }
        n = sqrt(n)
        if (n > 1e-6f) for (i in out.indices) out[i] /= n
        return out
    }
}
