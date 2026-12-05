package app.tadtor.cover

import app.tadtor.httpGet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// Cover search ported from LocalPod (CoverTools.kt + the name matching in Lyrics.kt): same terms, same sources,
// same order (iTunes Thai store first, then Deezer), same "title and artist both match" rule.

class CoverHit(val thumb: String, val full: String, val title: String, val artist: String, val source: String, val confident: Boolean)

object Names {
    // Titles from files carry extras: (Official MV), [Lyrics], feat. ..., artist "xxx - Topic" / "xxx Official"
    fun cleanTitle(s: String) = s
        .replace(Regex("""\s*[(\[【「].*?[)\]】」]"""), "")
        .replace(Regex("""(?i)\s+(feat\.?|ft\.?|featuring)\s+.*$"""), "")
        .replace(Regex("""(?i)\.(mp3|m4a|flac|wav|ogg|opus|aac)$"""), "")
        .trim()

    fun cleanArtist(s: String) = s
        .replace(Regex("""(?i)\s*-\s*topic$"""), "")
        .replace(Regex("""(?i)\s*(official|vevo)$"""), "")
        .replace(Regex("""(?i)\s+(feat\.?|ft\.?|featuring)\s+.*$"""), "")
        .trim()

    // Compare ignoring case, spaces and punctuation (Thai letters and their vowel/tone marks are kept).
    private fun norm(s: String) = s.lowercase().replace(Regex("""[^\p{L}\p{M}\p{N}]"""), "")

    private fun sameNorm(x: String, y: String) =
        x.isNotEmpty() && y.isNotEmpty() && (x == y || (minOf(x.length, y.length) >= 4 &&
            // one name inside the other only counts when it is at least half as long
            minOf(x.length, y.length) * 2 >= maxOf(x.length, y.length) && (x.contains(y) || y.contains(x))))

    // Thai titles in files sometimes lose vowel/tone marks: compare again with the marks stripped.
    private fun same(a: String, b: String): Boolean {
        val x = norm(a)
        val y = norm(b)
        return sameNorm(x, y) || sameNorm(x.replace(Regex("""\p{M}"""), ""), y.replace(Regex("""\p{M}"""), ""))
    }

    private val genericWords = setOf("the", "and", "band", "official", "feat", "with", "music", "topic", "vevo", "ft")

    private fun words(s: String) = s.lowercase().split(Regex("""[\s,&/、;+×x]+|\bfeat\.?|\bft\.?""")).map { norm(it) }
        .filter { it.length >= 3 && it !in genericWords }.toSet()

    fun sameArtist(a: String, b: String) = same(a, b) || words(a).intersect(words(b)).isNotEmpty()

    class Parsed(val pairs: List<Pair<String, String>>, val titles: List<String>, val artists: List<String>, val tokens: List<String>)

    // Channel / label names, not real artists
    private val channelWords = Regex("""(?i)official|music|records?|entertainment|channel|studio|label|vevo|topic|\btv\b""")

    // Bracketed bits that are not a title
    private val junkBracket = Regex("""(?i)official|\bmv\b|m/v|video|audio|lyric|visuali[sz]er|feat|\bft\b|prod|live|\b4k\b|\bhd\b|remaster|teaser|version|ver\.""")

