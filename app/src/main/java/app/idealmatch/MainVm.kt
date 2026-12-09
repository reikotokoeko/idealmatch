package app.idealmatch

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

private class Saved(
    val photos: List<Photo>,
    val labels: Map<String, Boolean>,
    val emb: Map<String, FloatArray>,
)

class MainVm(app: Application) : AndroidViewModel(app) {

    val photos = mutableStateListOf<Photo>()
    val labels = mutableStateMapOf<String, Boolean>()

    private val prefs = app.getSharedPreferences("idealmatch", Context.MODE_PRIVATE)
    private val emb = ConcurrentHashMap<String, FloatArray>()
    private val skipped = HashSet<String>()   // не загрузились в этой сессии
    private val noEmb = HashSet<String>()     // не удалось посчитать признаки
    private val embMutex = Mutex()
    private val saveMutex = Mutex()
    private var loopJob: Job? = null

    var current by mutableStateOf<Photo?>(null)
        private set
    var ranking by mutableStateOf<List<Pair<Photo, Float>>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)
    var pexelsKey by mutableStateOf(prefs.getString("pexels_key", "") ?: "")
        private set
    var busy by mutableStateOf(false)
        private set
    var embeddedCount by mutableIntStateOf(0)
        private set
    var usingModel by mutableStateOf(false)
        private set

    val likeCount: Int get() = labels.values.count { it }
    val dislikeCount: Int get() = labels.values.count { !it }

    init {
        viewModelScope.launch {
            val st = withContext(Dispatchers.IO) { readState() }
            if (st != null) {
                photos.addAll(st.photos.filter { it.source != "web" && it.source != "ai" })
                labels.putAll(st.labels)
                emb.putAll(st.emb)
            }
            embeddedCount = emb.size
            pickNext()
            refreshRanking()
            withContext(Dispatchers.IO) { Embedder.init(getApplication<Application>()) }
            usingModel = Embedder.usingModel
            if (usingModel) {
                // простые признаки несовместимы с нейросетевыми — пересчитаем
                for ((k, v) in emb) if (v.size == Embedder.FALLBACK_DIM) emb.remove(k)
                embeddedCount = emb.size
            }
            startLoop()
            topUp()
            if (pexelsKey.isBlank() && photos.isEmpty()) {
                message = "Нужен бесплатный ключ Pexels (вкладка «Источники») — тогда загрузятся живые фото"
            }
        }
    }

    // ---------- источники ----------

    fun addPinterest(input: String) {
        val rss = Pinterest.boardRssUrl(input)
        if (rss == null) {
            message = "Нужна ссылка на публичную доску вида pinterest.com/имя/доска"
            return
        }
        viewModelScope.launch {
            busy = true
            message = "Загружаю доску…"
            val res = withContext(Dispatchers.IO) { runCatching { Pinterest.fetch(rss) } }
            res.onSuccess { urls ->
                if (urls.isEmpty()) {
                    message = "Pinterest не отдал картинок. Доска должна быть публичной; иногда Pinterest блокирует такие запросы — тогда добавь фото ссылками или из галереи."
                } else {
                    val n = addUrls(urls, "pinterest")
                    message = "Добавлено фото: $n (всего в ленте: ${photos.size})"
                }
            }
            res.onFailure { message = "Не получилось загрузить доску: ${it.message}" }
            busy = false
        }
    }

    private var loadingMore = false

    fun saveKey(k: String) {
        pexelsKey = k.trim()
        prefs.edit().putString("pexels_key", pexelsKey).apply()
    }

    /** Если непросмотренных фото мало — подгружаем ещё живых фото. */
    fun topUp() {
        if (pexelsKey.isBlank()) return
        val unlabeled = photos.count { it.id !in labels && it.id !in skipped }
        if (unlabeled < 12) loadMore(silent = true)
    }

    fun loadMore(silent: Boolean = false) {
        val key = pexelsKey
        if (key.isBlank()) {
            message = "Нужен бесплатный ключ Pexels (вкладка «Источники») — тогда загрузятся живые фото"
            return
        }
        if (loadingMore) return
        loadingMore = true
        viewModelScope.launch {
            busy = true
            val q = WebPhotos.queries.random()
            val page = Random.nextInt(1, 9)
            val res = withContext(Dispatchers.IO) { runCatching { WebPhotos.fetchPexels(key, q, page) } }
            res.onSuccess { urls ->
                val n = addUrls(urls, "pexels")
                if (!silent || n == 0) message = if (n == 0) "Новых фото не нашлось, пробую другой запрос" else "Добавлено новых фото: $n"
            }
            res.onFailure { message = "Не удалось загрузить фото: ${it.message}" }
            busy = false
            loadingMore = false
            if (!silent) topUp()
        }
    }

    fun addLinks(text: String) {
        val urls = text.split(Regex("\\s+")).filter { it.startsWith("http") }
        if (urls.isEmpty()) {
            message = "Вставь прямые ссылки на картинки, каждую с новой строки"
            return
        }
        val n = addUrls(urls, "link")
        message = "Добавлено фото: $n"
    }

    fun addLocal(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        for (u in uris) {
            try {
                app.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
        val n = addUrls(uris.map { it.toString() }, "gallery")
        message = "Добавлено фото из галереи: $n"
    }

    private fun addUrls(urls: List<String>, source: String): Int {
        val known = photos.map { it.id }.toHashSet()
        var n = 0
        for (u in urls) {
            if (known.add(u)) {
                photos.add(Photo(u, u, source))
                n++
            }
        }
        if (n > 0) {
            if (current == null) pickNext()
            startLoop()
            persist()
        }
        return n
    }

    // ---------- свайпы ----------

    fun swipe(like: Boolean) {
        val p = current ?: return
        labels[p.id] = like
        pickNext()
        topUp()
        startLoop()
        viewModelScope.launch {
            ensureEmb(p)
            embeddedCount = emb.size
            persist()
            refreshRanking()
        }
    }

    fun reportBroken(p: Photo, reason: String? = null) {
        skipped.add(p.id)
        if (reason != null) message = "Фото не грузится: $reason"
        if (current?.id == p.id) pickNext()
    }

    private fun pickNext() {
        val pool = photos.filter { it.id !in labels && it.id !in skipped }
        if (pool.isEmpty()) {
            current = null
            return
        }
        val model = buildModel(labels.toMap())
        val withEmb = pool.filter { emb.containsKey(it.id) }
        // После нескольких оценок чаще показываем то, что скорее понравится, но 30% оставляем на разведку.
        val exploit = model != null && labels.size >= 6 && withEmb.isNotEmpty() && Random.nextFloat() < 0.7f
        current = if (exploit) {
            withEmb
                .sortedByDescending { p -> emb[p.id]?.let { model!!.score(it) } ?: -1f }
                .take(5)
                .random()
        } else {
            pool.random()
        }
    }

    private fun buildModel(l: Map<String, Boolean>): Taste? {
        val likes = ArrayList<FloatArray>()
        val dislikes = ArrayList<FloatArray>()
        for ((id, like) in l) {
            val e = emb[id] ?: continue
            if (like) likes.add(e) else dislikes.add(e)
        }
        if (likes.isEmpty() && dislikes.isEmpty()) return null
        return Taste(likes, dislikes)
    }

    private fun refreshRanking() {
        viewModelScope.launch {
            val ph = photos.toList()
            val l = labels.toMap()
            val r = withContext(Dispatchers.Default) {
                val t = buildModel(l) ?: return@withContext emptyList<Pair<Photo, Float>>()
                ph.filter { l[it.id] != false }
                    .mapNotNull { p -> emb[p.id]?.let { e -> Pair(p, t.score(e)) } }
                    .sortedByDescending { it.second }
                    .take(30)
            }
            ranking = r
        }
    }

    // ---------- признаки фото ----------

    private fun startLoop() {
        if (loopJob?.isActive == true) return
        loopJob = viewModelScope.launch {
            var n = 0
            while (true) {
                val ahead = photos.count { emb.containsKey(it.id) && it.id !in labels }
                if (ahead >= 10) break
                val p = photos.firstOrNull { !emb.containsKey(it.id) && it.id !in skipped && it.id !in noEmb && it.id !in labels }
                    ?: photos.firstOrNull { !emb.containsKey(it.id) && it.id !in skipped && it.id !in noEmb }
                    ?: break
                val before = emb.size
                ensureEmb(p)
                if (emb.size > before) {
                    n++
                    embeddedCount = emb.size
                    if (n % 10 == 0) {
                        refreshRanking()
                        persist()
                    }
                }
                delay(30)
            }
            refreshRanking()
            persist()
        }
    }

    private suspend fun ensureEmb(p: Photo): FloatArray? {
        emb[p.id]?.let { return it }
        val app = getApplication<Application>()
        var loadFailed = false
        val r: FloatArray? = withContext(Dispatchers.IO) {
            embMutex.withLock {
                emb[p.id] ?: run {
                    val bmp = Media.loadBitmap(app, p.url)
                    if (bmp == null) {
                        loadFailed = true
                        null
                    } else {
                        val e = Embedder.embed(bmp)
                        bmp.recycle()
                        e
                    }
                }
            }
        }
        if (r != null) {
            emb[p.id] = r
            return r
        }
        if (loadFailed) skipped.add(p.id) else noEmb.add(p.id)
        if (loadFailed && current?.id == p.id) pickNext()
        return null
    }

    // ---------- сброс ----------

    fun resetLabels() {
        labels.clear()
        skipped.clear()
        pickNext()
        refreshRanking()
        persist()
        message = "Оценки сброшены, фото остались"
    }

    fun clearAll() {
        photos.clear()
        labels.clear()
        emb.clear()
        skipped.clear()
        noEmb.clear()
        current = null
        ranking = emptyList()
        embeddedCount = 0
        persist()
        message = "Всё удалено"
    }

    // ---------- сохранение ----------

    private fun persist() {
        val ph = photos.toList()
        val lb = labels.toMap()
        val em = HashMap<String, FloatArray>(emb)
        viewModelScope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                try {
                    val o = JSONObject()
                    val arr = JSONArray()
                    for (p in ph) arr.put(JSONObject().put("id", p.id).put("url", p.url).put("src", p.source))
                    o.put("photos", arr)
                    val l = JSONObject()
                    for ((k, v) in lb) l.put(k, v)
                    o.put("labels", l)
                    val e = JSONObject()
                    for ((k, v) in em) e.put(k, enc(v))
                    o.put("emb", e)
                    val f = File(getApplication<Application>().filesDir, "state.json")
                    val tmp = File(f.path + ".tmp")
                    tmp.writeText(o.toString())
                    tmp.renameTo(f)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun readState(): Saved? {
        try {
            val f = File(getApplication<Application>().filesDir, "state.json")
            if (!f.exists()) return null
            val o = JSONObject(f.readText())
            val ph = ArrayList<Photo>()
            val arr = o.getJSONArray("photos")
            for (i in 0 until arr.length()) {
                val j = arr.getJSONObject(i)
                ph.add(Photo(j.getString("id"), j.getString("url"), j.optString("src", "link")))
            }
            val lb = HashMap<String, Boolean>()
            val lo = o.getJSONObject("labels")
            for (k in lo.keys()) lb[k] = lo.getBoolean(k)
            val em = HashMap<String, FloatArray>()
            val eo = o.getJSONObject("emb")
            for (k in eo.keys()) em[k] = dec(eo.getString(k))
            return Saved(ph, lb, em)
        } catch (e: Exception) {
            return null
        }
    }

    private fun enc(v: FloatArray): String {
        val b = ByteBuffer.allocate(v.size * 4)
        for (f in v) b.putFloat(f)
        return Base64.encodeToString(b.array(), Base64.NO_WRAP)
    }

    private fun dec(s: String): FloatArray {
        val b = ByteBuffer.wrap(Base64.decode(s, Base64.NO_WRAP))
        val out = FloatArray(b.remaining() / 4)
        for (i in out.indices) out[i] = b.getFloat()
        return out
    }
}
