package com.example.data.model

import com.example.ui.components.OfflineRhymeFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricAnalyzerTest {

    @Test
    fun `rhymeOverrides and phonetic rules match true rhymes and reject false vowels`() {
        fun key(w: String) = LyricAnalyzer.computeRhymePhonetics(w)?.first

        // Long AY vs UH vs IH vs OW
        assertEquals(key("love"), key("above"))
        assertFalse(key("love") == key("move"))
        assertEquals(key("move"), key("prove"))

        assertEquals(key("blood"), key("flood"))
        assertFalse(key("blood") == key("good"))
        assertFalse(key("good") == key("mood"))
        assertEquals(key("good"), key("stood"))
        assertEquals(key("mood"), key("food"))

        assertEquals(key("head"), key("instead"))
        assertFalse(key("head") == key("need"))
        assertEquals(key("need"), key("bleed"))

        assertEquals(key("come"), key("drum"))
        assertEquals(key("sun"), key("done"))
        assertEquals(key("give"), key("forgive"))
        assertEquals(key("heart"), key("chart"))
        assertEquals(key("door"), key("explore"))
        assertEquals(key("share"), key("despair"))

        // Monosyllabic VCe rules (out-of-lexicon words)
        assertEquals(key("space"), key("race"))
        assertEquals(key("ice"), key("dice"))
        assertEquals(key("page"), key("stage"))

        // False multi-syllable vowel mismatches resolved
        assertFalse(key("shadow") == key("know"))
        assertFalse(key("memory") == key("free"))
        assertFalse(key("zero") == key("know"))
    }

    @Test
    fun `offline rhyme finder returns accurate perfect and slant matches`() {
        val loveRhymes = OfflineRhymeFinder.findRhymes("love")
        assertTrue(loveRhymes.perfect.containsAll(listOf("above", "dove", "glove", "shove")))
        assertFalse(loveRhymes.perfect.contains("move"))
        assertFalse(loveRhymes.slant.contains("move"))

        val bloodRhymes = OfflineRhymeFinder.findRhymes("blood")
        assertTrue(bloodRhymes.perfect.containsAll(listOf("flood", "mud")))
        assertFalse(bloodRhymes.perfect.contains("good"))
        assertFalse(bloodRhymes.perfect.contains("mood"))

        val shareRhymes = OfflineRhymeFinder.findRhymes("share")
        assertTrue(shareRhymes.perfect.containsAll(listOf("care", "despair", "there", "where", "fair")))
        assertFalse(shareRhymes.perfect.contains("hear"))

        val timeRhymes = OfflineRhymeFinder.findRhymes("time")
        assertTrue(timeRhymes.perfect.containsAll(listOf("rhyme", "climb")))
        assertTrue(timeRhymes.slant.containsAll(listOf("mine", "shine", "mind")))
        assertFalse(timeRhymes.slant.contains("night"))
    }

    @Test
    fun `scheme detector classifies AABB ABAB ABCB ABBA and rejects false cat-lamp slant`() {
        val ababLyrics = """
            [Verse]
            Walking down the street
            Underneath the light
            Moving to the beat
            Everything is bright
        """.trimIndent()
        val ababStats = LyricAnalyzer.analyze(ababLyrics, 0)
        assertEquals("ABAB", ababStats.overallSchemePattern)
        assertEquals("Alternate Rhyme", ababStats.overallSchemeLabel)

        val aabbLyrics = """
            Walking in the rain
            Trying to ease the pain
            Looking at the sky
            Never ask me why
        """.trimIndent()
        val aabbStats = LyricAnalyzer.analyze(aabbLyrics, 0)
        assertEquals("AABB", aabbStats.overallSchemePattern)
        assertEquals("Couplets", aabbStats.overallSchemeLabel)

        val abbaLyrics = """
            Lost out in the night
            Standing in the rain
            Trying to explain
            Everything alright
        """.trimIndent()
        val abbaStats = LyricAnalyzer.analyze(abbaLyrics, 0)
        assertEquals("ABBA", abbaStats.overallSchemePattern)
        assertEquals("Enclosed Rhyme", abbaStats.overallSchemeLabel)

        // Cat / lamp share AE only without compatible coda -> must NOT match as slant rhyme
        assertFalse(LyricAnalyzer.areSlantRhymes("cat", "lamp"))
        assertTrue(LyricAnalyzer.areSlantRhymes("time", "mind"))
        assertTrue(LyricAnalyzer.areSlantRhymes("star", "heart"))
    }

    @Test
    fun `fixed phonetic rules handle soft c g ough ow oo ear ere ore and ous accurately`() {
        fun key(w: String) = LyricAnalyzer.computeRhymePhonetics(w)?.first

        // Soft c/g after silent-e (never hard k/g)
        assertEquals(key("dance"), key("stance"))
        assertEquals(key("fence"), key("sense"))
        assertEquals(key("since"), key("prince"))
        assertEquals(key("hinge"), key("cringe"))
        assertEquals(key("plunge"), key("lunge"))
        assertFalse(key("stance") == key("black"))

        // -ough variants
        assertEquals(key("tough"), key("rough"))
        assertFalse(key("tough") == key("though"))
        assertFalse(key("tough") == key("through"))
        assertFalse(key("cough") == key("tough"))
        assertEquals(key("thought"), key("caught"))

        // -ow / -own / -oo / -ear / -ore / -ous
        assertEquals(key("cow"), key("now"))
        assertFalse(key("cow") == key("know"))
        assertEquals(key("thrown"), key("known"))
        assertFalse(key("thrown") == key("down"))
        assertEquals(key("childhood"), key("good"))
        assertFalse(key("childhood") == key("mood"))
        assertEquals(key("marine"), key("machine"))
        assertFalse(key("marine") == key("shine"))
        assertFalse(key("famous") == key("mouse"))
        assertFalse(key("forest") == key("more"))
        assertEquals(key("earth"), key("birth"))
        assertEquals(key("quite"), key("night"))
    }

    @Test
    fun `offline rhyme finder handles everyday words and rhymeService merges remote and lyric rhymes`() {
        val catRhymes = OfflineRhymeFinder.findRhymes("cat")
        assertTrue(catRhymes.perfect.containsAll(listOf("hat", "bat", "mat", "flat", "that")))
        assertFalse(catRhymes.perfect.contains("dog"))

        val moonRhymes = OfflineRhymeFinder.findRhymes("moon")
        assertTrue(moonRhymes.perfect.containsAll(listOf("soon", "noon", "spoon", "tune", "balloon")))

        val remote = com.example.data.dictionary.RhymeService.CachedRemoteResult(
            perfect = listOf(
                com.example.data.dictionary.ParsedRhymeZoneWord("twilight", 2, 1800, 14.2, "T W AY L AY T"),
                com.example.data.dictionary.ParsedRhymeZoneWord("satellite", 3, 1200, 9.5, "S AE T AH L AY T"),
                com.example.data.dictionary.ParsedRhymeZoneWord("kryptonite", 3, 900, 2.1, "K R IH P T AH N AY T")
            ),
            slant = listOf(
                com.example.data.dictionary.ParsedRhymeZoneWord("twilight", 2, 100, 14.2, ""),
                com.example.data.dictionary.ParsedRhymeZoneWord("line", 1, 700, 80.0, "L AY N")
            ),
            advanced = emptyList(),
            usedAdvancedSearch = false
        )

        val onlineMerged = com.example.data.dictionary.RhymeService.mergeResults(
            targetWord = "night",
            remote = remote,
            offlinePerfect = listOf("light", "bright"),
            offlineSlant = listOf("mind", "light"),
            songVocabSet = setOf("bright")
        )
        assertTrue(onlineMerged.isFromNetwork)
        assertTrue(onlineMerged.perfect.any { it.word == "twilight" && it.syllables == 2 })
        assertTrue(onlineMerged.perfect.any { it.word == "satellite" && it.syllables == 3 })
        assertTrue(onlineMerged.perfect.any { it.word == "bright" && it.isFromLyrics })
        // When RhymeZone returns results, unverified offline guesses not in lyrics/remote are omitted
        assertFalse(onlineMerged.perfect.any { it.word == "light" })
        assertFalse(onlineMerged.slant.any { it.word == "mind" })
        // Lyric word is prioritized first, then 1-syllable before 2-syllable, then 3-syllable
        assertEquals("bright", onlineMerged.perfect.first().word)
        // Words already in perfect must not appear in slant
        assertFalse(onlineMerged.slant.any { it.word == "twilight" })
        assertTrue(onlineMerged.slant.any { it.word == "line" })

        // Offline fallback still supplies local perfect and slant matches when RhymeZone is unreachable
        val offlineMerged = com.example.data.dictionary.RhymeService.mergeResults(
            targetWord = "night",
            remote = null,
            offlinePerfect = listOf("light", "bright"),
            offlineSlant = listOf("mind", "light"),
            songVocabSet = setOf("bright")
        )
        assertFalse(offlineMerged.isFromNetwork)
        assertTrue(offlineMerged.perfect.any { it.word == "light" })
        assertTrue(offlineMerged.perfect.any { it.word == "bright" && it.isFromLyrics })
        assertTrue(offlineMerged.slant.any { it.word == "mind" })
        assertFalse(offlineMerged.slant.any { it.word == "light" })
    }

    @Test
    fun `rhymeZone oracle drives scheme detection slant rhymes and internal rhymes`() {
        LyricAnalyzer.clearRhymeZoneOracleForTest()
        try {
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "colonel",
                perfectWords = listOf("kernel", "journal", "eternal"),
                slantWords = emptyList()
            )
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "journal",
                perfectWords = listOf("colonel", "kernel", "eternal"),
                slantWords = emptyList()
            )
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "orange",
                perfectWords = emptyList(),
                slantWords = listOf("storage", "porridge")
            )
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "storage",
                perfectWords = emptyList(),
                slantWords = listOf("orange")
            )
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "laughter",
                perfectWords = listOf("after", "rafter"),
                slantWords = emptyList()
            )
            LyricAnalyzer.recordRhymeZoneEntry(
                rawWord = "daughter",
                perfectWords = listOf("water", "slaughter"),
                slantWords = emptyList()
            )

            assertTrue(LyricAnalyzer.arePerfectRhymes("colonel", "journal"))
            assertTrue(LyricAnalyzer.areSlantRhymes("orange", "storage"))
            assertFalse(LyricAnalyzer.arePerfectRhymes("laughter", "daughter"))

            val lyrics = """
                [Verse]
                Saluting every colonel
                I peel the bitter orange
                Writing inside my journal
                Hidden inside the storage
                Reading a colonel journal entry tonight
            """.trimIndent()
            val stats = LyricAnalyzer.analyze(lyrics, 0)
            assertEquals("A~BA~BC", stats.overallSchemePattern)
            assertTrue(stats.rhymeGroups.any { it.letter == "~B" && it.isSlantGroup })
            assertTrue(stats.slantPairs.any {
                (it.wordA.equals("orange", true) && it.wordB.equals("storage", true)) ||
                    (it.wordA.equals("storage", true) && it.wordB.equals("orange", true))
            })
            assertTrue(stats.internalRhymes.any { hit ->
                hit.lineNumber == 6 &&
                    hit.words.any { it.equals("colonel", true) } &&
                    hit.words.any { it.equals("journal", true) }
            })

            // Verify Advanced Search merge path when exact & slant lists are empty
            val advRemote = com.example.data.dictionary.RhymeService.CachedRemoteResult(
                perfect = emptyList(),
                slant = emptyList(),
                advanced = listOf(
                    com.example.data.dictionary.ParsedRhymeZoneWord("fogged", 1, 45, 2.0, "F AA G D"),
                    com.example.data.dictionary.ParsedRhymeZoneWord("logged", 1, 30, 5.0, "L AA G D")
                ),
                usedAdvancedSearch = true
            )
            val advMerged = com.example.data.dictionary.RhymeService.mergeResults(
                targetWord = "overfogged",
                remote = advRemote,
                offlinePerfect = emptyList(),
                offlineSlant = emptyList(),
                songVocabSet = emptySet()
            )
            assertTrue(advMerged.usedAdvancedSearch)
            assertTrue(advMerged.perfect.isEmpty())
            assertTrue(advMerged.advanced.any { it.word == "fogged" })
        } finally {
            LyricAnalyzer.clearRhymeZoneOracleForTest()
        }
    }
}