    fun parse(title: String, artist: String): Parsed {
        val raw = title.trim()
        val cleaned = cleanTitle(raw).ifBlank { raw }
        val a = cleanArtist(artist).takeUnless { it.isBlank() || it.startsWith("<unknown", true) || it == "ไม่ทราบศิลปิน" }
        val realArtist = a?.takeUnless { channelWords.containsMatchIn(it) }
        val pairs = LinkedHashSet<Pair<String, String>>()
        val parts = cleaned.split(Regex("""\s+[-–—|]\s+"""), limit = 2).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size == 2) {
            if (realArtist != null && sameArtist(parts[0], realArtist)) pairs.add(parts[1] to realArtist)
            else if (realArtist != null && sameArtist(parts[1], realArtist)) pairs.add(parts[0] to realArtist)
            else {
                // unknown which side is the artist: try both ("song - artist" is more common on Thai labels)
                pairs.add(parts[0] to parts[1])
                pairs.add(parts[1] to parts[0])
                if (realArtist != null) pairs.add(cleaned to realArtist)
            }
        } else {
            pairs.add(cleaned to (realArtist ?: ""))
        }
        // A bracketed name such as (Extraordinary) may be the name the stores use
        val mainArtist = pairs.first().second
        for (m in Regex("""[(\[【「]([^)\]】」]+)[)\]】」]""").findAll(raw)) {
            val alt = m.groupValues[1].trim()
            if (alt.length >= 2 && !junkBracket.containsMatchIn(alt) && !sameArtist(alt, mainArtist)) pairs.add(alt to mainArtist)
        }
        if (a != null && realArtist == null && parts.size < 2) pairs.add(cleaned to a) // only a channel name: last resort
        val titles = pairs.map { it.first }.distinct()
        val artists = pairs.map { it.second }.filter { it.isNotBlank() && !channelWords.containsMatchIn(it) }.distinct()
        val tokens = artists.flatMap { words(it) }.distinct()
        return Parsed(pairs.toList(), titles, artists, tokens)
    }

    // Artist unknown: the whole title must match. Artist known (and matching): small title differences are fine.
    fun matchTitle(n: Parsed, name: String): Boolean {
        if (n.artists.isNotEmpty()) return n.titles.any { same(it, name) || same(it, cleanTitle(name)) }
        fun exact(a: String, b: String): Boolean {
            val x = norm(cleanTitle(a)); val y = norm(cleanTitle(b))
            return x.isNotEmpty() && (x == y || x.replace(Regex("""\p{M}"""), "") == y.replace(Regex("""\p{M}"""), ""))
        }
        return n.titles.any { exact(it, name) }
    }

    fun matchArtist(n: Parsed, name: String) = n.artists.isEmpty() || n.artists.any { sameArtist(it, name) }
}

object CoverSearch {
    private val json = Json { ignoreUnknownKeys = true }

    private fun getJson(url: String): JsonObject? =
        httpGet(url)?.let { runCatching { json.parseToJsonElement(it.decodeToString()).jsonObject }.getOrNull() }

    private fun enc(s: String) = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xFF).toChar()
            if (c.isLetterOrDigit() && c.code < 128 || c == '-' || c == '_' || c == '.' || c == '~') append(c)
            else append('%').append("0123456789ABCDEF"[(b.toInt() shr 4) and 0xF]).append("0123456789ABCDEF"[b.toInt() and 0xF])
        }
    }

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    /** [query] is what the user typed; null means use the file's title and artist. Matching hits come first. */
    fun search(title: String, artist: String, query: String?): List<CoverHit> {
        val n = Names.parse(title, artist)
        val terms = LinkedHashSet<String>()
        if (!query.isNullOrBlank()) terms.add(query.trim())
        else for ((t, a) in n.pairs.take(3)) {
            terms.add("$t $a".trim())
            for (tok in n.tokens.take(2)) terms.add("$t $tok")
        }
        val hits = LinkedHashMap<String, CoverHit>()
        fun add(thumb: String, full: String, t: String, a: String, src: String) {
            if (full.isBlank() || full in hits) return
            val ok = Names.matchTitle(n, t) && Names.matchArtist(n, a)
            hits[full] = CoverHit(thumb, full, t, a, src, ok)
        }
        for (term in terms.take(4)) {
            getJson("https://itunes.apple.com/search?entity=song&limit=8&country=TH&term=${enc(term)}")?.let { body ->
                for (e in body["results"] as? JsonArray ?: JsonArray(emptyList())) {
                    val o = e as? JsonObject ?: continue
                    val art = o.str("artworkUrl100")
                    if (art.isNotBlank()) add(art.replace("100x100bb", "300x300bb"), art.replace("100x100bb", "1000x1000bb"), o.str("trackName"), o.str("artistName"), "iTunes")
                }
            }
            getJson("https://api.deezer.com/search?limit=6&q=${enc(term)}")?.let { body ->
                for (e in body["data"] as? JsonArray ?: JsonArray(emptyList())) {
                    val o = e as? JsonObject ?: continue
                    val al = o["album"] as? JsonObject ?: continue
                    add(al.str("cover_medium"), al.str("cover_xl"), o.str("title"), (o["artist"] as? JsonObject)?.str("name").orEmpty(), "Deezer")
                }
            }
            if (query == null && hits.values.count { it.confident } >= 3) break
        }
        return hits.values.sortedByDescending { it.confident }
    }
}
