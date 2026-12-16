package com.example.data.dictionary

import com.example.data.model.LyricAnalyzer
import com.example.ui.components.OfflineRhymeFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class RhymeCandidate(
    val word: String,
    val syllables: Int,
    val isFromLyrics: Boolean = false
)

data class RhymeLookupResult(
    val targetWord: String,
    val perfect: List<RhymeCandidate>,
    val slant: List<RhymeCandidate>,
    val advanced: List<RhymeCandidate> = emptyList(),
    val usedAdvancedSearch: Boolean = false,
    val isFromNetwork: Boolean
)

internal data class ParsedRhymeZoneWord(
    val word: String,
    val syllables: Int,
    val score: Int,
    val frequency: Double,
    val pron: String,
    val isQueryEcho: Boolean = false
)

/**
 * Queries RhymeZone's live API endpoints:
 * - Perfect Rhymes + automatic Advanced Search: /api/words?k=rza&arhy=1&max=1000&qe=sl&md=fpr&sl=<w>
 * - Slant / Near Rhyme Finder (typeofrhyme=nry): /api/words?k=rznry&max=500&md=fpr&sl=<w>
 * and feeds full pronunciations & rhyme sets directly into LyricAnalyzer.
 */
object RhymeService {
    internal data class CachedRemoteResult(
        val perfect: List<ParsedRhymeZoneWord>,
        val slant: List<ParsedRhymeZoneWord>,
        val advanced: List<ParsedRhymeZoneWord>,
        val usedAdvancedSearch: Boolean
    )

    private const val RHYMEZONE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val remoteCache = ConcurrentHashMap<String, CachedRemoteResult>()
    private val inFlightLookups = ConcurrentHashMap.newKeySet<String>()
    private val validWordRegex = Regex("^[a-zA-Z'\\- ]+$")
    private val sectionHeaderRegex = Regex("^\\s*\\[.+?]\\s*$")
    private val nonAlphaRegex = Regex("[^a-z]")

