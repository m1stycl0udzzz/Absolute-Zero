package com.example.data.dictionary

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DictionaryDefinitionItem(
    val definition: String,
    val example: String = "",
    val synonyms: List<String> = emptyList()
)

data class DictionaryMeaningGroup(
    val partOfSpeech: String,
    val definitions: List<DictionaryDefinitionItem>
)

data class DictionaryEntryResult(
    val word: String,
    val phonetic: String = "",
    val meanings: List<DictionaryMeaningGroup>,
    val isFromCacheOrFallback: Boolean = false
)

object DictionaryService {
    suspend fun lookupWord(rawWord: String): Result<DictionaryEntryResult> = withContext(Dispatchers.IO) {
        val cleaned = rawWord.trim().lowercase().replace(Regex("[^a-z\\-' ]"), "").trim()
        val queryWord = cleaned.substringBefore(" ").trim('-', '\'')
        if (queryWord.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a word to define."))
        }
        runCatching {
            val encoded = URLEncoder.encode(queryWord, "UTF-8")
            val url = URL("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AbsoluteZeroStudio/11.0")
            }
            try {
                val code = conn.responseCode
                if (code == 200) {
                    val jsonBody = conn.inputStream.bufferedReader().use { it.readText() }
                    parseApiJson(queryWord, jsonBody)
                } else {
                    offlineFallback(queryWord)
                        ?: throw IllegalStateException("No dictionary entry found for \"$queryWord\".")
                }
            } finally {
                conn.disconnect()
            }
        }.recoverCatching { err ->
            offlineFallback(queryWord) ?: throw err
        }
    }

    internal fun parseApiJson(fallbackWord: String, jsonText: String): DictionaryEntryResult {
        val rootArray = JSONArray(jsonText)
        if (rootArray.length() == 0) {
            throw IllegalStateException("No definitions found.")
        }
        var resolvedWord = fallbackWord
        var resolvedPhonetic = ""
        val groupedMeanings = linkedMapOf<String, MutableList<DictionaryDefinitionItem>>()

        for (i in 0 until rootArray.length()) {
            val entryObj = rootArray.optJSONObject(i) ?: continue
            val wordText = entryObj.optString("word", "").trim()
            if (wordText.isNotBlank() && resolvedWord == fallbackWord) {
                resolvedWord = wordText
            }
            if (resolvedPhonetic.isBlank()) {
                resolvedPhonetic = entryObj.optString("phonetic", "").trim()
                if (resolvedPhonetic.isBlank()) {
                    val phoneticsArr = entryObj.optJSONArray("phonetics")
                    if (phoneticsArr != null) {
                        for (p in 0 until phoneticsArr.length()) {
                            val t = phoneticsArr.optJSONObject(p)?.optString("text", "")?.trim().orEmpty()
                            if (t.isNotBlank()) {
                                resolvedPhonetic = t
                                break
                            }
                        }
                    }
                }
            }

            val meaningsArr = entryObj.optJSONArray("meanings") ?: continue
            for (m in 0 until meaningsArr.length()) {
                val meaningObj = meaningsArr.optJSONObject(m) ?: continue
                val pos = meaningObj.optString("partOfSpeech", "term").trim()
                    .ifBlank { "term" }
                    .replaceFirstChar { it.uppercase() }
                val groupSynonyms = mutableListOf<String>()
                val meaningSynArr = meaningObj.optJSONArray("synonyms")
                if (meaningSynArr != null) {
                    for (s in 0 until meaningSynArr.length()) {
                        val syn = meaningSynArr.optString(s, "").trim()
                        if (syn.isNotBlank()) groupSynonyms += syn
                    }
                }
                val bucket = groupedMeanings.getOrPut(pos) { mutableListOf() }
                val defsArr = meaningObj.optJSONArray("definitions") ?: continue
                for (d in 0 until defsArr.length()) {
                    val defObj = defsArr.optJSONObject(d) ?: continue
                    val defText = defObj.optString("definition", "").trim()
                    if (defText.isBlank()) continue
                    val exampleText = defObj.optString("example", "").trim()
                    val syns = mutableListOf<String>()
                    val synArr = defObj.optJSONArray("synonyms")
                    if (synArr != null) {
                        for (s in 0 until synArr.length()) {
                            val syn = synArr.optString(s, "").trim()
                            if (syn.isNotBlank()) syns += syn
                        }
                    }
                    if (d == 0 && groupSynonyms.isNotEmpty()) {
                        syns += groupSynonyms
                    }
                    if (bucket.none { it.definition.equals(defText, ignoreCase = true) }) {
                        bucket += DictionaryDefinitionItem(
                            definition = defText,
                            example = exampleText,
                            synonyms = syns.distinct()
                        )
                    }
                }
            }
        }

        val groups = groupedMeanings.entries
            .filter { it.value.isNotEmpty() }
            .map { DictionaryMeaningGroup(partOfSpeech = it.key, definitions = it.value) }
        if (groups.isEmpty()) {
            throw IllegalStateException("No definitions returned for \"$fallbackWord\".")
        }
        return DictionaryEntryResult(
            word = resolvedWord,
            phonetic = resolvedPhonetic,
            meanings = groups,
            isFromCacheOrFallback = false
        )
    }

    private fun offlineFallback(word: String): DictionaryEntryResult? {
        val groups = builtInFallbackEntries[word.lowercase()] ?: return null
        return DictionaryEntryResult(
            word = word,
            phonetic = "",
            meanings = groups,
            isFromCacheOrFallback = true
        )
    }

    private val builtInFallbackEntries: Map<String, List<DictionaryMeaningGroup>> = mapOf(
        "acoustic" to listOf(
            DictionaryMeaningGroup(
                "Adjective",
                listOf(
                    DictionaryDefinitionItem("Relating to sound or the sense of hearing.", "The room has warm acoustic clarity."),
                    DictionaryDefinitionItem("Of a musical instrument without electrical amplification.", "She recorded an acoustic demo with one microphone.", listOf("unplugged"))
                )
            )
        ),
        "ballad" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A slow, expressive song or narrative poem told in short stanzas.", synonyms = listOf("song", "narrative")),
                    DictionaryDefinitionItem("A lyrical story set to a steady melodic progression.")
                )
            )
        ),
        "bridge" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A contrasting musical section that connects two parts of a song, often leading back into the chorus.", synonyms = listOf("transition", "middle eight")),
                    DictionaryDefinitionItem("A raised piece on a stringed instrument that supports the strings and transmits vibration.")
                )
            )
        ),
        "cadence" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A modulation or inflection of the voice.", "She spoke in a slow melodic cadence.", listOf("inflection", "lilt")),
                    DictionaryDefinitionItem("A rhythmic sequence or harmonic resolution of phrases in language or music.", synonyms = listOf("rhythm", "flow"))
                )
            )
        ),
        "chord" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("Three or more musical notes sounded simultaneously as a harmonic unit.", synonyms = listOf("harmony", "triad")),
                    DictionaryDefinitionItem("An emotional response or resonance evoked by words or music.")
                )
            )
        ),
        "chorus" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A part of a song that is repeated after each verse, typically delivering the central hook.", synonyms = listOf("refrain", "hook")),
                    DictionaryDefinitionItem("A large organized group of singers performing together.", synonyms = listOf("choir", "ensemble"))
                )
            ),
            DictionaryMeaningGroup(
                "Verb",
                listOf(DictionaryDefinitionItem("To utter or sing the same words or melody together."))
            )
        ),
        "crescendo" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A gradual increase in loudness or intensity in a passage of music.", synonyms = listOf("swell", "buildup")),
                    DictionaryDefinitionItem("The peak or climax of rising tension or emotion.")
                )
            )
        ),
        "echo" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A sound or series of sounds caused by the reflection of sound waves from a surface back to the listener.", synonyms = listOf("reverberation")),
                    DictionaryDefinitionItem("A close parallel or repetition of an idea, feeling, or style.")
                )
            ),
            DictionaryMeaningGroup(
                "Verb",
                listOf(DictionaryDefinitionItem("To resound with an echo or repeat a phrase or motif.", synonyms = listOf("resound", "repeat")))
            )
        ),
        "falsetto" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A vocal register above the normal modal singing range, producing a light, airy tone.")
                )
            )
        ),
        "groove" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("An inviting, propulsive rhythmic feel created by locked drums and bass.", synonyms = listOf("pocket", "pulse", "swing"))
                )
            )
        ),
        "harmony" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("The combination of simultaneously sounded musical notes to produce chords and pleasing accompaniment.", synonyms = listOf("consonance", "polyphony")),
                    DictionaryDefinitionItem("Agreement, balance, or accord between parts.")
                )
            )
        ),
        "hook" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A memorable melodic or lyrical phrase designed to catch a listener's attention.", synonyms = listOf("refrain", "motif", "earworm"))
                )
            )
        ),
        "lyric" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A line or set of words written to be sung in a song.", synonyms = listOf("verse", "words"))
                )
            ),
            DictionaryMeaningGroup(
                "Adjective",
                listOf(
                    DictionaryDefinitionItem("Expressing personal emotion in an imaginative and melodious way.", synonyms = listOf("poetic", "melodic"))
                )
            )
        ),
        "melody" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A sequence of single notes that is musically satisfying; the main tune of a piece.", synonyms = listOf("tune", "air", "strain")),
                    DictionaryDefinitionItem("The quality of being pleasant and tuneful in sound.")
                )
            )
        ),
        "neon" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("A chemical element that glows reddish-orange in illuminated signs."))
            ),
            DictionaryMeaningGroup(
                "Adjective",
                listOf(DictionaryDefinitionItem("Extremely bright, vivid, or fluorescent in color.", synonyms = listOf("fluorescent", "luminous")))
            )
        ),
        "octave" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("The interval between one musical pitch and another with double or half its frequency.")
                )
            )
        ),
        "refrain" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("A recurring line, phrase, or section repeated at intervals throughout a song or poem.", synonyms = listOf("chorus", "burden")))
            ),
            DictionaryMeaningGroup(
                "Verb",
                listOf(DictionaryDefinitionItem("To stop oneself from doing or saying something.", synonyms = listOf("abstain", "hold back")))
            )
        ),
        "reverb" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("An effect whereby a sound persists after the original signal stops, giving a sense of acoustic space.", synonyms = listOf("reverberation", "ambience")))
            )
        ),
        "rhythm" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("A strong, regular, repeated pattern of movement or sound.", synonyms = listOf("beat", "pulse", "meter")),
                    DictionaryDefinitionItem("The measured flow of words and phrases in verse or lyrics.", synonyms = listOf("cadence", "flow"))
                )
            )
        ),
        "silence" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("Complete absence of sound or spoken words.", synonyms = listOf("stillness", "quiet")))
            ),
            DictionaryMeaningGroup(
                "Verb",
                listOf(DictionaryDefinitionItem("To prohibit or prevent from speaking or making noise.", synonyms = listOf("mute", "hush")))
            )
        ),
        "stanza" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("A grouped set of lines within a poem or lyric, usually set off from other stanzas by a blank line.", synonyms = listOf("verse", "quatrain")))
            )
        ),
        "tempo" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("The speed at which a passage of music is or should be played, measured in beats per minute.", synonyms = listOf("pace", "bpm")),
                    DictionaryDefinitionItem("The rate or speed of motion or activity.", synonyms = listOf("speed", "rate"))
                )
            )
        ),
        "timbre" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("The distinctive tonal color or character of a voice or musical instrument apart from pitch and volume.", synonyms = listOf("tone color", "resonance")))
            )
        ),
        "verse" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(
                    DictionaryDefinitionItem("Writing arranged with a metrical rhythm, typically having a rhyme.", synonyms = listOf("poetry", "stanza")),
                    DictionaryDefinitionItem("A group of lines that forms a distinct narrative unit before a chorus or refrain.")
                )
            )
        ),
        "vibrato" to listOf(
            DictionaryMeaningGroup(
                "Noun",
                listOf(DictionaryDefinitionItem("A rapid, slight, controlled variation in pitch that adds warmth and expressiveness to a sung or played note."))
            )
        )
    )
}
