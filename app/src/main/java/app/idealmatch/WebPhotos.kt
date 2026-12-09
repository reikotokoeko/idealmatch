package app.idealmatch

import android.net.Uri
import kotlin.random.Random

/**
 * Генерация фото нейросетью (бесплатный сервис Pollinations, без ключей).
 * Это изображения несуществующих взрослых девушек; типаж задаётся случайными описаниями,
 * чтобы приложение могло разобраться, что именно тебе нравится.
 */
object WebPhotos {
    private val ages = listOf("in her early 20s", "in her mid 20s", "in her late 20s", "in her early 30s")
    private val origins = listOf(
        "Slavic", "Scandinavian", "Mediterranean", "East Asian", "Latina",
        "Black", "South Asian", "Middle Eastern", "mixed-race",
    )
    private val hair = listOf(
        "long blonde hair", "short brunette bob", "long dark brown wavy hair", "red hair",
        "straight black hair", "curly hair", "pixie cut", "high ponytail", "shoulder-length auburn hair",
        "braids",
    )
    private val styles = listOf(
        "sporty look", "elegant style", "casual street style", "natural no-makeup look",
        "glamorous makeup", "alternative style", "girl-next-door look", "wearing glasses",
        "tomboy style", "bohemian style", "soft smile", "confident look",
    )
    private val outfits = listOf(
        "a casual t-shirt and jeans", "a summer dress", "a cozy knit sweater", "a leather jacket",
        "sportswear", "a blouse", "a denim jacket", "a hoodie", "an elegant black dress",
    )
    private val places = listOf(
        "in a cafe", "on a city street", "in a park", "at home by a window", "at golden hour outdoors",
        "at a seaside promenade", "in a bookstore", "on a rooftop", "in a modern apartment",
    )

    fun generate(n: Int): List<String> {
        val out = ArrayList<String>()
        repeat(n) {
            val prompt = "candid smartphone photo of a woman ${ages.random()}, ${origins.random()} look, " +
                "${hair.random()}, ${styles.random()}, wearing ${outfits.random()}, ${places.random()}, " +
                "face clearly visible, looking at the camera, natural light, realistic, sharp focus"
            val seed = Random.nextInt(1, 1_000_000_000)
            out.add(
                "https://image.pollinations.ai/prompt/${Uri.encode(prompt)}" +
                    "?width=768&height=1024&seed=$seed&nologo=true"
            )
        }
        return out
    }
}