    private val detectorStopWords = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "do",
        "for", "from", "had", "has", "have", "he", "her", "hers", "him", "his",
        "i", "if", "in", "into", "is", "it", "its", "la", "me", "my",
        "na", "no", "not", "of", "oh", "on", "or", "our", "out", "she",
        "so", "that", "the", "their", "them", "then", "there", "these", "they", "this",
        "to", "uh", "up", "us", "was", "we", "were", "what", "when", "where",
        "who", "why", "will", "with", "would", "yeah", "you", "your"
    )

    suspend fun lookupRhymes(
        rawTarget: String,
        songVocab: List<String> = emptyList()
    ): RhymeLookupResult = withContext(Dispatchers.IO) {
        val cleanedTarget = normalizeTarget(rawTarget)
        if (cleanedTarget.isBlank()) {
            return@withContext RhymeLookupResult(
                targetWord = "",
                perfect = emptyList(),
                slant = emptyList(),
                advanced = emptyList(),
                usedAdvancedSearch = false,
                isFromNetwork = false
            )
        }

        val songVocabSet = songVocab.map { it.lowercase() }.toSet()
        val remote = fetchAndCacheWord(cleanedTarget, maxPerfect = 1000, maxSlant = 500)
        val offline = if (remote == null || (remote.perfect.isEmpty() && remote.slant.isEmpty() && remote.advanced.isEmpty())) {
            OfflineRhymeFinder.findRhymes(cleanedTarget, songVocab)
        } else {
            OfflineRhymeFinder.findRhymes(cleanedTarget, emptyList()).let { local ->
                val songMatches = songVocab.filter { w ->
                    val lw = w.lowercase()
                    lw in local.perfect.map { it.lowercase() } ||
                        lw in local.slant.map { it.lowercase() }
                }
                if (songMatches.isEmpty()) com.example.ui.components.OfflineRhymeResults(emptyList(), emptyList())
                else OfflineRhymeFinder.findRhymes(cleanedTarget, songMatches)
            }
        }

        mergeResults(
            targetWord = cleanedTarget,
            remote = remote,
            offlinePerfect = offline.perfect,
            offlineSlant = offline.slant,
            songVocabSet = songVocabSet
        )
    }

    /**
     * Fetches RhymeZone exact & slant rhyme sets for unique end words (and intra-line content words)
     * in the given lyrics and updates LyricAnalyzer's live RhymeZone oracle.
     */
    suspend fun syncLyricsWithRhymeZone(lyrics: String) = withContext(Dispatchers.IO) {
        if (lyrics.isBlank()) return@withContext
        val rawLines = lyrics.split("\n")
        val prioritizedWords = LinkedHashSet<String>()

        for (line in rawLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || sectionHeaderRegex.matches(trimmed)) continue
            val endWord = LyricAnalyzer.extractEndWord(trimmed)
            val norm = normalizeTarget(endWord)
            if (norm.length >= 2) prioritizedWords.add(norm)
        }

        for (line in rawLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || sectionHeaderRegex.matches(trimmed)) continue
            val tokens = trimmed.split(Regex("\\s+"))
            if (tokens.size < 2) continue
            for (tok in tokens) {
                val norm = normalizeTarget(tok)
                if (norm.length >= 2 && norm !in detectorStopWords) {
                    prioritizedWords.add(norm)
                }
            }
        }

        val pending = prioritizedWords
            .filter { w ->
                !LyricAnalyzer.hasRhymeZoneEntry(w) &&
                    !remoteCache.containsKey(w) &&
                    inFlightLookups.add(w)
            }
            .take(48)

        if (pending.isEmpty()) return@withContext

        val semaphore = Semaphore(6)
        try {
            coroutineScope {
                pending.map { word ->
                    async {
                        semaphore.withPermit {
                            fetchAndCacheWord(word, maxPerfect = 500, maxSlant = 400)
                        }
                    }
                }.awaitAll()
            }
        } finally {
            pending.forEach { inFlightLookups.remove(it) }
        }
    }

    private suspend fun fetchAndCacheWord(
        cleanedWord: String,
        maxPerfect: Int,
        maxSlant: Int
    ): CachedRemoteResult? {
        remoteCache[cleanedWord]?.let { existing ->
            if (!LyricAnalyzer.hasRhymeZoneEntry(cleanedWord)) {
                recordOracle(cleanedWord, existing)
            }
            return existing
        }
        val fetched = fetchFromRhymeZone(cleanedWord, maxPerfect = maxPerfect, maxSlant = maxSlant)
        if (fetched != null) {
            remoteCache[cleanedWord] = fetched
            recordOracle(cleanedWord, fetched)
        }
        return fetched
    }

    private fun recordOracle(cleanedWord: String, cached: CachedRemoteResult) {
        val slantPool = if (cached.slant.isNotEmpty()) {
            cached.slant.filter { !it.word.contains(' ') }.map { it.word }
        } else {
            cached.advanced.filter { !it.word.contains(' ') }.map { it.word }
        }
        LyricAnalyzer.recordRhymeZoneEntry(
            rawWord = cleanedWord,
            perfectWords = cached.perfect.filter { !it.word.contains(' ') }.map { it.word },
            slantWords = slantPool
        )
    }

    internal fun normalizeTarget(rawTarget: String): String {
        val cleaned = rawTarget.trim()
            .lowercase()
            .replace(Regex("[^a-z'\\-]"), "")
            .trim('\'', '-')
        if (cleaned.endsWith("in'") && cleaned.length >= 5) {
            return cleaned.dropLast(1) + "g"
        }
        if (cleaned.endsWith("'s") && cleaned.length >= 4) {
            return cleaned.dropLast(2)
        }
        return nonAlphaRegex.replace(cleaned.replace("-", " ").trim(), "").ifBlank {
            cleaned.replace("'", "")
        }
    }

    private suspend fun fetchFromRhymeZone(
        target: String,
        maxPerfect: Int = 1000,
        maxSlant: Int = 500
    ): CachedRemoteResult? = coroutineScope {
        val encoded = URLEncoder.encode(target, "UTF-8")
        // Endpoint 1: RhymeZone exact rhymes + automatic Advanced Search (arhy=1)
        val rzaDeferred = async {
            fetchEndpoint("https://www.rhymezone.com/api/words?k=rza&arhy=1&max=$maxPerfect&qe=sl&md=fpr&sl=$encoded")
        }
        // Endpoint 2: RhymeZone Slant Rhyme Finder (typeofrhyme=nry)
        val nryDeferred = async {
            fetchEndpoint("https://www.rhymezone.com/api/words?k=rznry&max=$maxSlant&md=fpr&sl=$encoded")
        }

        val rzaRes = rzaDeferred.await()
        val nryRes = nryDeferred.await()
        if (rzaRes == null && nryRes == null) {
            return@coroutineScope null
        }

        val nonQueryRza = rzaRes.orEmpty().filter { !it.isQueryEcho && !endsWithSameWord(it.word, target) }
        val exactFromRza = nonQueryRza.filter { it.score >= 100 }
        var advancedFromRza = nonQueryRza.filter { it.score < 100 }

        val exactWordsLower = exactFromRza.map { it.word }.toSet()
        val nonQueryNry = nryRes.orEmpty().filter {
            !it.isQueryEcho &&
                !endsWithSameWord(it.word, target) &&
                it.word !in exactWordsLower
        }

        // If exact & slant are both empty and arhy=1 didn't yield anything, query spelling sound-alike advanced fallback
        if (exactFromRza.isEmpty() && nonQueryNry.isEmpty() && advancedFromRza.isEmpty()) {
            val spRes = fetchEndpoint("https://www.rhymezone.com/api/words?k=rza&arhy=1&max=100&md=fpr&sp=$encoded")
            if (spRes != null) {
                advancedFromRza = spRes.filter { !it.isQueryEcho && !endsWithSameWord(it.word, target) }
            }
        }

        val usedAdvanced = exactFromRza.isEmpty() && advancedFromRza.isNotEmpty()
        CachedRemoteResult(
            perfect = exactFromRza,
            slant = nonQueryNry,
            advanced = advancedFromRza,
            usedAdvancedSearch = usedAdvanced
        )
    }

    private fun endsWithSameWord(candidate: String, target: String): Boolean {
        val lastTok = candidate.trim().lowercase().split(' ').lastOrNull()?.replace(nonAlphaRegex, "") ?: ""
        val cleanTarget = target.lowercase().replace(nonAlphaRegex, "")
        return lastTok == cleanTarget
    }

    private fun fetchEndpoint(urlString: String): List<ParsedRhymeZoneWord>? {
        return runCatching {
            val url = URL(urlString)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7500
                readTimeout = 7500
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", RHYMEZONE_USER_AGENT)
                setRequestProperty("Referer", "https://www.rhymezone.com/")
            }
            try {
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    parseRhymeZoneJson(body)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    internal fun parseRhymeZoneJson(jsonText: String): List<ParsedRhymeZoneWord> {
        val arr = JSONArray(jsonText)
        val out = ArrayList<ParsedRhymeZoneWord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val word = obj.optString("word", "").trim().lowercase()
            if (word.length < 2) continue
            if (!validWordRegex.matches(word)) continue
            if (word.count { it == ' ' } > 1) continue

            val rawSyllables = obj.optInt("numSyllables", 0)
            val syllables = if (rawSyllables > 0) rawSyllables else LyricAnalyzer.countWordSyllables(word).coerceAtLeast(1)
            val score = obj.optInt("score", 0)

            var freq = 0.0
            var pron = ""
            var isQuery = false
            val tags = obj.optJSONArray("tags")
            if (tags != null) {
                for (t in 0 until tags.length()) {
                    val tag = tags.optString(t, "")
                    when {
                        tag == "query" -> isQuery = true
                        tag.startsWith("f:") -> freq = tag.removePrefix("f:").toDoubleOrNull() ?: 0.0
                        tag.startsWith("pron:") -> pron = tag.removePrefix("pron:").trim()
                    }
                }
            }

            if (pron.isNotEmpty() && !word.contains(' ')) {
                LyricAnalyzer.learnPrimaryStressedArpabet(word, pron)
            }

            if (!isQuery) {
                out += ParsedRhymeZoneWord(
                    word = word,
                    syllables = syllables,
                    score = score,
                    frequency = freq,
                    pron = pron,
                    isQueryEcho = false
                )
            }
        }
        return out
    }

    internal fun mergeResults(
        targetWord: String,
        remote: CachedRemoteResult?,
        offlinePerfect: List<String>,
        offlineSlant: List<String>,
        songVocabSet: Set<String>
    ): RhymeLookupResult {
        val cleanTargetAlpha = targetWord.replace("'", "").replace("-", "")

        data class RankedEntry(
            val word: String,
            val syllables: Int,
            val isFromLyrics: Boolean,
            val isSingleWord: Boolean,
            val rankWeight: Double
        )

        val perfectMap = linkedMapOf<String, RankedEntry>()
        val slantMap = linkedMapOf<String, RankedEntry>()
        val advancedMap = linkedMapOf<String, RankedEntry>()

        fun acceptCandidate(raw: String): Boolean {
            val stripped = raw.replace("'", "").replace("-", "")
            return raw.isNotBlank() && stripped != cleanTargetAlpha && !endsWithSameWord(raw, cleanTargetAlpha)
        }

        val hasAuthoritativeRemote = remote != null &&
            (remote.perfect.isNotEmpty() || remote.slant.isNotEmpty() || remote.advanced.isNotEmpty())

        fun putInto(map: MutableMap<String, RankedEntry>, list: List<ParsedRhymeZoneWord>) {
            for (item in list) {
                if (!acceptCandidate(item.word)) continue
                val isSingle = !item.word.contains(' ')
                val weight = (item.score.toDouble() * 10.0) +
                    (item.frequency * 25.0) +
                    if (item.word in songVocabSet) 20_000.0 else 0.0
                val prev = map[item.word]
                if (prev == null || weight > prev.rankWeight) {
                    map[item.word] = RankedEntry(
                        word = item.word,
                        syllables = item.syllables,
                        isFromLyrics = item.word in songVocabSet,
                        isSingleWord = isSingle,
                        rankWeight = weight
                    )
                }
            }
        }

        if (remote != null) {
            putInto(perfectMap, remote.perfect)
            putInto(slantMap, remote.slant.filter { it.word !in perfectMap })
            putInto(advancedMap, remote.advanced.filter { it.word !in perfectMap && it.word !in slantMap })
        }

        val lyricOnly = hasAuthoritativeRemote
        for (w in offlinePerfect) {
            val clean = w.lowercase()
            if (!acceptCandidate(clean)) continue
            if (lyricOnly && clean !in songVocabSet) continue
            if (clean !in perfectMap) {
                perfectMap[clean] = RankedEntry(
                    word = clean,
                    syllables = LyricAnalyzer.countWordSyllables(clean).coerceAtLeast(1),
                    isFromLyrics = clean in songVocabSet,
                    isSingleWord = true,
                    rankWeight = if (clean in songVocabSet) 22_000.0 else 650.0
                )
            }
            slantMap.remove(clean)
        }

        for (w in offlineSlant) {
            val clean = w.lowercase()
            if (!acceptCandidate(clean) || clean in perfectMap) continue
            if (lyricOnly && clean !in songVocabSet) continue
            if (clean !in slantMap) {
                slantMap[clean] = RankedEntry(
                    word = clean,
                    syllables = LyricAnalyzer.countWordSyllables(clean).coerceAtLeast(1),
                    isFromLyrics = clean in songVocabSet,
                    isSingleWord = true,
                    rankWeight = if (clean in songVocabSet) 22_000.0 else 500.0
                )
            }
        }

        val comparator = compareByDescending<RankedEntry> { it.isFromLyrics }
            .thenBy { it.syllables }
            .thenByDescending { it.isSingleWord }
            .thenByDescending { it.rankWeight }
            .thenBy { it.word }

        val perfectOut = perfectMap.values.sortedWith(comparator).map {
            RhymeCandidate(word = it.word, syllables = it.syllables, isFromLyrics = it.isFromLyrics)
        }
        val slantOut = slantMap.values.sortedWith(comparator).map {
            RhymeCandidate(word = it.word, syllables = it.syllables, isFromLyrics = it.isFromLyrics)
        }
        val advancedOut = advancedMap.values.sortedWith(comparator).map {
            RhymeCandidate(word = it.word, syllables = it.syllables, isFromLyrics = it.isFromLyrics)
        }

        return RhymeLookupResult(
            targetWord = targetWord,
            perfect = perfectOut,
            slant = slantOut,
            advanced = advancedOut,
            usedAdvancedSearch = (remote?.usedAdvancedSearch == true) || (perfectOut.isEmpty() && advancedOut.isNotEmpty()),
            isFromNetwork = remote != null
        )
    }
}
