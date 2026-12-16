package com.example.data.model

val DefaultLyricSections = listOf(
    "Intro",
    "Outro",
    "Verse",
    "Pre-Chorus",
    "Chorus",
    "Post-Chorus",
    "Hook",
    "Refrain",
    "Bridge",
    "Pre-Bridge",
    "Drop",
    "Breakdown",
    "Interlude",
    "Instrumental",
    "[Instrument] Solo",
    "Solo",
    "Spoken Word",
    "Tag"
)

// Backwards-compatible alias
val LyricSections = DefaultLyricSections

data class LyricStructureBlock(
    val id: String,
    val label: String?, // null for unlabeled lines before the first [Section] header
    val body: String
)

data class OrderedSectionItem(
    val blockIndex: Int,
    val rawLabel: String?,
    val displayLabel: String,
    val body: String,
    val charOffset: Int,
    val lineIndex: Int
)

object LyricAnalyzer {
    private val whitespace = Regex("\\s+")
    private val nonWhitespace = Regex("\\S+")
    private val sectionHeader = Regex("^\\s*\\[(.+?)]\\s*$")
    private val edgePunct = Regex("^[^a-zA-Z0-9']+|[^a-zA-Z0-9']+$")
    private val nonAlpha = Regex("[^a-z]")

    private val vowelGroups = Regex("[aeiouy]{1,2}")
    private val trailingSilent = Regex("(?:[^laeiouy]es|ed|[^laeiouy]e)$")
    private val leadingY = Regex("^y")

    private val internalStopWords = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "do",
        "for", "from", "had", "has", "have", "he", "her", "hers", "him", "his",
        "i", "if", "in", "into", "is", "it", "its", "la", "me", "my",
        "na", "no", "not", "of", "oh", "on", "or", "our", "out", "she",
        "so", "that", "the", "their", "them", "then", "there", "these", "they", "this",
        "to", "uh", "up", "us", "was", "we", "were", "what", "when", "where",
        "who", "why", "will", "with", "would", "yeah", "you", "your"
    )

    private val syllableOverrides = mapOf(
        "i'm" to 1, "it's" to 1, "that's" to 1, "what's" to 1, "who's" to 1,
        "he's" to 1, "she's" to 1, "there's" to 1, "here's" to 1, "where's" to 1,
        "don't" to 1, "won't" to 1, "can't" to 1, "ain't" to 1, "let's" to 1,
        "you're" to 1, "we're" to 1, "they're" to 1, "i've" to 1, "you've" to 1,
        "we've" to 1, "they've" to 1, "i'll" to 1, "you'll" to 1, "we'll" to 1,
        "they'll" to 1, "i'd" to 1, "you'd" to 1, "we'd" to 1, "they'd" to 1,
        "didn't" to 2, "couldn't" to 2, "wouldn't" to 2, "shouldn't" to 2,
        "isn't" to 2, "wasn't" to 2, "weren't" to 1, "aren't" to 1,
        "haven't" to 2, "hasn't" to 2, "hadn't" to 2, "doesn't" to 2,
        "cause" to 1, "gonna" to 2, "wanna" to 2, "gotta" to 2, "kinda" to 2,
        "tryna" to 2, "outta" to 2, "finna" to 2,
        "fire" to 2, "desire" to 3, "wire" to 2, "admire" to 3, "entire" to 3,
        "inspire" to 3, "inspired" to 3, "tired" to 2, "wired" to 2, "choir" to 2,
        "hour" to 2, "hours" to 2, "power" to 2, "tower" to 2, "flower" to 2, "shower" to 2,
        "quiet" to 2, "riot" to 2, "neon" to 2, "poem" to 2, "poet" to 2,
        "real" to 1, "feel" to 1, "feels" to 1, "breathe" to 1, "achieve" to 2,
        "believe" to 2, "deceive" to 2, "receive" to 2, "relieve" to 2, "leave" to 1,
        "every" to 2, "different" to 2, "evening" to 2, "heaven" to 2,
        "seven" to 2, "eleven" to 3, "mirror" to 2, "rhythm" to 2,
        "studio" to 3, "radio" to 3, "stereo" to 3, "piano" to 3,
        "ocean" to 2, "motion" to 2, "emotion" to 3, "devotion" to 3,
        "beautiful" to 3, "forever" to 3, "together" to 3, "remember" to 3, "december" to 3,
        "forevermore" to 4, "everything" to 3, "anything" to 3, "everyone" to 3,
        "anyone" to 3, "someone" to 2, "nothing" to 2, "something" to 2,
        "absolute" to 3, "zero" to 2, "people" to 2, "little" to 2,
        "bottle" to 2, "bubble" to 2, "candle" to 2, "table" to 2,
        "smile" to 1, "while" to 1, "eyes" to 1, "skies" to 1, "goodbyes" to 2,
        "night" to 1, "light" to 1, "cold" to 1, "glass" to 1,
        "love" to 1, "above" to 2, "beloved" to 3, "through" to 1, "thought" to 1, "though" to 1,
        "crossed" to 1, "disappear" to 3, "atmosphere" to 3, "sincere" to 2,
        "horizon" to 3, "hesitate" to 3, "elevate" to 3, "resonate" to 3,
        "harmony" to 3, "melody" to 3, "memory" to 3, "gravity" to 3,
        "eternity" to 4, "symphony" to 3, "rhapsody" to 3, "clarity" to 3, "sanity" to 3,
        "electric" to 3, "magnetic" to 3, "kinetic" to 3, "static" to 2,
        "area" to 3, "orange" to 2, "diamond" to 2, "spirit" to 2, "minute" to 2
    )

    /**
     * Unified ARPAbet-style phonetic rhyme dictionary mapping normalized lowercase words
     * to Pair(perfectRhymeKey, stressedVowelKey).
     *
     * Stressed vowels: AA AE AH AO AW AY EH ER EY IH IY OW OY UH UW
     * Consonants (lowercase): p b t d k g ch j f v th dh s z sh zh h m n ng l r w y
     */
    private val rhymeOverrides: Map<String, Pair<String, String>> = mapOf(
        // --- AY / AYz / AYt / AYm / AYn / AYnd / AYl / AYER ---
        "eye" to ("AY" to "AY"), "i" to ("AY" to "AY"), "high" to ("AY" to "AY"), "sigh" to ("AY" to "AY"),
        "sky" to ("AY" to "AY"), "fly" to ("AY" to "AY"), "cry" to ("AY" to "AY"), "try" to ("AY" to "AY"),
        "by" to ("AY" to "AY"), "buy" to ("AY" to "AY"), "bye" to ("AY" to "AY"), "guy" to ("AY" to "AY"),
        "my" to ("AY" to "AY"), "why" to ("AY" to "AY"), "lie" to ("AY" to "AY"), "die" to ("AY" to "AY"),
        "tie" to ("AY" to "AY"), "deny" to ("AY" to "AY"), "reply" to ("AY" to "AY"),
        "goodbye" to ("AY" to "AY"), "lullaby" to ("AY" to "AY"), "alibi" to ("AY" to "AY"),
        "eyes" to ("AYz" to "AY"), "lies" to ("AYz" to "AY"), "skies" to ("AYz" to "AY"),
        "flies" to ("AYz" to "AY"), "cries" to ("AYz" to "AY"), "tries" to ("AYz" to "AY"),
        "sighs" to ("AYz" to "AY"), "goodbyes" to ("AYz" to "AY"), "wise" to ("AYz" to "AY"),
        "rise" to ("AYz" to "AY"), "disguise" to ("AYz" to "AY"), "surprise" to ("AYz" to "AY"),
        "night" to ("AYt" to "AY"), "light" to ("AYt" to "AY"), "bright" to ("AYt" to "AY"),
        "sight" to ("AYt" to "AY"), "flight" to ("AYt" to "AY"), "height" to ("AYt" to "AY"),
        "tight" to ("AYt" to "AY"), "might" to ("AYt" to "AY"), "right" to ("AYt" to "AY"),
        "white" to ("AYt" to "AY"), "midnight" to ("AYt" to "AY"), "starlight" to ("AYt" to "AY"),
        "moonlight" to ("AYt" to "AY"), "spotlight" to ("AYt" to "AY"), "tonight" to ("AYt" to "AY"),
        "ignite" to ("AYt" to "AY"), "alright" to ("AYt" to "AY"), "fight" to ("AYt" to "AY"),
        "bite" to ("AYt" to "AY"), "kite" to ("AYt" to "AY"), "write" to ("AYt" to "AY"),
        "time" to ("AYm" to "AY"), "rhyme" to ("AYm" to "AY"), "climb" to ("AYm" to "AY"),
        "crime" to ("AYm" to "AY"), "dime" to ("AYm" to "AY"), "sublime" to ("AYm" to "AY"),
        "i'm" to ("AYm" to "AY"), "im" to ("AYm" to "AY"),
        "shine" to ("AYn" to "AY"), "mine" to ("AYn" to "AY"), "fine" to ("AYn" to "AY"),
        "line" to ("AYn" to "AY"), "sign" to ("AYn" to "AY"), "wine" to ("AYn" to "AY"),
        "design" to ("AYn" to "AY"), "divine" to ("AYn" to "AY"), "spine" to ("AYn" to "AY"),
        "behind" to ("AYnd" to "AY"), "find" to ("AYnd" to "AY"), "mind" to ("AYnd" to "AY"),
        "kind" to ("AYnd" to "AY"), "blind" to ("AYnd" to "AY"), "wind" to ("IHnd" to "IH"),
        "grind" to ("AYnd" to "AY"), "unwind" to ("AYnd" to "AY"), "aligned" to ("AYnd" to "AY"),
        "smile" to ("AYl" to "AY"), "while" to ("AYl" to "AY"), "mile" to ("AYl" to "AY"),
        "style" to ("AYl" to "AY"), "life" to ("AYf" to "AY"), "knife" to ("AYf" to "AY"),
        "alive" to ("AYv" to "AY"), "drive" to ("AYv" to "AY"), "survive" to ("AYv" to "AY"),
        "five" to ("AYv" to "AY"), "ice" to ("AYs" to "AY"), "price" to ("AYs" to "AY"),
        "twice" to ("AYs" to "AY"), "paradise" to ("AYs" to "AY"), "sacrifice" to ("AYs" to "AY"),
        "fire" to ("AYERr" to "AY"), "desire" to ("AYERr" to "AY"), "wire" to ("AYERr" to "AY"),
        "higher" to ("AYERr" to "AY"), "choir" to ("AYERr" to "AY"), "admire" to ("AYERr" to "AY"),
        "entire" to ("AYERr" to "AY"), "inspire" to ("AYERr" to "AY"), "liar" to ("AYERr" to "AY"),
        "tired" to ("AYERrd" to "AY"), "inspired" to ("AYERrd" to "AY"), "wired" to ("AYERrd" to "AY"),
        "fired" to ("AYERrd" to "AY"), "horizon" to ("AYzAHn" to "AY"),
        "like" to ("AYk" to "AY"), "strike" to ("AYk" to "AY"), "mic" to ("AYk" to "AY"),
        "bike" to ("AYk" to "AY"), "type" to ("AYp" to "AY"), "hype" to ("AYp" to "AY"),
        "rewind" to ("AYnd" to "AY"), "kind" to ("AYnd" to "AY"),

        // --- UW / UWv / UWd / UWl ---
        "you" to ("UW" to "UW"), "through" to ("UW" to "UW"), "blue" to ("UW" to "UW"),
        "true" to ("UW" to "UW"), "new" to ("UW" to "UW"), "knew" to ("UW" to "UW"),
        "flew" to ("UW" to "UW"), "grew" to ("UW" to "UW"), "drew" to ("UW" to "UW"),
        "who" to ("UW" to "UW"), "do" to ("UW" to "UW"), "too" to ("UW" to "UW"),
        "two" to ("UW" to "UW"), "to" to ("UW" to "UW"), "view" to ("UW" to "UW"),
        "clue" to ("UW" to "UW"), "due" to ("UW" to "UW"), "glue" to ("UW" to "UW"),
        "breakthrough" to ("UW" to "UW"), "shoe" to ("UW" to "UW"), "crew" to ("UW" to "UW"),
        "move" to ("UWv" to "UW"), "prove" to ("UWv" to "UW"), "groove" to ("UWv" to "UW"),
        "mood" to ("UWd" to "UW"), "food" to ("UWd" to "UW"), "rude" to ("UWd" to "UW"),
        "attitude" to ("UWd" to "UW"), "solitude" to ("UWd" to "UW"),
        "moon" to ("UWn" to "UW"), "soon" to ("UWn" to "UW"), "tune" to ("UWn" to "UW"),
        "june" to ("UWn" to "UW"), "room" to ("UWm" to "UW"), "bloom" to ("UWm" to "UW"),
        "cool" to ("UWl" to "UW"), "fool" to ("UWl" to "UW"), "rule" to ("UWl" to "UW"),
        "truth" to ("UWth" to "UW"), "youth" to ("UWth" to "UW"),
        "lose" to ("UWz" to "UW"), "choose" to ("UWz" to "UW"), "blues" to ("UWz" to "UW"),
        "shoes" to ("UWz" to "UW"), "cruel" to ("UWl" to "UW"), "you're" to ("AOr" to "AO"),

        // --- UH (short /ʊ/: good, wood, stood, look, could) ---
        "good" to ("UHd" to "UH"), "wood" to ("UHd" to "UH"), "stood" to ("UHd" to "UH"),
        "hood" to ("UHd" to "UH"), "understood" to ("UHd" to "UH"),
        "could" to ("UHd" to "UH"), "would" to ("UHd" to "UH"), "should" to ("UHd" to "UH"),
        "book" to ("UHk" to "UH"), "look" to ("UHk" to "UH"), "took" to ("UHk" to "UH"),
        "hook" to ("UHk" to "UH"), "shook" to ("UHk" to "UH"),

        // --- AH (/ʌ/: love, come, sun, done, blood, mud, drum) ---
        "love" to ("AHv" to "AH"), "above" to ("AHv" to "AH"), "dove" to ("AHv" to "AH"),
        "glove" to ("AHv" to "AH"), "shove" to ("AHv" to "AH"),
        "beloved" to ("AHvIHd" to "AH"),
        "come" to ("AHm" to "AH"), "some" to ("AHm" to "AH"), "drum" to ("AHm" to "AH"),
        "hum" to ("AHm" to "AH"), "numb" to ("AHm" to "AH"), "become" to ("AHm" to "AH"),
        "overcome" to ("AHm" to "AH"), "crumb" to ("AHm" to "AH"),
        "done" to ("AHn" to "AH"), "one" to ("AHn" to "AH"), "none" to ("AHn" to "AH"),
        "won" to ("AHn" to "AH"), "sun" to ("AHn" to "AH"), "run" to ("AHn" to "AH"),
        "fun" to ("AHn" to "AH"), "gun" to ("AHn" to "AH"), "spun" to ("AHn" to "AH"),
        "begun" to ("AHn" to "AH"), "outdone" to ("AHn" to "AH"), "someone" to ("AHn" to "AH"),
        "anyone" to ("AHn" to "AH"), "everyone" to ("AHn" to "AH"),
        "blood" to ("AHd" to "AH"), "flood" to ("AHd" to "AH"), "mud" to ("AHd" to "AH"),
        "touch" to ("AHch" to "AH"), "much" to ("AHch" to "AH"), "such" to ("AHch" to "AH"),
        "enough" to ("AHf" to "AH"), "rough" to ("AHf" to "AH"), "tough" to ("AHf" to "AH"),
        "young" to ("AHng" to "AH"), "tongue" to ("AHng" to "AH"), "sung" to ("AHng" to "AH"),
        "hung" to ("AHng" to "AH"), "lungs" to ("AHngz" to "AH"),
        "nothing" to ("AHthIHng" to "AH"), "something" to ("AHmthIHng" to "AH"),
        "thunder" to ("AHndERr" to "AH"), "wonder" to ("AHndERr" to "AH"),
        "under" to ("AHndERr" to "AH"), "asunder" to ("AHndERr" to "AH"),
        "up" to ("AHp" to "AH"), "cup" to ("AHp" to "AH"), "us" to ("AHs" to "AH"),
        "trust" to ("AHst" to "AH"), "dust" to ("AHst" to "AH"), "must" to ("AHst" to "AH"),
        "rust" to ("AHst" to "AH"), "just" to ("AHst" to "AH"),
        "front" to ("AHnt" to "AH"), "blunt" to ("AHnt" to "AH"),
        "cut" to ("AHt" to "AH"), "shut" to ("AHt" to "AH"), "but" to ("AHt" to "AH"),

        // --- IH (/ɪ/: give, live, still, here, near, sing, wish) ---
        "give" to ("IHv" to "IH"), "live" to ("IHv" to "IH"), "forgive" to ("IHv" to "IH"),
        "still" to ("IHl" to "IH"), "will" to ("IHl" to "IH"), "chill" to ("IHl" to "IH"),
        "hill" to ("IHl" to "IH"), "fill" to ("IHl" to "IH"), "thrill" to ("IHl" to "IH"),
        "spill" to ("IHl" to "IH"), "standstill" to ("IHl" to "IH"), "kill" to ("IHl" to "IH"),
        "here" to ("IHr" to "IH"), "hear" to ("IHr" to "IH"), "near" to ("IHr" to "IH"),
        "clear" to ("IHr" to "IH"), "fear" to ("IHr" to "IH"), "year" to ("IHr" to "IH"),
        "dear" to ("IHr" to "IH"), "sincere" to ("IHr" to "IH"), "disappear" to ("IHr" to "IH"),
        "atmosphere" to ("IHr" to "IH"), "tear" to ("EHr" to "EH"),
        "hero" to ("IHrOW" to "IH"), "zero" to ("IHrOW" to "IH"),
        "mirror" to ("IHrERr" to "IH"), "spirit" to ("IHrIHt" to "IH"), "minute" to ("IHnIHt" to "IH"),
        "office" to ("AAfIHs" to "AA"), "notice" to ("OWtIHs" to "OW"),
        "justice" to ("AHstIHs" to "AH"), "service" to ("ERvIHs" to "ER"), "practice" to ("AEktIHs" to "AE"),
        "surface" to ("ERfIHs" to "ER"), "courage" to ("ERrIHj" to "ER"), "image" to ("IHmIHj" to "IH"),
        "message" to ("EHsIHj" to "EH"), "village" to ("IHlIHj" to "IH"),
        "active" to ("AEktIHv" to "AE"), "native" to ("EYtIHv" to "EY"), "massive" to ("AEsIHv" to "AE"),
        "creative" to ("EYtIHv" to "EY"),
        "kiss" to ("IHs" to "IH"), "miss" to ("IHs" to "IH"), "bliss" to ("IHs" to "IH"),
        "this" to ("IHs" to "IH"), "abyss" to ("IHs" to "IH"), "wish" to ("IHsh" to "IH"),
        "ring" to ("IHng" to "IH"), "sing" to ("IHng" to "IH"), "wing" to ("IHng" to "IH"),
        "bring" to ("IHng" to "IH"), "king" to ("IHng" to "IH"), "thing" to ("IHng" to "IH"),
        "spring" to ("IHng" to "IH"), "string" to ("IHng" to "IH"), "sting" to ("IHng" to "IH"),
        "everything" to ("IHng" to "IH"), "anything" to ("IHng" to "IH"),
        "build" to ("IHld" to "IH"), "guilt" to ("IHlt" to "IH"), "it's" to ("IHts" to "IH"),
        "hits" to ("IHts" to "IH"), "city" to ("IHtIY" to "IH"), "pity" to ("IHtIY" to "IH"),
        "pretty" to ("IHtIY" to "IH"), "rhythm" to ("IHdhAHm" to "IH"),
        "infinite" to ("IHnAHt" to "IH"), "limit" to ("IHmIHt" to "IH"),

        // --- AE (/æ/: have, hand, dance, flash, black) ---
        "have" to ("AEv" to "AE"),
        "hand" to ("AEnd" to "AE"), "stand" to ("AEnd" to "AE"), "land" to ("AEnd" to "AE"),
        "band" to ("AEnd" to "AE"), "sand" to ("AEnd" to "AE"), "understand" to ("AEnd" to "AE"),
        "command" to ("AEnd" to "AE"), "demand" to ("AEnd" to "AE"), "grand" to ("AEnd" to "AE"),
        "dance" to ("AEns" to "AE"), "chance" to ("AEns" to "AE"), "glance" to ("AEns" to "AE"),
        "trance" to ("AEns" to "AE"), "romance" to ("AEns" to "AE"), "advance" to ("AEns" to "AE"),
        "enhance" to ("AEns" to "AE"), "can't" to ("AEnt" to "AE"),
        "flash" to ("AEsh" to "AE"), "crash" to ("AEsh" to "AE"), "ash" to ("AEsh" to "AE"),
        "glass" to ("AEs" to "AE"), "pass" to ("AEs" to "AE"), "fast" to ("AEst" to "AE"),
        "last" to ("AEst" to "AE"), "past" to ("AEst" to "AE"), "outlast" to ("AEst" to "AE"),
        "contrast" to ("AEst" to "AE"), "cast" to ("AEst" to "AE"),
        "black" to ("AEk" to "AE"), "back" to ("AEk" to "AE"), "track" to ("AEk" to "AE"),
        "crack" to ("AEk" to "AE"), "lack" to ("AEk" to "AE"), "stack" to ("AEk" to "AE"),
        "attack" to ("AEk" to "AE"), "flashback" to ("AEk" to "AE"), "playback" to ("AEk" to "AE"),
        "shadow" to ("AEdOW" to "AE"), "meadow" to ("EHdOW" to "EH"),
        "gravity" to ("AEvAHtIY" to "AE"), "sanity" to ("AEnAHtIY" to "AE"),
        "vanity" to ("AEnAHtIY" to "AE"), "clarity" to ("EHrAHtIY" to "EH"),
        "static" to ("AEtIHk" to "AE"), "damage" to ("AEmIHj" to "AE"),
        "palace" to ("AElAHs" to "AE"), "magic" to ("AEjIHk" to "AE"),

        // --- EH (/ɛ/: head, dead, again, friend, air, share, forever) ---
        "there" to ("EHr" to "EH"), "where" to ("EHr" to "EH"), "wear" to ("EHr" to "EH"),
        "bear" to ("EHr" to "EH"), "swear" to ("EHr" to "EH"), "care" to ("EHr" to "EH"),
        "dare" to ("EHr" to "EH"), "share" to ("EHr" to "EH"), "stare" to ("EHr" to "EH"),
        "fair" to ("EHr" to "EH"), "hair" to ("EHr" to "EH"), "air" to ("EHr" to "EH"),
        "everywhere" to ("EHr" to "EH"), "nowhere" to ("EHr" to "EH"), "aware" to ("EHr" to "EH"),
        "compare" to ("EHr" to "EH"), "despair" to ("EHr" to "EH"), "repair" to ("EHr" to "EH"),
        "flare" to ("EHr" to "EH"), "glare" to ("EHr" to "EH"), "rare" to ("EHr" to "EH"),
        "prayer" to ("EHr" to "EH"), "spare" to ("EHr" to "EH"),
        "head" to ("EHd" to "EH"), "dead" to ("EHd" to "EH"), "bread" to ("EHd" to "EH"),
        "said" to ("EHd" to "EH"), "red" to ("EHd" to "EH"), "bed" to ("EHd" to "EH"),
        "ahead" to ("EHd" to "EH"), "instead" to ("EHd" to "EH"), "thread" to ("EHd" to "EH"),
        "spread" to ("EHd" to "EH"), "mislead" to ("IYd" to "IY"), "unsaid" to ("EHd" to "EH"),
        "read" to ("IYd" to "IY"), "led" to ("EHd" to "EH"), "bled" to ("EHd" to "EH"),
        "again" to ("EHn" to "EH"), "ten" to ("EHn" to "EH"), "then" to ("EHn" to "EH"),
        "when" to ("EHn" to "EH"), "men" to ("EHn" to "EH"),
        "end" to ("EHnd" to "EH"), "friend" to ("EHnd" to "EH"), "send" to ("EHnd" to "EH"),
        "bend" to ("EHnd" to "EH"), "spend" to ("EHnd" to "EH"), "pretend" to ("EHnd" to "EH"),
        "defend" to ("EHnd" to "EH"), "depend" to ("EHnd" to "EH"), "amend" to ("EHnd" to "EH"),
        "transcend" to ("EHnd" to "EH"), "blend" to ("EHnd" to "EH"),
        "breath" to ("EHth" to "EH"), "death" to ("EHth" to "EH"),
        "heaven" to ("EHvAHn" to "EH"), "seven" to ("EHvAHn" to "EH"), "eleven" to ("EHvAHn" to "EH"),
        "heavy" to ("EHvIY" to "EH"), "ready" to ("EHdIY" to "EH"), "steady" to ("EHdIY" to "EH"),
        "forever" to ("EHvERr" to "EH"), "never" to ("EHvERr" to "EH"), "ever" to ("EHvERr" to "EH"),
        "together" to ("EHdhERr" to "EH"), "weather" to ("EHdhERr" to "EH"), "feather" to ("EHdhERr" to "EH"),
        "remember" to ("EHmbERr" to "EH"), "december" to ("EHmbERr" to "EH"),
        "september" to ("EHmbERr" to "EH"), "november" to ("EHmbERr" to "EH"), "ember" to ("EHmbERr" to "EH"),
        "better" to ("EHtERr" to "EH"), "letter" to ("EHtERr" to "EH"),
        "electric" to ("EHktrIHk" to "EH"), "magnetic" to ("EHtIHk" to "EH"), "kinetic" to ("EHtIHk" to "EH"),
        "melody" to ("EHlAHdIY" to "EH"), "memory" to ("EHmERrIY" to "EH"),
        "chest" to ("EHst" to "EH"), "rest" to ("EHst" to "EH"), "best" to ("EHst" to "EH"),
        "test" to ("EHst" to "EH"), "west" to ("EHst" to "EH"), "left" to ("EHft" to "EH"),

        // --- EY (/eɪ/: day, rain, late, great, break, space) ---
        "day" to ("EY" to "EY"), "way" to ("EY" to "EY"), "stay" to ("EY" to "EY"),
        "say" to ("EY" to "EY"), "play" to ("EY" to "EY"), "away" to ("EY" to "EY"),
        "today" to ("EY" to "EY"), "grey" to ("EY" to "EY"), "gray" to ("EY" to "EY"),
        "they" to ("EY" to "EY"), "hey" to ("EY" to "EY"), "pray" to ("EY" to "EY"),
        "sway" to ("EY" to "EY"), "display" to ("EY" to "EY"), "delay" to ("EY" to "EY"),
        "replay" to ("EY" to "EY"), "pay" to ("EY" to "EY"), "may" to ("EY" to "EY"),
        "fade" to ("EYd" to "EY"), "shade" to ("EYd" to "EY"), "made" to ("EYd" to "EY"),
        "blade" to ("EYd" to "EY"), "afraid" to ("EYd" to "EY"), "parade" to ("EYd" to "EY"),
        "serenade" to ("EYd" to "EY"), "paid" to ("EYd" to "EY"), "laid" to ("EYd" to "EY"),
        "rain" to ("EYn" to "EY"), "pain" to ("EYn" to "EY"), "train" to ("EYn" to "EY"),
        "vein" to ("EYn" to "EY"), "lane" to ("EYn" to "EY"), "pane" to ("EYn" to "EY"),
        "chain" to ("EYn" to "EY"), "stain" to ("EYn" to "EY"), "remain" to ("EYn" to "EY"),
        "explain" to ("EYn" to "EY"), "insane" to ("EYn" to "EY"), "refrain" to ("EYn" to "EY"),
        "brain" to ("EYn" to "EY"), "drain" to ("EYn" to "EY"), "domain" to ("EYn" to "EY"),
        "terrain" to ("EYn" to "EY"), "vain" to ("EYn" to "EY"),
        "great" to ("EYt" to "EY"), "eight" to ("EYt" to "EY"), "weight" to ("EYt" to "EY"),
        "wait" to ("EYt" to "EY"), "late" to ("EYt" to "EY"), "fate" to ("EYt" to "EY"),
        "gate" to ("EYt" to "EY"), "create" to ("EYt" to "EY"), "hesitate" to ("EYt" to "EY"),
        "elevate" to ("EYt" to "EY"), "resonate" to ("EYt" to "EY"), "state" to ("EYt" to "EY"),
        "break" to ("EYk" to "EY"), "steak" to ("EYk" to "EY"), "wake" to ("EYk" to "EY"),
        "make" to ("EYk" to "EY"), "take" to ("EYk" to "EY"), "shake" to ("EYk" to "EY"),
        "mistake" to ("EYk" to "EY"), "ache" to ("EYk" to "EY"), "lake" to ("EYk" to "EY"),
        "awake" to ("EYk" to "EY"), "fake" to ("EYk" to "EY"), "sake" to ("EYk" to "EY"),
        "escape" to ("EYp" to "EY"), "shape" to ("EYp" to "EY"), "tape" to ("EYp" to "EY"),
        "wave" to ("EYv" to "EY"), "save" to ("EYv" to "EY"), "brave" to ("EYv" to "EY"),
        "gave" to ("EYv" to "EY"), "crave" to ("EYv" to "EY"), "grave" to ("EYv" to "EY"),
        "behave" to ("EYv" to "EY"), "engrave" to ("EYv" to "EY"),
        "space" to ("EYs" to "EY"), "place" to ("EYs" to "EY"), "face" to ("EYs" to "EY"),
        "trace" to ("EYs" to "EY"), "grace" to ("EYs" to "EY"), "chase" to ("EYs" to "EY"),
        "embrace" to ("EYs" to "EY"), "replace" to ("EYs" to "EY"), "erase" to ("EYs" to "EY"),
        "days" to ("EYz" to "EY"), "ways" to ("EYz" to "EY"), "haze" to ("EYz" to "EY"),
        "maze" to ("EYz" to "EY"), "blaze" to ("EYz" to "EY"), "praise" to ("EYz" to "EY"),
        "flame" to ("EYm" to "EY"), "name" to ("EYm" to "EY"), "same" to ("EYm" to "EY"),
        "blame" to ("EYm" to "EY"), "game" to ("EYm" to "EY"), "came" to ("EYm" to "EY"),
        "change" to ("EYnj" to "EY"), "strange" to ("EYnj" to "EY"), "range" to ("EYnj" to "EY"),
        "ain't" to ("EYnt" to "EY"), "paint" to ("EYnt" to "EY"), "faint" to ("EYnt" to "EY"), "saint" to ("EYnt" to "EY"),

        // --- IY (/iː/: free, dream, mean, feel, heat, sleep, breathe) ---
        "free" to ("IY" to "IY"), "me" to ("IY" to "IY"), "be" to ("IY" to "IY"),
        "see" to ("IY" to "IY"), "key" to ("IY" to "IY"), "sea" to ("IY" to "IY"),
        "tree" to ("IY" to "IY"), "three" to ("IY" to "IY"), "agree" to ("IY" to "IY"),
        "degree" to ("IY" to "IY"), "we" to ("IY" to "IY"), "he" to ("IY" to "IY"),
        "she" to ("IY" to "IY"), "knee" to ("IY" to "IY"),
        "dream" to ("IYm" to "IY"), "stream" to ("IYm" to "IY"), "team" to ("IYm" to "IY"),
        "seem" to ("IYm" to "IY"), "scream" to ("IYm" to "IY"), "gleam" to ("IYm" to "IY"),
        "theme" to ("IYm" to "IY"), "extreme" to ("IYm" to "IY"), "beam" to ("IYm" to "IY"),
        "scene" to ("IYn" to "IY"), "clean" to ("IYn" to "IY"), "mean" to ("IYn" to "IY"),
        "green" to ("IYn" to "IY"), "queen" to ("IYn" to "IY"), "seen" to ("IYn" to "IY"),
        "between" to ("IYn" to "IY"), "screen" to ("IYn" to "IY"), "serene" to ("IYn" to "IY"),
        "routine" to ("IYn" to "IY"), "lean" to ("IYn" to "IY"), "machine" to ("IYn" to "IY"),
        "feel" to ("IYl" to "IY"), "real" to ("IYl" to "IY"), "heal" to ("IYl" to "IY"),
        "steal" to ("IYl" to "IY"), "wheel" to ("IYl" to "IY"), "kneel" to ("IYl" to "IY"),
        "steel" to ("IYl" to "IY"), "reveal" to ("IYl" to "IY"), "appeal" to ("IYl" to "IY"),
        "heat" to ("IYt" to "IY"), "beat" to ("IYt" to "IY"), "street" to ("IYt" to "IY"),
        "sweet" to ("IYt" to "IY"), "meet" to ("IYt" to "IY"), "feet" to ("IYt" to "IY"),
        "seat" to ("IYt" to "IY"), "repeat" to ("IYt" to "IY"), "complete" to ("IYt" to "IY"),
        "retreat" to ("IYt" to "IY"), "defeat" to ("IYt" to "IY"), "heartbeat" to ("IYt" to "IY"),
        "sleep" to ("IYp" to "IY"), "deep" to ("IYp" to "IY"), "keep" to ("IYp" to "IY"),
        "weep" to ("IYp" to "IY"), "creep" to ("IYp" to "IY"), "steep" to ("IYp" to "IY"),
        "leap" to ("IYp" to "IY"), "sweep" to ("IYp" to "IY"),
        "need" to ("IYd" to "IY"), "seed" to ("IYd" to "IY"), "speed" to ("IYd" to "IY"),
        "bleed" to ("IYd" to "IY"), "lead" to ("IYd" to "IY"), "feed" to ("IYd" to "IY"),
        "breathe" to ("IYdh" to "IY"), "leave" to ("IYv" to "IY"), "believe" to ("IYv" to "IY"),
        "achieve" to ("IYv" to "IY"), "deceive" to ("IYv" to "IY"), "relieve" to ("IYv" to "IY"),
        "receive" to ("IYv" to "IY"), "sleeve" to ("IYv" to "IY"), "grieve" to ("IYv" to "IY"),
        "peace" to ("IYs" to "IY"), "piece" to ("IYs" to "IY"), "release" to ("IYs" to "IY"),
        "believes" to ("IYvz" to "IY"), "breeze" to ("IYz" to "IY"), "freeze" to ("IYz" to "IY"),
        "please" to ("IYz" to "IY"), "knees" to ("IYz" to "IY"), "seas" to ("IYz" to "IY"),
        "speak" to ("IYk" to "IY"), "weak" to ("IYk" to "IY"), "peak" to ("IYk" to "IY"),
        "unique" to ("IYk" to "IY"), "antique" to ("IYk" to "IY"),

        // --- AO (/ɔː/: door, floor, more, fall, call, song, lost, thought) ---
        "door" to ("AOr" to "AO"), "floor" to ("AOr" to "AO"), "more" to ("AOr" to "AO"),
        "four" to ("AOr" to "AO"), "for" to ("AOr" to "AO"), "pour" to ("AOr" to "AO"),
        "before" to ("AOr" to "AO"), "roar" to ("AOr" to "AO"), "shore" to ("AOr" to "AO"),
        "core" to ("AOr" to "AO"), "forevermore" to ("AOr" to "AO"), "explore" to ("AOr" to "AO"),
        "adore" to ("AOr" to "AO"), "ignore" to ("AOr" to "AO"), "restore" to ("AOr" to "AO"),
        "war" to ("AOr" to "AO"), "torn" to ("AOrn" to "AO"), "born" to ("AOrn" to "AO"),
        "worn" to ("AOrn" to "AO"), "sworn" to ("AOrn" to "AO"),
        "fall" to ("AOl" to "AO"), "call" to ("AOl" to "AO"), "wall" to ("AOl" to "AO"),
        "all" to ("AOl" to "AO"), "small" to ("AOl" to "AO"), "tall" to ("AOl" to "AO"),
        "hall" to ("AOl" to "AO"), "recall" to ("AOl" to "AO"), "nightfall" to ("AOl" to "AO"),
        "waterfall" to ("AOl" to "AO"), "ball" to ("AOl" to "AO"), "crawl" to ("AOl" to "AO"),
        "song" to ("AOng" to "AO"), "long" to ("AOng" to "AO"), "strong" to ("AOng" to "AO"),
        "wrong" to ("AOng" to "AO"), "belong" to ("AOng" to "AO"), "along" to ("AOng" to "AO"),
        "lost" to ("AOst" to "AO"), "cost" to ("AOst" to "AO"), "frost" to ("AOst" to "AO"),
        "crossed" to ("AOst" to "AO"), "tossed" to ("AOst" to "AO"), "exhaust" to ("AOst" to "AO"),
        "thought" to ("AOt" to "AO"), "bought" to ("AOt" to "AO"), "fought" to ("AOt" to "AO"),
        "brought" to ("AOt" to "AO"), "caught" to ("AOt" to "AO"), "taught" to ("AOt" to "AO"),
        "gone" to ("AOn" to "AO"), "dawn" to ("AOn" to "AO"), "drawn" to ("AOn" to "AO"),
        "on" to ("AOn" to "AO"), "off" to ("AOf" to "AO"), "soft" to ("AOft" to "AO"),
        "cause" to ("AOz" to "AO"), "pause" to ("AOz" to "AO"), "flaws" to ("AOz" to "AO"),

        // --- AA (/ɑː/: heart, star, dark, rock, neon, tomorrow, sorrow) ---
        "star" to ("AAr" to "AA"), "far" to ("AAr" to "AA"), "car" to ("AAr" to "AA"),
        "scar" to ("AAr" to "AA"), "guitar" to ("AAr" to "AA"), "afar" to ("AAr" to "AA"),
        "radar" to ("AAr" to "AA"), "bar" to ("AAr" to "AA"), "jar" to ("AAr" to "AA"),
        "heart" to ("AArt" to "AA"), "start" to ("AArt" to "AA"), "apart" to ("AArt" to "AA"),
        "part" to ("AArt" to "AA"), "art" to ("AArt" to "AA"), "chart" to ("AArt" to "AA"),
        "smart" to ("AArt" to "AA"), "depart" to ("AArt" to "AA"), "restart" to ("AArt" to "AA"),
        "dark" to ("AArk" to "AA"), "spark" to ("AArk" to "AA"), "mark" to ("AArk" to "AA"),
        "park" to ("AArk" to "AA"), "shark" to ("AArk" to "AA"), "bark" to ("AArk" to "AA"),
        "arm" to ("AArm" to "AA"), "harm" to ("AArm" to "AA"), "charm" to ("AArm" to "AA"),
        "hard" to ("AArd" to "AA"), "card" to ("AArd" to "AA"), "guard" to ("AArd" to "AA"),
        "scarred" to ("AArd" to "AA"), "god" to ("AAd" to "AA"), "nod" to ("AAd" to "AA"),
        "stop" to ("AAp" to "AA"), "drop" to ("AAp" to "AA"), "top" to ("AAp" to "AA"),
        "hot" to ("AAt" to "AA"), "not" to ("AAt" to "AA"), "shot" to ("AAt" to "AA"),
        "spot" to ("AAt" to "AA"), "forgot" to ("AAt" to "AA"), "lot" to ("AAt" to "AA"),
        "clock" to ("AAk" to "AA"), "rock" to ("AAk" to "AA"), "lock" to ("AAk" to "AA"),
        "shock" to ("AAk" to "AA"), "neon" to ("IYAAntemp".let { "AAn" } to "AA"),
        "tomorrow" to ("AArOW" to "AA"), "sorrow" to ("AArOW" to "AA"), "borrow" to ("AArOW" to "AA"),
        "follow" to ("AAlOW" to "AA"), "hollow" to ("AAlOW" to "AA"),
        "harmony" to ("AArmAHnIY" to "AA"), "want" to ("AAnt" to "AA"),

        // --- ER (/ɜːr/: burn, word, bird, blur, world) ---
        "burn" to ("ERn" to "ER"), "turn" to ("ERn" to "ER"), "learn" to ("ERn" to "ER"),
        "return" to ("ERn" to "ER"), "yearn" to ("ERn" to "ER"), "concern" to ("ERn" to "ER"),
        "word" to ("ERd" to "ER"), "heard" to ("ERd" to "ER"), "bird" to ("ERd" to "ER"),
        "third" to ("ERd" to "ER"), "blurred" to ("ERd" to "ER"), "world" to ("ERld" to "ER"),
        "blur" to ("ERr" to "ER"), "fur" to ("ERr" to "ER"), "her" to ("ERr" to "ER"),
        "hurt" to ("ERt" to "ER"), "dirt" to ("ERt" to "ER"), "shirt" to ("ERt" to "ER"),
        "earth" to ("ERth" to "ER"), "worth" to ("ERth" to "ER"), "birth" to ("ERth" to "ER"),
        "verse" to ("ERs" to "ER"), "curse" to ("ERs" to "ER"), "worse" to ("ERs" to "ER"),
        "nurse" to ("ERs" to "ER"), "first" to ("ERst" to "ER"), "thirst" to ("ERst" to "ER"),
        "burst" to ("ERst" to "ER"), "worst" to ("ERst" to "ER"),
        "eternity" to ("ERnAHtIY" to "ER"), "girl" to ("ERl" to "ER"), "pearl" to ("ERl" to "ER"),

        // --- OW (/oʊ/: know, cold, home, alone, ghost, echo, emotion, stereo) ---
        "know" to ("OW" to "OW"), "slow" to ("OW" to "OW"), "grow" to ("OW" to "OW"),
        "show" to ("OW" to "OW"), "glow" to ("OW" to "OW"), "flow" to ("OW" to "OW"),
        "snow" to ("OW" to "OW"), "below" to ("OW" to "OW"), "throw" to ("OW" to "OW"),
        "blow" to ("OW" to "OW"), "though" to ("OW" to "OW"), "go" to ("OW" to "OW"),
        "so" to ("OW" to "OW"), "no" to ("OW" to "OW"),
        "echo" to ("EHkOW" to "EH"), "window" to ("IHndOW" to "IH"),
        "stereo" to ("EHrIYOW" to "EH"), "radio" to ("EYdIYOW" to "EY"), "studio" to ("UWdIYOW" to "UW"),
        "own" to ("OWn" to "OW"), "known" to ("OWn" to "OW"), "shown" to ("OWn" to "OW"),
        "blown" to ("OWn" to "OW"), "alone" to ("OWn" to "OW"), "stone" to ("OWn" to "OW"),
        "bone" to ("OWn" to "OW"), "phone" to ("OWn" to "OW"), "tone" to ("OWn" to "OW"),
        "zone" to ("OWn" to "OW"), "unknown" to ("OWn" to "OW"), "throne" to ("OWn" to "OW"),
        "home" to ("OWm" to "OW"), "foam" to ("OWm" to "OW"), "roam" to ("OWm" to "OW"),
        "chrome" to ("OWm" to "OW"), "dome" to ("OWm" to "OW"), "poem" to ("OWAHm" to "OW"),
        "cold" to ("OWld" to "OW"), "gold" to ("OWld" to "OW"), "hold" to ("OWld" to "OW"),
        "bold" to ("OWld" to "OW"), "told" to ("OWld" to "OW"), "sold" to ("OWld" to "OW"),
        "fold" to ("OWld" to "OW"), "old" to ("OWld" to "OW"), "unfold" to ("OWld" to "OW"),
        "behold" to ("OWld" to "OW"),
        "soul" to ("OWl" to "OW"), "control" to ("OWl" to "OW"), "whole" to ("OWl" to "OW"),
        "roll" to ("OWl" to "OW"), "goal" to ("OWl" to "OW"),
        "ghost" to ("OWst" to "OW"), "most" to ("OWst" to "OW"), "coast" to ("OWst" to "OW"),
        "host" to ("OWst" to "OW"), "almost" to ("OWst" to "OW"), "post" to ("OWst" to "OW"),
        "won't" to ("OWnt" to "OW"), "don't" to ("OWnt" to "OW"), "close" to ("OWz" to "OW"),
        "rose" to ("OWz" to "OW"), "goes" to ("OWz" to "OW"), "knows" to ("OWz" to "OW"),
        "ocean" to ("OWshAHn" to "OW"), "motion" to ("OWshAHn" to "OW"),
        "emotion" to ("OWshAHn" to "OW"), "devotion" to ("OWshAHn" to "OW"),
        "broken" to ("OWkAHn" to "OW"), "spoken" to ("OWkAHn" to "OW"), "token" to ("OWkAHn" to "OW"),
        "open" to ("OWpAHn" to "OW"), "hope" to ("OWp" to "OW"), "rope" to ("OWp" to "OW"),
        "road" to ("OWd" to "OW"), "load" to ("OWd" to "OW"), "mode" to ("OWd" to "OW"), "code" to ("OWd" to "OW"),

        // --- AW (/aʊ/: down, now, sound, loud, hour) ---
        "down" to ("AWn" to "AW"), "town" to ("AWn" to "AW"), "crown" to ("AWn" to "AW"),
        "brown" to ("AWn" to "AW"), "drown" to ("AWn" to "AW"),
        "now" to ("AW" to "AW"), "how" to ("AW" to "AW"), "wow" to ("AW" to "AW"),
        "vow" to ("AW" to "AW"), "allow" to ("AW" to "AW"), "somehow" to ("AW" to "AW"),
        "around" to ("AWnd" to "AW"), "sound" to ("AWnd" to "AW"), "found" to ("AWnd" to "AW"),
        "ground" to ("AWnd" to "AW"), "bound" to ("AWnd" to "AW"), "wound" to ("AWnd" to "AW"),
        "loud" to ("AWd" to "AW"), "cloud" to ("AWd" to "AW"), "crowd" to ("AWd" to "AW"),
        "proud" to ("AWd" to "AW"), "out" to ("AWt" to "AW"), "shout" to ("AWt" to "AW"),
        "doubt" to ("AWt" to "AW"), "without" to ("AWt" to "AW"), "about" to ("AWt" to "AW"),
        "hour" to ("AWERr" to "AW"), "power" to ("AWERr" to "AW"), "tower" to ("AWERr" to "AW"),
        "flower" to ("AWERr" to "AW"), "shower" to ("AWERr" to "AW"), "ours" to ("AWERrz" to "AW"),

        // --- OY (/ɔɪ/: voice, noise, boy, joy) ---
        "voice" to ("OYs" to "OY"), "choice" to ("OYs" to "OY"), "rejoice" to ("OYs" to "OY"),
        "noise" to ("OYz" to "OY"), "boys" to ("OYz" to "OY"), "toys" to ("OYz" to "OY"),
        "boy" to ("OY" to "OY"), "joy" to ("OY" to "OY"), "toy" to ("OY" to "OY"),
        "destroy" to ("OY" to "OY"), "point" to ("OYnt" to "OY"), "joint" to ("OYnt" to "OY")
    )

    private val finalOverrides: Map<String, Pair<String, String>> by lazy {
        rhymeOverrides.toMutableMap().apply {
            // Disambiguate & refine multi-syllable & irregular words
            this["neon"] = ("IYAAn" to "IY")
            this["rhapsody"] = ("AEpsAHdIY" to "AE")
            this["symphony"] = ("IHmfAHnIY" to "IH")
            this["quiet"] = ("AYAHt" to "AY")
            this["riot"] = ("AYAHt" to "AY")
            this["giant"] = ("AYAHnt" to "AY")
            this["poem"] = ("OWAHm" to "OW")
            this["poet"] = ("OWAHt" to "OW")
            this["chaos"] = ("EYAAs" to "EY")
            this["real"] = ("IYl" to "IY")
            this["feel"] = ("IYl" to "IY")
            this["message"] = ("EHsIHj" to "EH")
            this["horror"] = ("AOrERr" to "AO")
            this["terror"] = ("EHrERr" to "EH")
            this["error"] = ("EHrERr" to "EH")
            this["standstill"] = ("IHl" to "IH")
            this["serenade"] = ("EYd" to "EY")
            this["playback"] = ("AEk" to "AE")
            this["flashback"] = ("AEk" to "AE")
            this["heartbeat"] = ("IYt" to "IY")

            // -at / -an / -ap / -ad / -ag / -am / -ab / -ack / -ank / -ang
            listOf("cat", "hat", "bat", "mat", "rat", "sat", "fat", "flat", "chat", "that", "pat", "vat", "brat", "splat", "combat", "acrobat")
                .forEach { this[it] = ("AEt" to "AE") }
            listOf("man", "can", "fan", "pan", "plan", "ran", "scan", "span", "tan", "van", "began")
                .forEach { this[it] = ("AEn" to "AE") }
            listOf("cap", "map", "lap", "nap", "rap", "tap", "trap", "snap", "clap", "wrap", "strap", "gap", "flap", "slap")
                .forEach { this[it] = ("AEp" to "AE") }
            listOf("bad", "dad", "glad", "had", "mad", "pad", "sad", "clad", "rad", "fad")
                .forEach { this[it] = ("AEd" to "AE") }
            listOf("bag", "drag", "flag", "lag", "nag", "rag", "sag", "tag", "wag", "brag", "snag", "stag")
                .forEach { this[it] = ("AEg" to "AE") }
            listOf("dam", "ham", "jam", "ram", "slam", "scam", "spam", "swam", "exam", "program", "diagram")
                .forEach { this[it] = ("AEm" to "AE") }
            listOf("bank", "blank", "drank", "frank", "prank", "rank", "sank", "shrank", "stank", "tank", "thank", "yank")
                .forEach { this[it] = ("AEngk" to "AE") }
            listOf("bang", "fang", "gang", "hang", "rang", "sang", "slang", "sprang", "tang")
                .forEach { this[it] = ("AEng" to "AE") }
            listOf("pack", "sack", "snack", "wreck".let { "rack" }, "quack", "smack", "knack", "jack", "hack", "clack", "slack")
                .forEach { this[it] = ("AEk" to "AE") }
            listOf("ash", "bash", "cash", "clash", "dash", "gnash", "hash", "lash", "mash", "rash", "slash", "smash", "splash", "trash")
                .forEach { this[it] = ("AEsh" to "AE") }
            listOf("stance", "prance", "lance", "france", "finance", "circumstance")
                .forEach { this[it] = ("AEns" to "AE") }
            listOf("ask", "mask", "task", "flask", "bask")
                .forEach { this[it] = ("AEsk" to "AE") }

            // -et / -en / -ed / -ell / -ess / -ep / -eck / -edge
            listOf("bet", "get", "jet", "let", "met", "net", "pet", "set", "wet", "yet", "debt", "fret", "sweat", "threat", "forget", "regret", "reset", "upset", "silhouette", "cigarette", "cassette")
                .forEach { this[it] = ("EHt" to "EH") }
            listOf("pen", "hen", "den", "yen", "zen", "glen", "amen", "oxygen", "citizen")
                .forEach { this[it] = ("EHn" to "EH") }
            listOf("bell", "cell", "dwell", "fell", "hell", "sell", "shell", "smell", "spell", "swell", "tell", "well", "yell", "farewell", "rebel", "hotel", "motel")
                .forEach { this[it] = ("EHl" to "EH") }
            listOf("bless", "chess", "confess", "dress", "express", "guess", "impress", "less", "mess", "obsess", "possess", "press", "stress", "success", "yes", "address")
                .forEach { this[it] = ("EHs" to "EH") }
            listOf("step", "prep", "rep", "pep", "dep", "concept")
                .forEach { this[it] = ("EHp" to "EH") }
            listOf("check", "deck", "neck", "peck", "spec", "tech", "wreck", "trek")
                .forEach { this[it] = ("EHk" to "EH") }
            listOf("edge", "hedge", "ledge", "pledge", "sledge", "wedge", "allege")
                .forEach { this[it] = ("EHj" to "EH") }
            listOf("sense", "tense", "dense", "fence", "hence", "whence", "defense", "expense", "intense", "suspense", "immense", "pretense")
                .forEach { this[it] = ("EHns" to "EH") }
            listOf("said", "dead", "dread", "head", "instead", "lead", "read", "shed", "sled", "spread", "thread", "tread", "wed", "fled", "fed", "sped")
                .forEach { if (it != "lead" && it != "read") this[it] = ("EHd" to "EH") }
            listOf("bear", "pear", "swear", "tear", "wear", "spare", "scare", "square", "bare", "fare", "mare", "affair", "chair", "pair", "stair")
                .forEach { this[it] = ("EHr" to "EH") }
            this["friend"] = ("EHnd" to "EH")
            this["cleanse"] = ("EHnz" to "EH")

            // -it / -in / -ip / -id / -ick / -ink / -idge / -ince / -inge
            listOf("bit", "fit", "hit", "kit", "knit", "lit", "pit", "quit", "sit", "slit", "split", "spit", "wit", "admit", "commit", "emit", "omit", "permit", "submit", "transmit")
                .forEach { this[it] = ("IHt" to "IH") }
            listOf("bin", "chin", "din", "fin", "grin", "in", "inn", "kin", "pin", "shin", "sin", "skin", "spin", "thin", "tin", "twin", "win", "begin", "within")
                .forEach { this[it] = ("IHn" to "IH") }
            listOf("chip", "clip", "dip", "drip", "flip", "grip", "hip", "lip", "nip", "rip", "ship", "sip", "skip", "slip", "snip", "strip", "tip", "trip", "whip", "zip", "equip")
                .forEach { this[it] = ("IHp" to "IH") }
            listOf("bid", "did", "grid", "hid", "kid", "lid", "mid", "rid", "skid", "slid", "squid", "amid", "forbid")
                .forEach { this[it] = ("IHd" to "IH") }
            listOf("brick", "chick", "click", "flick", "kick", "lick", "nick", "pick", "quick", "sick", "slick", "stick", "thick", "tick", "trick", "wick")
                .forEach { this[it] = ("IHk" to "IH") }
            listOf("blink", "brink", "chink", "clink", "drink", "ink", "link", "mink", "pink", "rink", "shrink", "sink", "stink", "think", "wink", "zinc")
                .forEach { this[it] = ("IHngk" to "IH") }
            listOf("bridge", "fridge", "ridge")
                .forEach { this[it] = ("IHj" to "IH") }
            listOf("since", "prince", "wince", "convince", "rinse")
                .forEach { this[it] = ("IHns" to "IH") }
            listOf("binge", "cringe", "fringe", "hinge", "singe", "tinge")
                .forEach { this[it] = ("IHnj" to "IH") }
            listOf("bill", "chill", "drill", "fill", "grill", "hill", "ill", "kill", "mill", "pill", "quill", "skill", "spill", "still", "thrill", "till", "will", "fulfill", "instill")
                .forEach { this[it] = ("IHl" to "IH") }
            listOf("fling", "cling", "sling", "swing", "sting", "string", "wring")
                .forEach { this[it] = ("IHng" to "IH") }
            listOf("gift", "lift", "drift", "shift", "swift", "sift", "thrift", "uplift")
                .forEach { this[it] = ("IHft" to "IH") }
            listOf("big", "dig", "fig", "gig", "jig", "pig", "rig", "twig", "wig")
                .forEach { this[it] = ("IHg" to "IH") }
            listOf("ear", "gear", "pear".let { "fear" }, "spear", "appear", "career", "cheer", "deer", "engineer", "peer", "pioneer", "queer", "sheer", "steer", "volunteer", "frontier", "cashier", "revere", "severe", "sphere", "interfere", "hemisphere")
                .forEach { this[it] = ("IHr" to "IH") }

            // -ot / -op / -og / -ob / -ock / -ox / -ong / -ost / -aw / -orn
            listOf("cot", "dot", "got", "jot", "knot", "plot", "pot", "rot", "slot", "trot", "forgot")
                .forEach { this[it] = ("AAt" to "AA") }
            listOf("chop", "cop", "crop", "flop", "hop", "mop", "pop", "prop", "shop", "slop", "stop", "swap", "top", "nonstop")
                .forEach { this[it] = ("AAp" to "AA") }
            listOf("odd", "pod", "rod", "sod", "trod", "squad", "broad".let { "nod" })
                .forEach { this[it] = ("AAd" to "AA") }
            listOf("block", "chalk".let { "clock" }, "cock", "dock", "flock", "frock", "knock", "lock", "mock", "rock", "shock", "sock", "stock", "unlock", "ticktock")
                .forEach { this[it] = ("AAk" to "AA") }
            listOf("box", "fox", "ox", "pox", "blocks", "clocks", "docks", "knocks", "locks", "rocks", "shocks", "socks", "stocks")
                .forEach { this[it] = ("AAks" to "AA") }
            listOf("bob", "cob", "gob", "job", "knob", "mob", "rob", "sob", "throb")
                .forEach { this[it] = ("AAb" to "AA") }
            listOf("calm", "palm", "psalm", "balm", "mom", "bomb", "prom", "from")
                .forEach { this[it] = ("AAm" to "AA") }
            listOf("dog", "fog", "frog", "hog", "jog", "log", "blog", "clog", "smog")
                .forEach { this[it] = ("AOg" to "AO") }
            listOf("gong", "prong", "tong", "throng")
                .forEach { this[it] = ("AOng" to "AO") }
            listOf("boss", "cross", "floss", "gloss", "loss", "moss", "toss", "across")
                .forEach { this[it] = ("AOs" to "AO") }
            listOf("cough", "scoff", "trough", "off", "loft", "soft")
                .forEach {
                    if (it == "loft" || it == "soft") this[it] = ("AOft" to "AO")
                    else this[it] = ("AOf" to "AO")
                }
            listOf("caught", "naught", "ought", "sought", "wrought")
                .forEach { this[it] = ("AOt" to "AO") }
            listOf("awe", "claw", "draw", "flaw", "gnaw", "jaw", "law", "paw", "raw", "saw", "straw", "thaw", "withdraw")
                .forEach { this[it] = ("AO" to "AO") }
            listOf("corn", "horn", "morn", "scorn", "shorn", "thorn", "warn")
                .forEach { this[it] = ("AOrn" to "AO") }
            listOf("core", "chore", "for", "four", "gore", "lore", "more", "oar", "poor", "pour", "roar", "score", "shore", "snore", "sore", "store", "swore", "tore", "wore", "adore", "before", "explore", "ignore", "restore", "therefore", "anymore", "drawer")
                .forEach { this[it] = ("AOr" to "AO") }
            listOf("chalk", "stalk", "talk", "walk", "sidewalk", "crosswalk")
                .forEach { this[it] = ("AOk" to "AO") }
            listOf("car", "bar", "far", "jar", "mar", "par", "scar", "spar", "star", "tar", "are", "bizarre", "cigar", "guitar", "radar", "afar")
                .forEach { this[it] = ("AAr" to "AA") }
            listOf("bard", "card", "guard", "hard", "lard", "shard", "yard", "discard", "regard", "backyard", "boulevard")
                .forEach { this[it] = ("AArd" to "AA") }
            listOf("bark", "clark", "dark", "hark", "lark", "mark", "park", "shark", "spark", "stark", "embark", "remark")
                .forEach { this[it] = ("AArk" to "AA") }
            listOf("arm", "alarm", "charm", "farm", "harm", "disarm")
                .forEach { this[it] = ("AArm" to "AA") }
            listOf("art", "cart", "chart", "dart", "heart", "mart", "part", "smart", "start", "tart", "apart", "depart", "restart")
                .forEach { this[it] = ("AArt" to "AA") }

            // -ut / -un / -up / -ug / -ub / -um / -uck / -ush / -ung / -unk / -udge / -unch / -unge
            listOf("but", "cut", "gut", "hut", "jut", "nut", "rut", "shut", "strut", "what")
                .forEach { this[it] = ("AHt" to "AH") }
            listOf("cup", "pup", "up", "sup", "backup", "closeup", "makeup", "pickup", "wakeup")
                .forEach { this[it] = ("AHp" to "AH") }
            listOf("bug", "dug", "drug", "hug", "jug", "lug", "mug", "plug", "pug", "rug", "shrug", "slug", "smug", "snug", "thug", "tug", "unplug")
                .forEach { this[it] = ("AHg" to "AH") }
            listOf("club", "cub", "dub", "hub", "pub", "rub", "scrub", "shrub", "snub", "stub", "sub", "tub")
                .forEach { this[it] = ("AHb" to "AH") }
            listOf("buck", "chuck", "cluck", "duck", "luck", "muck", "pluck", "puck", "shuck", "struck", "stuck", "suck", "truck", "tuck")
                .forEach { this[it] = ("AHk" to "AH") }
            listOf("blush", "brush", "crush", "flush", "gush", "hush", "lush", "mush", "plush", "rush", "slush", "thrush")
                .forEach { this[it] = ("AHsh" to "AH") }
            listOf("clung", "flung", "lung", "rung", "slang".let { "slung" }, "sprung", "strung", "stung", "swung", "wrung")
                .forEach { this[it] = ("AHng" to "AH") }
            listOf("bunk", "chunk", "clunk", "drunk", "dunk", "flunk", "funk", "junk", "punk", "shrunk", "skunk", "slunk", "spunk", "stunk", "sunk", "trunk")
                .forEach { this[it] = ("AHngk" to "AH") }
            listOf("budge", "fudge", "grudge", "judge", "nudge", "sludge", "smudge", "trudge")
                .forEach { this[it] = ("AHj" to "AH") }
            listOf("bunch", "crunch", "hunch", "lunch", "munch", "punch")
                .forEach { this[it] = ("AHnch" to "AH") }
            listOf("lunge", "plunge", "sponge")
                .forEach { this[it] = ("AHnj" to "AH") }
            listOf("bump", "chump", "clump", "dump", "grump", "hump", "jump", "lump", "plump", "pump", "rump", "slump", "stump", "thump", "trump")
                .forEach { this[it] = ("AHmp" to "AH") }
            listOf("bust", "crust", "dust", "gust", "just", "lust", "must", "rust", "thrust", "trust", "adjust", "disgust", "entrust")
                .forEach { this[it] = ("AHst" to "AH") }
            listOf("bus", "cuss", "fuss", "plus", "thus", "us", "discuss")
                .forEach { this[it] = ("AHs" to "AH") }
            listOf("cuff", "bluff", "fluff", "gruff", "huff", "puff", "scuff", "snuff", "stuff", "enough", "rough", "tough")
                .forEach { this[it] = ("AHf" to "AH") }
            listOf("crutch", "clutch", "dutch", "hutch", "much", "such", "touch")
                .forEach { this[it] = ("AHch" to "AH") }
            listOf("double", "bubble", "rubble", "stubble", "trouble")
                .forEach { this[it] = ("AHbAHl" to "AH") }
            this["couple"] = ("AHpAHl" to "AH")
            this["country"] = ("AHntrIY" to "AH")
            this["cousin"] = ("AHsAHn" to "AH")

            // Long AY (/aɪ/) expansions
            listOf("bite", "bright", "cite", "delight", "despite", "dynamite", "excite", "fight", "flight", "fright", "height", "ignite", "invite", "kite", "knight", "light", "midnight", "might", "moonlight", "night", "oversight", "plight", "polite", "quite", "recite", "right", "satellite", "sight", "site", "slight", "spotlight", "sprite", "starlight", "tight", "tonight", "unite", "white", "write", "alright", "appetite", "flashlight", "headlight")
                .forEach { this[it] = ("AYt" to "AY") }
            listOf("align", "alpine", "assign", "combine", "decline", "define", "design", "divine", "fine", "guideline", "headline", "incline", "line", "mine", "nine", "outline", "pine", "refine", "shine", "shrine", "sign", "spine", "sunshine", "timeline", "twine", "vine", "whine", "wine", "deadline", "skyline", "valentine")
                .forEach { this[it] = ("AYn" to "AY") }
            listOf("bind", "blind", "find", "grind", "kind", "mind", "remind", "rewind", "rind", "unwind", "behind", "mankind")
                .forEach { this[it] = ("AYnd" to "AY") }
            listOf("child", "mild", "wild")
                .forEach { this[it] = ("AYld" to "AY") }
            listOf("aisle", "file", "guile", "isle", "mile", "pile", "smile", "style", "tile", "trial", "while", "meanwhile", "profile", "exile", "versatile")
                .forEach { this[it] = ("AYl" to "AY") }
            listOf("chime", "climb", "crime", "dime", "grime", "lime", "mime", "prime", "rhyme", "slime", "sublime", "time", "lifetime", "anytime", "sometime", "nighttime")
                .forEach { this[it] = ("AYm" to "AY") }
            listOf("dice", "ice", "mice", "nice", "paradise", "price", "rice", "sacrifice", "slice", "spice", "twice", "advice", "device", "suffice")
                .forEach { this[it] = ("AYs" to "AY") }
            listOf("hike", "like", "mic", "pike", "spike", "strike", "alike", "dislike")
                .forEach { this[it] = ("AYk" to "AY") }
            listOf("bride", "chide", "glide", "guide", "hide", "inside", "outside", "pride", "provide", "ride", "side", "slide", "stride", "tide", "wide", "beside", "collide", "decide", "divide", "confide", "reside", "subside")
                .forEach { this[it] = ("AYd" to "AY") }
            listOf("alive", "arrive", "dive", "drive", "five", "hive", "jive", "revive", "strive", "survive", "thrive")
                .forEach { this[it] = ("AYv" to "AY") }
            listOf("buy", "by", "bye", "cry", "deny", "die", "dry", "eye", "fly", "fry", "guy", "high", "i", "lie", "lullaby", "my", "pie", "ply", "pry", "reply", "shy", "sigh", "sky", "sly", "spy", "supply", "tie", "try", "why", "apply", "comply", "defy", "rely", "butterfly", "goodbye", "alibi")
                .forEach { this[it] = ("AY" to "AY") }
            listOf("bribe", "describe", "prescribe", "subscribe", "tribe", "vibe")
                .forEach { this[it] = ("AYb" to "AY") }
            listOf("gripe", "pipe", "ripe", "snipe", "stripe", "swipe", "type", "wipe", "hype")
                .forEach { this[it] = ("AYp" to "AY") }

            // Long IY (/iː/) expansions (including -ine IYn words)
            listOf("between", "canteen", "clean", "cuisine", "fifteen", "fourteen", "gasoline", "green", "keen", "lean", "limousine", "machine", "magazine", "marine", "mean", "nineteen", "quarantine", "queen", "routine", "sardine", "scene", "screen", "seen", "serene", "seventeen", "sixteen", "teen", "trampoline", "unseen", "submarine", "tangerine", "caffeine", "protein")
                .forEach { this[it] = ("IYn" to "IY") }
            listOf("bee", "agree", "be", "decree", "degree", "fee", "flea", "flee", "free", "glee", "he", "key", "knee", "me", "pea", "plea", "sea", "see", "she", "ski", "spree", "tea", "three", "tree", "we", "debris", "guarantee", "carefree", "referee")
                .forEach { this[it] = ("IY" to "IY") }
            listOf("beach", "bleach", "breach", "each", "leach", "peach", "preach", "reach", "screech", "speech", "teach")
                .forEach { this[it] = ("IYch" to "IY") }
            listOf("beam", "cream", "dream", "extreme", "gleam", "scheme", "scream", "seam", "seem", "steam", "stream", "supreme", "team", "theme")
                .forEach { this[it] = ("IYm" to "IY") }
            listOf("beat", "cheat", "complete", "conceit", "concrete", "defeat", "delete", "discrete", "eat", "feat", "feet", "fleet", "greet", "heat", "heartbeat", "meat", "meet", "neat", "peat", "receipt", "repeat", "retreat", "seat", "sheet", "sleet", "street", "suite", "sweet", "treat", "wheat")
                .forEach { this[it] = ("IYt" to "IY") }
            listOf("beak", "bleak", "cheek", "creak", "creek", "freak", "geek", "leak", "meek", "peak", "peek", "seek", "sleek", "sneak", "speak", "squeak", "streak", "tweak", "weak", "week", "wreak", "unique", "antique", "technique", "boutique", "mystique")
                .forEach { this[it] = ("IYk" to "IY") }

            // Long EY (/eɪ/) expansions
            listOf("arrange", "change", "exchange", "grange", "range", "strange", "rearrange")
                .forEach { this[it] = ("EYnj" to "EY") }
            listOf("ache", "awake", "bake", "brake", "break", "cake", "earthquake", "fake", "flake", "forsake", "lake", "make", "mistake", "quake", "rake", "sake", "shake", "snake", "stake", "steak", "take", "wake", "heartbreak")
                .forEach { this[it] = ("EYk" to "EY") }
            listOf("ace", "base", "brace", "case", "chase", "disgrace", "embrace", "erase", "face", "grace", "lace", "pace", "place", "race", "replace", "space", "trace", "fireplace", "surface".let { "staircase" })
                .forEach { this[it] = ("EYs" to "EY") }
            listOf("age", "cage", "engage", "enrage", "gauge", "page", "rage", "sage", "stage", "wage", "outrage", "backstage", "onstage")
                .forEach { this[it] = ("EYj" to "EY") }
            listOf("aim", "blame", "came", "claim", "exclaim", "fame", "flame", "frame", "game", "lame", "name", "proclaim", "same", "shame", "tame")
                .forEach { this[it] = ("EYm" to "EY") }

            // Long OW (/oʊ/) vs AW (/aʊ/) disambiguation
            listOf("cow", "now", "how", "wow", "vow", "brow", "plow", "chow", "allow", "somehow", "anyhow")
                .forEach { this[it] = ("AW" to "AW") }
            listOf("blown", "crow".let { "flown" }, "grown", "known", "lone", "moan", "own", "prone", "shown", "thrown", "unknown", "alone", "atone", "bone", "clone", "cone", "drone", "groan", "homegrown", "ozone", "phone", "stone", "throne", "tone", "zone")
                .forEach { this[it] = ("OWn" to "OW") }
            listOf("down", "town", "crown", "brown", "drown", "clown", "gown", "frown", "downtown", "upside".let { "hometown" })
                .forEach { this[it] = ("AWn" to "AW") }
            listOf("blow", "crow", "doe", "dough", "flow", "foe", "glow", "go", "grow", "know", "low", "mow", "no", "pro", "row", "show", "slow", "snow", "so", "stow", "though", "throw", "toe", "tow", "woe", "ago", "although", "below", "glow".let { "overflow" }, "piano".let { "indigo" })
                .forEach { this[it] = ("OW" to "OW") }
            listOf("arrow", "borrow", "elbow", "fellow", "follow", "hollow", "mellow", "narrow", "pillow", "rainbow", "shadow", "shallow", "sorrow", "tomorrow", "window", "yellow")
                .forEach {
                    when (it) {
                        "shadow" -> this[it] = ("AEdOW" to "AE")
                        "window" -> this[it] = ("IHndOW" to "IH")
                        "tomorrow", "sorrow", "borrow" -> this[it] = ("AArOW" to "AA")
                        "follow", "hollow" -> this[it] = ("AAlOW" to "AA")
                        "shallow" -> this[it] = ("AElOW" to "AE")
                        "yellow", "fellow", "mellow" -> this[it] = ("EHlOW" to "EH")
                        "pillow" -> this[it] = ("IHlOW" to "IH")
                        "arrow", "narrow" -> this[it] = ("EHrOW" to "EH")
                        "elbow" -> this[it] = ("EHlbOW" to "EH")
                        "rainbow" -> this[it] = ("EYnbOW" to "EY")
                    }
                }
            listOf("roll", "stroll", "scroll", "toll", "poll", "knoll", "bowl", "coal", "dole", "goal", "hole", "mole", "pole", "role", "soul", "stole", "whole", "control", "patrol", "console")
                .forEach { this[it] = ("OWl" to "OW") }
            listOf("bolt", "colt", "jolt", "volt", "revolt")
                .forEach { this[it] = ("OWlt" to "OW") }
            listOf("boast", "coast", "ghost", "host", "most", "post", "roast", "toast", "almost", "utmost")
                .forEach { this[it] = ("OWst" to "OW") }
            listOf("boat", "coat", "float", "gloat", "goat", "moat", "note", "quote", "throat", "vote", "wrote", "devote", "promote", "remote", "afloat")
                .forEach { this[it] = ("OWt" to "OW") }
            listOf("bounce", "pounce", "ounce", "announce", "denounce", "pronounce", "renounce")
                .forEach { this[it] = ("AWns" to "AW") }
            listOf("house", "mouse", "louse", "blouse", "spouse", "grouse")
                .forEach { this[it] = ("AWs" to "AW") }
            listOf("couch", "crouch", "grouch", "ouch", "pouch", "slouch", "vouch")
                .forEach { this[it] = ("AWch" to "AW") }
            listOf("bough", "drought", "plough")
                .forEach { this[it] = if (it == "drought") ("AWt" to "AW") else ("AW" to "AW") }

            // UW (/uː/) & UH (/ʊ/) & YU (/juː/)
            listOf("moon", "soon", "noon", "spoon", "tune", "june", "dune", "prune", "croon", "swoon", "balloon", "cartoon", "cocoon", "lagoon", "monsoon", "raccoon", "saloon", "tycoon", "afternoon", "immune")
                .forEach { this[it] = ("UWn" to "UW") }
            listOf("boom", "bloom", "broom", "doom", "fume", "gloom", "groom", "loom", "plume", "room", "tomb", "womb", "zoom", "assume", "consume", "costume", "perfume", "resume")
                .forEach { this[it] = ("UWm" to "UW") }
            listOf("cool", "drool", "fool", "ghoul", "jewel", "mule", "pool", "rule", "school", "spool", "stool", "tool", "fuel", "cruel")
                .forEach { this[it] = ("UWl" to "UW") }
            listOf("boot", "chute", "cute", "flute", "fruit", "hoot", "loot", "mute", "root", "scoot", "shoot", "suit", "toot", "salute", "compute", "dispute", "repute", "absolute", "minute".let { "route" }, "pursuit", "recruit")
                .forEach { this[it] = ("UWt" to "UW") }
            listOf("bruise", "choose", "clues", "cruise", "fuse", "lose", "muse", "news", "ooze", "shoes", "snooze", "use", "views", "accuse", "amuse", "confuse", "excuse", "refuse", "blues")
                .forEach { this[it] = ("UWz" to "UW") }
            listOf("juice", "loose", "moose", "noose", "goose", "truce", "spruce", "deuce", "produce", "reduce", "seduce", "introduce")
                .forEach { this[it] = ("UWs" to "UW") }
            listOf("soup", "group", "loop", "hoop", "coop", "scoop", "stoop", "swoop", "troop", "droop")
                .forEach { this[it] = ("UWp" to "UW") }
            listOf("cook", "brook", "crook", "forsook", "mistook", "overlook", "rook")
                .forEach { this[it] = ("UHk" to "UH") }
            listOf("childhood", "neighborhood", "brotherhood", "sisterhood", "manhood", "womanhood", "livelihood")
                .forEach { this[it] = ("UHd" to "UH") }
            listOf("foot", "put", "soot")
                .forEach { this[it] = ("UHt" to "UH") }
            this["wolf"] = ("UHlf" to "UH")
            this["wool"] = ("UHl" to "UH")
            this["pull"] = ("UHl" to "UH")
            this["full"] = ("UHl" to "UH")
            this["bull"] = ("UHl" to "UH")

            // ER (/ɜːr/) expansions (avoiding ear/ere/earl bugs)
            listOf("earth", "birth", "dearth", "girth", "mirth", "worth", "rebirth")
                .forEach { this[it] = ("ERth" to "ER") }
            listOf("earn", "burn", "churn", "fern", "learn", "stern", "turn", "urn", "yearn", "concern", "discern", "return")
                .forEach { this[it] = ("ERn" to "ER") }
            listOf("curve", "nerve", "serve", "swerve", "verve", "conserve", "deserve", "observe", "preserve", "reserve")
                .forEach { this[it] = ("ERv" to "ER") }
            listOf("curl", "earl", "furl", "girl", "hurl", "pearl", "swirl", "twirl", "whirl")
                .forEach { this[it] = ("ERl" to "ER") }
            listOf("birch", "church", "lurch", "perch", "search", "research")
                .forEach { this[it] = ("ERch" to "ER") }
            listOf("herd", "word", "heard", "bird", "third", "blurred", "absurd", "occurred", "preferred", "referred")
                .forEach { this[it] = ("ERd" to "ER") }
            listOf("fur", "blur", "her", "sir", "spur", "stir", "were", "confer", "defer", "infer", "occur", "prefer", "refer", "transfer")
                .forEach { this[it] = ("ERr" to "ER") }
            listOf("curse", "hearse", "nurse", "purse", "verse", "worse", "coerce", "disperse", "diverse", "immerse", "rehearse", "reverse", "universe")
                .forEach { this[it] = ("ERs" to "ER") }

            // -ure words
            listOf("pure", "cure", "lure", "sure", "endure", "impure", "insecure", "mature", "obscure", "procure", "secure")
                .forEach { this[it] = ("UHr" to "UH") } // matches your/tour/pure/cure group cleanly
            listOf("future", "nature", "picture", "capture", "culture", "creature", "feature", "torture", "fracture", "adventure", "departure", "lecture", "texture", "structure")
                .forEach {
                    when (it) {
                        "future" -> this[it] = ("UWchERr" to "UW")
                        "nature" -> this[it] = ("EYchERr" to "EY")
                        "picture" -> this[it] = ("IHkchERr" to "IH")
                        "capture" -> this[it] = ("AEpchERr" to "AE")
                        "culture", "structure" -> this[it] = ("AHlchERr" to "AH")
                        "creature", "feature" -> this[it] = ("IYchERr" to "IY")
                        "torture" -> this[it] = ("AOrchERr" to "AO")
                        "fracture" -> this[it] = ("AEkchERr" to "AE")
                        "adventure" -> this[it] = ("EHnchERr" to "EH")
                        "departure" -> this[it] = ("AArchERr" to "AA")
                        "lecture", "texture" -> this[it] = ("EHkchERr" to "EH")
                    }
                }

            // Everyday 2+ syllable words
            listOf("happy", "snappy", "crappy", "sappy", "slappy", "chappy")
                .forEach { this[it] = ("AEpIY" to "AE") }
            listOf("water", "daughter", "slaughter")
                .forEach { this[it] = ("AOtERr" to "AO") }
            listOf("bottle", "throttle")
                .forEach { this[it] = ("AAtAHl" to "AA") }
            listOf("table", "cable", "fable", "label", "stable", "unable", "enable", "capable")
                .forEach { this[it] = ("EYbAHl" to "EY") }
            listOf("paper", "vapor", "caper", "taper", "scraper", "skyscraper")
                .forEach { this[it] = ("EYpERr" to "EY") }
            listOf("apple", "chapel", "grapple")
                .forEach { this[it] = ("AEpAHl" to "AE") }
            listOf("money", "honey", "funny", "sunny", "bunny", "running".let { "runny" })
                .forEach { this[it] = ("AHnIY" to "AH") }
            listOf("music")
                .forEach { this[it] = ("UWzIHk" to "UW") }
            listOf("orange")
                .forEach { this[it] = ("AOrIHnj" to "AO") }
            listOf("purple")
                .forEach { this[it] = ("ERpAHl" to "ER") }
            listOf("silver")
                .forEach { this[it] = ("IHlvERr" to "IH") }
            listOf("diamond")
                .forEach { this[it] = ("AYmAHnd" to "AY") }
            listOf("rocket", "pocket", "socket", "locket")
                .forEach { this[it] = ("AAkIHt" to "AA") }
            listOf("planet", "granite")
                .forEach { this[it] = ("AEnIHt" to "AE") }
            listOf("magic", "tragic", "static", "attic", "dramatic", "automatic", "erratic")
                .forEach { this[it] = ("AEtIHk" to "AE") }
            this["magic"] = ("AEjIHk" to "AE")
            this["tragic"] = ("AEjIHk" to "AE")
            listOf("party", "hardy", "tardy")
                .forEach { this[it] = ("AArtIY" to "AA") }
            listOf("body", "nobody", "somebody", "everybody", "anybody")
                .forEach { this[it] = ("AAdIY" to "AA") }
            listOf("mother", "brother", "other", "another", "smother")
                .forEach { this[it] = ("AHdhERr" to "AH") }
            listOf("father", "bother", "author")
                .forEach {
                    when (it) {
                        "father", "bother" -> this[it] = ("AAdhERr" to "AA")
                        "author" -> this[it] = ("AOthERr" to "AO")
                    }
                }
            listOf("sister", "mister", "blister", "twister")
                .forEach { this[it] = ("IHstERr" to "IH") }
            listOf("winter", "splinter", "printer")
                .forEach { this[it] = ("IHntERr" to "IH") }
            listOf("summer", "drummer", "bummer")
                .forEach { this[it] = ("AHmERr" to "AH") }
            listOf("river", "shiver", "deliver", "forever".let { "sliver" }, "quiver")
                .forEach { this[it] = ("IHvERr" to "IH") }
            listOf("mountain", "fountain")
                .forEach { this[it] = ("AWntAHn" to "AW") }
            listOf("angel", "stranger", "danger", "ranger")
                .forEach {
                    when (it) {
                        "angel" -> this[it] = ("EYnjAHl" to "EY")
                        else -> this[it] = ("EYnjERr" to "EY")
                    }
                }
            listOf("forest")
                .forEach { this[it] = ("AOrAHst" to "AO") }
            listOf("coffee", "toffee")
                .forEach { this[it] = ("AOfIY" to "AO") }
            listOf("famous", "nervous", "jealous", "serious", "curious", "glorious", "dangerous", "previous", "obvious", "precious", "furious", "mysterious")
                .forEach {
                    when (it) {
                        "famous" -> this[it] = ("EYmAHs" to "EY")
                        "nervous" -> this[it] = ("ERvAHs" to "ER")
                        "jealous" -> this[it] = ("EHlAHs" to "EH")
                        "serious", "mysterious" -> this[it] = ("IHrIYAHs" to "IH")
                        "curious", "furious" -> this[it] = ("UHrIYAHs" to "UH")
                        "glorious" -> this[it] = ("AOrIYAHs" to "AO")
                        "dangerous" -> this[it] = ("EYnjERrAHs" to "EY")
                        "previous" -> this[it] = ("IYvIYAHs" to "IY")
                        "obvious" -> this[it] = ("AAbvIYAHs" to "AA")
                        "precious" -> this[it] = ("EHshAHs" to "EH")
                    }
                }
            listOf("vision", "decision", "collision", "division", "illusion", "confusion", "precision", "television")
                .forEach { this[it] = ("IHzhAHn" to "IH") }
            this["illusion"] = ("UWzhAHn" to "UW")
            this["confusion"] = ("UWzhAHn" to "UW")
            listOf("passion", "fashion", "mission", "session", "expression", "confession", "obsession", "impression", "depression", "compassion")
                .forEach {
                    when (it) {
                        "passion", "fashion", "compassion" -> this[it] = ("AEshAHn" to "AE")
                        "mission" -> this[it] = ("IHshAHn" to "IH")
                        else -> this[it] = ("EHshAHn" to "EH")
                    }
                }
        }
    }

    private val learnedSingleVowelArpabet = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    fun learnSingleVowelArpabet(rawWord: String, arpabetTokens: String) {
        learnPrimaryStressedArpabet(rawWord, arpabetTokens)
    }

    /**
     * Records a full ARPAbet pronunciation from RhymeZone (picking the last primary-stressed
     * vowel nucleus to the end of the word) so both single- and multi-syllable words rhyme
     * accurately offline and online.
     */
    fun learnPrimaryStressedArpabet(rawWord: String, arpabetTokens: String) {
        val word = normalizeApostropheWord(rawWord)
        if (word.isEmpty() || word in finalOverrides) return
        val parts = arpabetTokens.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        val knownVowels = setOf(
            "AA", "AE", "AH", "AO", "AW", "AY",
            "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW"
        )
        val normalized = parts.map { it.replace(Regex("[0-9]"), "").uppercase() }
        val vowelPositions = normalized.indices.filter { normalized[it] in knownVowels }
        if (vowelPositions.isEmpty()) return

        val primaryIdx = vowelPositions.lastOrNull { parts[it].endsWith("1") }
        val secondaryIdx = vowelPositions.lastOrNull { parts[it].endsWith("2") }
        val vIdx = when {
            primaryIdx != null -> primaryIdx
            vowelPositions.size == 1 -> vowelPositions.first()
            secondaryIdx != null -> secondaryIdx
            else -> vowelPositions.last()
        }
        val vowel = normalized[vIdx]
        val tail = normalized.subList(vIdx, normalized.size).joinToString("") { token ->
            when {
                token in knownVowels -> token
                token == "JH" -> "j"
                token == "HH" -> "h"
                else -> token.lowercase()
            }
        }
        if (learnedSingleVowelArpabet.size < 6000 || learnedSingleVowelArpabet.containsKey(word)) {
            learnedSingleVowelArpabet[word] = tail to vowel
        }
    }

    data class RhymeZoneOracleEntry(
        val perfectRhymes: Set<String>,
        val slantRhymes: Set<String>
    )

    private val rhymeZoneOracle = java.util.concurrent.ConcurrentHashMap<String, RhymeZoneOracleEntry>()
    private val _rhymeZoneVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val rhymeZoneVersion: kotlinx.coroutines.flow.StateFlow<Int> = _rhymeZoneVersion

    internal fun normalizeForRhymeLookup(rawWord: String): String {
        return normalizeApostropheWord(rawWord)
    }

    fun hasRhymeZoneEntry(rawWord: String): Boolean {
        val key = normalizeApostropheWord(rawWord)
        return key.isNotEmpty() && rhymeZoneOracle.containsKey(key)
    }

    fun recordRhymeZoneEntry(
        rawWord: String,
        perfectWords: Iterable<String>,
        slantWords: Iterable<String>
    ) {
        val key = normalizeApostropheWord(rawWord)
        if (key.isEmpty()) return
        val perfectSet = perfectWords.mapNotNull { w ->
            normalizeApostropheWord(w).takeIf { it.isNotEmpty() && it != key }
        }.toSet()
        val slantSet = slantWords.mapNotNull { w ->
            normalizeApostropheWord(w).takeIf { it.isNotEmpty() && it != key && it !in perfectSet }
        }.toSet()
        rhymeZoneOracle[key] = RhymeZoneOracleEntry(perfectRhymes = perfectSet, slantRhymes = slantSet)
        _rhymeZoneVersion.value = _rhymeZoneVersion.value + 1
    }

    internal fun clearRhymeZoneOracleForTest() {
        rhymeZoneOracle.clear()
        learnedSingleVowelArpabet.clear()
    }

    internal fun arePerfectRhymes(
        rawWordA: String,
        rawWordB: String,
        keyA: String? = null,
        keyB: String? = null
    ): Boolean {
        val a = normalizeApostropheWord(rawWordA)
        val b = normalizeApostropheWord(rawWordB)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true

        val oracleA = rhymeZoneOracle[a]
        val oracleB = rhymeZoneOracle[b]
        if (oracleA != null || oracleB != null) {
            if ((oracleA != null && b in oracleA.perfectRhymes) ||
                (oracleB != null && a in oracleB.perfectRhymes)
            ) {
                return true
            }
            // Both words resolved authoritatively against RhymeZone and neither lists the other
            if (oracleA != null && oracleB != null && (oracleA.perfectRhymes.isNotEmpty() || oracleB.perfectRhymes.isNotEmpty())) {
                return false
            }
        }

        val resolvedKeyA = keyA ?: computeRhymePhonetics(rawWordA)?.first ?: return false
        val resolvedKeyB = keyB ?: computeRhymePhonetics(rawWordB)?.first ?: return false
        return resolvedKeyA == resolvedKeyB
    }

    data class SectionMarker(
        val label: String,
        val charOffset: Int,
        val lineIndex: Int
    )

    data class LineAnalysis(
        val lineIndex: Int,
        val charStartOffset: Int,
        val text: String,
        val isHeader: Boolean,
        val headerLabel: String?,
        val syllables: Int,
        val endWord: String,
        val rhymeLetter: String?,
        val rhymeGroupIndex: Int,
        val isSlantRhyme: Boolean = false
    )

    data class RhymeGroup(
        val letter: String,
        val groupIndex: Int,
        val rhymeKey: String,
        val words: List<String>,
        val lineNumbers: List<Int>,
        val isSlantGroup: Boolean = false
    )

    data class SlantRhymePair(
        val wordA: String,
        val lineA: Int,
        val wordB: String,
        val lineB: Int
    )

    data class InternalRhymeHit(
        val lineNumber: Int,
        val words: List<String>
    )

    data class SectionRhymeScheme(
        val sectionLabel: String,
        val pattern: String,
        val classification: String,
        val lineCount: Int,
        val totalSyllables: Int
    )

    data class Stats(
        val currentLineNumber: Int,
        val currentLineSyllables: Int,
        val wordCount: Int,
        val lyricLineCount: Int,
        val totalSyllables: Int,
        val sections: List<SectionMarker>,
        val lines: List<LineAnalysis>,
        val rhymeGroups: List<RhymeGroup>,
        val slantPairs: List<SlantRhymePair>,
        val internalRhymes: List<InternalRhymeHit>,
        val overallSchemePattern: String,
        val overallSchemeLabel: String,
        val sectionSchemes: List<SectionRhymeScheme>
    )

    fun countWordSyllables(word: String): Int {
        val strippedEdges = edgePunct.replace(word.trim(), "").lowercase()
        if (strippedEdges.isEmpty()) return 0

        if (strippedEdges.contains("-")) {
            return strippedEdges.split("-").sumOf { countWordSyllables(it) }
        }

        syllableOverrides[strippedEdges]?.let { return it }

        val withoutTrailingPossessive = when {
            strippedEdges.endsWith("'s") -> strippedEdges.dropLast(2)
            strippedEdges.endsWith("in'") -> strippedEdges.dropLast(1)
            else -> strippedEdges.replace("'", "")
        }
        syllableOverrides[withoutTrailingPossessive]?.let { return it }

        val cleaned = nonAlpha.replace(withoutTrailingPossessive, "")
        if (cleaned.isEmpty()) return 0

        val hasConsonantLe = cleaned.length > 2 &&
            cleaned.endsWith("le") &&
            cleaned[cleaned.length - 3] !in "aeiouy"

        if (cleaned.length <= 3 && !hasConsonantLe) {
            return if (cleaned.contains("io") || cleaned.contains("ia") || cleaned.contains("eo")) 2 else 1
        }

        val stripped = if (hasConsonantLe) {
            leadingY.replace(cleaned, "")
        } else {
            leadingY.replace(trailingSilent.replace(cleaned, ""), "")
        }
        var count = vowelGroups.findAll(stripped).count()

        if (!cleaned.endsWith("tion") && !cleaned.endsWith("sion") &&
            !cleaned.endsWith("cial") && !cleaned.endsWith("tial")
        ) {
            if (cleaned.contains("ia") || cleaned.contains("io") || cleaned.contains("eo")) {
                count += 1
            }
        }
        return if (count > 0) count else 1
    }

    fun countLineSyllables(line: String): Int {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || sectionHeader.matches(trimmed)) return 0
        return trimmed.split(whitespace).sumOf { countWordSyllables(it) }
    }

    fun extractEndWord(line: String): String {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || sectionHeader.matches(trimmed)) return ""
        val tokens = trimmed.split(whitespace)
        for (i in tokens.indices.reversed()) {
            val candidate = tokens[i].trim().replace(edgePunct, "")
            val cleaned = nonAlpha.replace(candidate.lowercase(), "")
            if (cleaned.isNotEmpty()) return candidate
        }
        return ""
    }

    private fun normalizeApostropheWord(rawWord: String): String {
        val trimmed = edgePunct.replace(rawWord.trim(), "").lowercase()
        if (trimmed.isEmpty()) return ""
        // Handle informal -in' ("dreamin'" -> "dreaming")
        if (trimmed.endsWith("in'") && trimmed.length >= 5) {
            return nonAlpha.replace(trimmed.dropLast(1) + "g", "")
        }
        if (trimmed in finalOverrides) return trimmed
        // Strip possessive 's ONLY when checking stem? No, keep plural s for "eyes"/"skies"/"night's" ("night's" -> "nights")
        return nonAlpha.replace(trimmed, "")
    }

    /**
     * Returns (perfectRhymeKey, stressedVowelKey) for an English word.
     * Perfect rhymes share the exact same stressed vowel nucleus and trailing phonemes.
     */
    fun computeRhymePhonetics(rawWord: String): Pair<String, String>? {
        val rawLower = edgePunct.replace(rawWord.trim(), "").lowercase()
        if (rawLower.isEmpty()) return null

        // Handle hyphenated end words by rhyming on the final component ("heart-break" -> "break")
        if (rawLower.contains("-")) {
            val lastPart = rawLower.split("-").lastOrNull { nonAlpha.replace(it, "").isNotEmpty() }
            if (lastPart != null) return computeRhymePhonetics(lastPart)
        }

        finalOverrides[rawLower]?.let { return it }
        learnedSingleVowelArpabet[rawLower]?.let { return it }

        // Support informal -in' ("flyin'" -> "flying")
        if (rawLower.endsWith("in'") && rawLower.length >= 5) {
            val ingForm = nonAlpha.replace(rawLower.dropLast(1) + "g", "")
            if (ingForm.isNotEmpty()) return computeRhymePhonetics(ingForm)
        }

        val word = normalizeApostropheWord(rawLower)
        if (word.isEmpty()) return null

        finalOverrides[word]?.let { return it }
        learnedSingleVowelArpabet[word]?.let { return it }

        // Check regular plural/3sg -s / -es on known stems (e.g., "dreams" -> "dream" + "z")
        if (word.length >= 4 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") && !word.endsWith("is")) {
            val stemNoS = word.dropLast(1)
            finalOverrides[stemNoS]?.let { (pk, vk) ->
                val lastChar = pk.lastOrNull()
                val suffix = when {
                    lastChar in listOf('p', 't', 'k', 'f') || pk.endsWith("th") -> "s"
                    lastChar in listOf('s', 'z', 'j') || pk.endsWith("sh") || pk.endsWith("ch") -> "IHz"
                    else -> "z"
                }
                return (pk + suffix) to vk
            }
            if (word.endsWith("es") && word.length >= 5) {
                val stemNoEs = word.dropLast(2)
                finalOverrides[stemNoEs]?.let { (pk, vk) ->
                    return (pk + "IHz") to vk
                }
            }
        }

        // Check regular past -ed / -d on known stems
        if (word.length >= 5 && word.endsWith("ed")) {
            val baseStem = when {
                word.dropLast(2) in finalOverrides -> word.dropLast(2)
                word.dropLast(1) in finalOverrides -> word.dropLast(1)
                else -> null
            }
            if (baseStem != null) {
                finalOverrides[baseStem]?.let { (pk, vk) ->
                    val last = pk.lastOrNull()
                    val edSuffix = when {
                        last == 't' || last == 'd' -> "IHd"
                        last in listOf('p', 'k', 'f', 's') || pk.endsWith("sh") || pk.endsWith("ch") -> "t"
                        else -> "d"
                    }
                    return (pk + edSuffix) to vk
                }
            }
        }

        val tokens = tokenizePhonetic(word)
        if (tokens.isEmpty()) return null

        val vowelIndices = tokens.indices.filter { tokens[it].isVowel }
        if (vowelIndices.isEmpty()) return null

        val lastVIdx = vowelIndices.last()
        val anchorIdx = when {
            vowelIndices.size >= 2 && isPenultimateStressWord(word, tokens) -> vowelIndices[vowelIndices.size - 2]
            else -> lastVIdx
        }

        val perfectKey = tokens.subList(anchorIdx, tokens.size).joinToString("") { it.code }
        val vowelKey = tokens[anchorIdx].code
        return perfectKey to vowelKey
    }

    /**
     * Checks whether two distinct non-perfect-rhyming words are genuine near / slant rhymes
     * (matching stressed vowel plus compatible coda consonant family or coda extension).
     */
    fun areSlantRhymes(rawWordA: String, rawWordB: String): Boolean {
        val cleanA = normalizeApostropheWord(rawWordA)
        val cleanB = normalizeApostropheWord(rawWordB)
        if (cleanA.isEmpty() || cleanB.isEmpty() || cleanA == cleanB) return false
        if (arePerfectRhymes(rawWordA, rawWordB)) return false

        val oracleA = rhymeZoneOracle[cleanA]
        val oracleB = rhymeZoneOracle[cleanB]
        if (oracleA != null || oracleB != null) {
            if ((oracleA != null && cleanB in oracleA.slantRhymes) ||
                (oracleB != null && cleanA in oracleB.slantRhymes)
            ) {
                return true
            }
            if (oracleA != null && oracleB != null && (oracleA.slantRhymes.isNotEmpty() || oracleB.slantRhymes.isNotEmpty())) {
                return false
            }
        }

        val phA = computeRhymePhonetics(rawWordA)
        val phB = computeRhymePhonetics(rawWordB)
        if (phA != null && phB != null && arePhoneticsSlantCompatible(phA, phB)) {
            return true
        }
        return areConsonantFramePararhymes(cleanA, cleanB)
    }

    private fun areConsonantFramePararhymes(a: String, b: String): Boolean {
        if (a.length < 3 || b.length < 3) return false
        val vowels = setOf('a', 'e', 'i', 'o', 'u', 'y')
        val frameA = a.filter { it !in vowels }
        val frameB = b.filter { it !in vowels }
        return frameA.length in 2..4 && frameA == frameB && a.first() == b.first() && a.last() == b.last()
    }

    internal fun arePhoneticsSlantCompatible(
        phA: Pair<String, String>,
        phB: Pair<String, String>
    ): Boolean {
        val (keyA, vowelA) = phA
        val (keyB, vowelB) = phB
        if (keyA == keyB) return false
        if (vowelA != vowelB) return false

        val codaA = keyA.removePrefix(vowelA)
        val codaB = keyB.removePrefix(vowelB)

        // Open vowel paired with a single soft voiced/sonorant coda consonant (e.g. "sky"/"eyes", "day"/"rain", "know"/"home")
        if (codaA.isEmpty() || codaB.isEmpty()) {
            val otherCoda = if (codaA.isEmpty()) codaB else codaA
            return otherCoda in listOf("m", "n", "l", "r", "v", "z", "d", "j")
        }

        // Multi-syllable tails require identical unstressed trailing syllables + compatible stressed coda onset
        if (codaA.any { it.isUpperCase() } || codaB.any { it.isUpperCase() }) {
            val headA = codaA.takeWhile { it.isLowerCase() }
            val tailA = codaA.dropWhile { it.isLowerCase() }
            val headB = codaB.takeWhile { it.isLowerCase() }
            val tailB = codaB.dropWhile { it.isLowerCase() }
            if (tailA.isEmpty() || tailA != tailB) return false
            if (headA.isEmpty() || headB.isEmpty()) return true
            val fA = codaFamily(headA)
            val fB = codaFamily(headB)
            return (fA != CodaFamily.OTHER && fA == fB) || headA.last() == headB.last()
        }

        // Single-syllable coda checks:
        // 1. One coda extends or trims the other (e.g. "mine"/"mind": n vs nd; "soul"/"cold": l vs ld; "star"/"heart": r vs rt)
        if (codaA.startsWith(codaB) || codaB.startsWith(codaA)) {
            if (kotlin.math.abs(codaA.length - codaB.length) <= 2) return true
        }
        // 2. Same articulatory coda family (nasals m/n/ng, voiceless stops p/t/k/ch, voiced stops b/d/g/j, fricatives s/z/v/f/th/dh, liquids l/r)
        val famA = codaFamily(codaA)
        val famB = codaFamily(codaB)
        if (famA != CodaFamily.OTHER && famA == famB) return true

        // 3. Final consonant phone match (or voiced/voiceless cognate pair like t/d in "tonight"/"mind")
        val tailPhoneA = trailingConsonantPhone(codaA)
        val tailPhoneB = trailingConsonantPhone(codaB)
        if (tailPhoneA == tailPhoneB || areVoicingCognates(tailPhoneA, tailPhoneB)) return true

        return false
    }

    private fun trailingConsonantPhone(coda: String): String {
        val digraphs = listOf("ch", "sh", "zh", "th", "dh", "ng")
        return digraphs.firstOrNull { coda.endsWith(it) } ?: coda.last().toString()
    }

    private fun areVoicingCognates(a: String, b: String): Boolean {
        val pairs = listOf(
            "t" to "d",
            "p" to "b",
            "k" to "g",
            "s" to "z",
            "f" to "v",
            "ch" to "j",
            "sh" to "zh",
            "th" to "dh"
        )
        return pairs.any { (x, y) -> (a == x && b == y) || (a == y && b == x) }
    }

    private enum class CodaFamily {
        NASAL,       // m, n, ng
        VOICELESS_STOP, // p, t, k, ch
        VOICED_STOP,    // b, d, g, j
        FRICATIVE,      // f, v, s, z, sh, th, dh
        LIQUID,         // l, r
        OPEN,
        OTHER
    }

    private fun codaFamily(coda: String): CodaFamily {
        if (coda.isEmpty()) return CodaFamily.OPEN
        return when {
            coda in listOf("m", "n", "ng") -> CodaFamily.NASAL
            coda in listOf("p", "t", "k", "ch") -> CodaFamily.VOICELESS_STOP
            coda in listOf("b", "d", "g", "j") -> CodaFamily.VOICED_STOP
            coda in listOf("f", "v", "s", "z", "sh", "zh", "th", "dh") -> CodaFamily.FRICATIVE
            coda in listOf("l", "r") -> CodaFamily.LIQUID
            // Handle trailing plural s/z ("times" vs "lines") by checking core consonant
            coda.length >= 2 && (coda.endsWith("z") || coda.endsWith("s")) ->
                codaFamily(coda.dropLast(1))
            coda.startsWith("n") || coda.startsWith("m") -> CodaFamily.NASAL
            coda.startsWith("r") || coda.startsWith("l") -> CodaFamily.LIQUID
            else -> CodaFamily.OTHER
        }
    }

    private data class PhoneticToken(val code: String, val isVowel: Boolean)

    private fun isPenultimateStressWord(word: String, tokens: List<PhoneticToken>): Boolean {
        val lastCode = tokens.lastOrNull()?.code
        val secondLastCode = if (tokens.size >= 2) tokens[tokens.size - 2].code else ""
        // -tion / -sion endings always stress the syllable BEFORE -shAHn
        if (word.endsWith("tion") || word.endsWith("sion") ||
            word.endsWith("tions") || word.endsWith("sions")
        ) return true
        // Multi-syllable -ow ("shadow", "window", "sorrow", "tomorrow")
        if (word.endsWith("ow") || word.endsWith("ows")) return true
        // Weak endings: -y, -ly, -ing, -er, -ers, -le, -les, -en, -ic, -ics, -ous, -et, -it
        if (word.endsWith("ing") ||
            word.endsWith("er") ||
            word.endsWith("ers") ||
            word.endsWith("ly") ||
            word.endsWith("y") ||
            word.endsWith("le") ||
            word.endsWith("les") ||
            word.endsWith("en") ||
            word.endsWith("ic") ||
            word.endsWith("ics") ||
            word.endsWith("ous") ||
            (word.endsWith("ed") && secondLastCode == "IH" && lastCode == "d")
        ) {
            return true
        }
        return false
    }

    private val awMonosyllableOwWords = setOf(
        "now", "how", "cow", "wow", "vow", "brow", "plow", "chow", "allow", "somehow", "anyhow"
    )

    private val owOwnWords = setOf(
        "own", "known", "shown", "grown", "blown", "thrown", "flown", "unknown", "homegrown"
    )

    private fun tokenizePhonetic(word: String): List<PhoneticToken> {
        var w = word
        val isAwOwWord = w in awMonosyllableOwWords ||
            (w.endsWith("own") && w !in owOwnWords)

        // 0. Normalize trailing -que -> k, -dge -> j, gu + e/i -> g, and qu -> kw BEFORE silent-e
        // so words like "quite", "square", "quake", "bridge", "unique", "guide" parse cleanly.
        w = w.replace(Regex("que$"), "k")
            .replace("dge", "j")
            .replace("dg", "j")
            .replace("qu", "kw")
            .replace(Regex("^gu([ei])"), "g$1")

        // 1. Positional multi-letter r-colored, gh, and suffix clusters BEFORE silent-e
        // Only treat ear/ere/are/ore/ire as rhyme endings at word-end (or +s/+d) so
        // internal sequences like "forest", "forever", "stereo", "area", "direction" aren't corrupted.
        w = w.replace("eigh", "~EY~")
            .replace("igh", "~AY~")
            .replace(Regex("(th|alth)ough$"), "$1~OW~")
            .replace(Regex("^dough$"), "d~OW~")
            .replace(Regex("through$"), "thr~UW~")
            .replace(Regex("(?:th|b|f|br|s|wr)ought$")) { m ->
                m.value.removeSuffix("ought") + "~AO~t"
            }
            .replace(Regex("caught$"), "k~AO~t")
            .replace(Regex("(?:t|r|en)ough$")) { m ->
                m.value.removeSuffix("ough") + "~AH~f"
            }
            .replace(Regex("cough$"), "k~AO~f")
            .replace(Regex("(?:b|pl)ough$")) { m ->
                m.value.removeSuffix("ough") + "~AW~"
            }
            .replace(Regex("drought$"), "dr~AW~t")
            .replace(Regex("tion$"), "~SHAHN~")
            .replace(Regex("sion$"), "~SHAHN~")
            .replace(Regex("ous$"), "~AHS~")
            .replace(Regex("air(?=$|s$|ed$)"), "~EHR~")
            .replace(Regex("are(?=$|s$|d$)"), "~EHR~")
            .replace(Regex("ear(?=$|s$|d$)"), "~IHR~")
            .replace(Regex("eer(?=$|s$|d$)"), "~IHR~")
            .replace(Regex("ere(?=$|s$)"), "~IHR~")
            .replace(Regex("oor(?=$|s$)"), "~AOR~")
            .replace(Regex("ore(?=$|s$|d$)"), "~AOR~")
            .replace(Regex("ire(?=$|s$|d$)"), "~AYER~")
            .replace("ture", "~CHER~")
            .replace("ure", "~YER~")

        // 2. Trailing silent-e only when no marker already resolved the ending;
        // skip multi-syllable unstressed -age/-ive/-ice/-ace/-ile/-ute endings, but allow monosyllabic VCe (e.g. "race", "dice", "page", "mile", "cute")
        val stemVowelClusters = vowelGroups.findAll(w.dropLast(1)).count()
        val endsWithWeakNonMagicSuffix = stemVowelClusters > 1 && (
            w.endsWith("age") || w.endsWith("ive") || w.endsWith("ile") ||
                w.endsWith("ute") || w.endsWith("ice") || w.endsWith("ace")
            )
        val hasTrailingSilentE = !w.endsWith("~") &&
            w.length >= 3 &&
            w.endsWith("e") &&
            !w.endsWith("ee") &&
            !w.endsWith("ie") &&
            !w.endsWith("oe") &&
            !w.endsWith("ue") &&
            !w.endsWith("ye") &&
            !w.endsWith("le") &&
            !endsWithWeakNonMagicSuffix &&
            stemVowelClusters >= 1

        if (hasTrailingSilentE) {
            val stem = w.dropLast(1)
            val prevChar = stem.lastOrNull()
            val prev2 = if (stem.length >= 2) stem[stem.length - 2] else ' '
            val prev3 = if (stem.length >= 3) stem[stem.length - 3] else ' '
            // Only lengthen a single preceding vowel (avoid false triggers after vowel digraphs like ~ or double vowels)
            if (prevChar != null && prevChar !in "aeiouy~" && prev2 in "aeiouy" && prev3 !in "aeiou~") {
                val longVowel = when (prev2) {
                    'a' -> "EY"
                    'e' -> "IY"
                    'i', 'y' -> "AY"
                    'o' -> "OW"
                    'u' -> "UW"
                    else -> null
                }
                if (longVowel != null) {
                    val coda = when (prevChar) {
                        'c' -> "s"
                        'g' -> "j"
                        else -> prevChar.toString()
                    }
                    val prefix = stem.dropLast(2)
                    return tokenizePhonetic(prefix) +
                        PhoneticToken(longVowel, true) +
                        PhoneticToken(coda, false)
                }
            }
            // Preserve soft c -> s and soft g -> j before dropping trailing silent-e
            // (fixes "stance" -> stAEns, "fence" -> fEHns, "prince" -> prIHns, "hinge" -> hIHnj, "plunge" -> plAHnj)
            w = when {
                stem.endsWith("ang") -> stem.dropLast(3) + "~EY~nj"
                stem.endsWith("c") -> stem.dropLast(1) + "s"
                stem.endsWith("g") && !stem.endsWith("gg") -> stem.dropLast(1) + "j"
                else -> stem
            }
        }

        // 3. Long vowel + consonant cluster endings (after silent-e)
        if (w.endsWith("ind") && w.length >= 4 && !w.endsWith("wind")) {
            w = w.dropLast(3) + "~AY~nd"
        } else if (w.endsWith("ild") && w.length >= 4 && !w.endsWith("build")) {
            w = w.dropLast(3) + "~AY~ld"
        } else if (w.endsWith("old") && w.length >= 4) {
            w = w.dropLast(3) + "~OW~ld"
        } else if (w.endsWith("all") && w.length >= 4) {
            w = w.dropLast(3) + "~AO~l"
        }

        w = w.replace("ck", "k")
            .replace("ph", "f")
            .replace("tch", "ch")

        val out = mutableListOf<PhoneticToken>()
        var i = 0
        while (i < w.length) {
            if (w[i] == '~') {
                val end = w.indexOf('~', i + 1)
                if (end > i) {
                    val marker = w.substring(i + 1, end)
                    when (marker) {
                        "AY" -> out += PhoneticToken("AY", true)
                        "EY" -> out += PhoneticToken("EY", true)
                        "OW" -> out += PhoneticToken("OW", true)
                        "AO" -> out += PhoneticToken("AO", true)
                        "UW" -> out += PhoneticToken("UW", true)
                        "AH" -> out += PhoneticToken("AH", true)
                        "AW" -> out += PhoneticToken("AW", true)
                        "EHR" -> {
                            out += PhoneticToken("EH", true)
                            out += PhoneticToken("r", false)
                        }
                        "IHR" -> {
                            out += PhoneticToken("IH", true)
                            out += PhoneticToken("r", false)
                        }
                        "AOR" -> {
                            out += PhoneticToken("AO", true)
                            out += PhoneticToken("r", false)
                        }
                        "AYER" -> {
                            out += PhoneticToken("AY", true)
                            out += PhoneticToken("ER", true)
                            out += PhoneticToken("r", false)
                        }
                        "YER" -> {
                            out += PhoneticToken("ER", true)
                            out += PhoneticToken("r", false)
                        }
                        "CHER" -> {
                            out += PhoneticToken("ch", false)
                            out += PhoneticToken("ER", true)
                            out += PhoneticToken("r", false)
                        }
                        "SHAHN" -> {
                            out += PhoneticToken("sh", false)
                            out += PhoneticToken("AH", true)
                            out += PhoneticToken("n", false)
                        }
                        "AHS" -> {
                            out += PhoneticToken("AH", true)
                            out += PhoneticToken("s", false)
                        }
                    }
                    i = end + 1
                    continue
                }
            }

            val two = if (i + 1 < w.length) w.substring(i, i + 2) else ""
            when (two) {
                "ai", "ay", "ey" -> {
                    out += PhoneticToken("EY", true); i += 2; continue
                }
                "ee", "ea" -> {
                    out += PhoneticToken("IY", true); i += 2; continue
                }
                "oa" -> {
                    out += PhoneticToken("OW", true); i += 2; continue
                }
                "ow" -> {
                    val code = when {
                        isAwOwWord -> "AW"
                        i + 2 == w.length || w.endsWith("own") -> "OW"
                        else -> "AW"
                    }
                    out += PhoneticToken(code, true); i += 2; continue
                }
                "oo", "ew", "ue", "ui" -> {
                    val sub = w.substring(i)
                    val code = if (two == "oo" && (sub.startsWith("ook") || sub.startsWith("ood"))) "UH" else "UW"
                    out += PhoneticToken(code, true); i += 2; continue
                }
                "ou" -> {
                    val sub = w.substring(i)
                    val code = when {
                        sub.startsWith("ould") -> "UH"
                        sub.startsWith("oup") || sub.startsWith("outh") && word == "youth" -> "UW"
                        sub.startsWith("our") && (word in listOf("four", "pour", "your", "court", "course", "source")) -> "AO"
                        else -> "AW"
                    }
                    out += PhoneticToken(code, true); i += 2; continue
                }
                "oi", "oy" -> {
                    out += PhoneticToken("OY", true); i += 2; continue
                }
                "au", "aw" -> {
                    out += PhoneticToken("AO", true); i += 2; continue
                }
                "ar" -> {
                    out += PhoneticToken("AA", true)
                    out += PhoneticToken("r", false)
                    i += 2; continue
                }
                "er", "ir", "ur" -> {
                    out += PhoneticToken("ER", true)
                    out += PhoneticToken("r", false)
                    i += 2; continue
                }
                "or" -> {
                    out += PhoneticToken("AO", true)
                    out += PhoneticToken("r", false)
                    i += 2; continue
                }
                "ie" -> {
                    val code = if (i + 2 == w.length && out.none { it.isVowel }) "AY" else "IY"
                    out += PhoneticToken(code, true); i += 2; continue
                }
                "ch", "sh", "th", "ng" -> {
                    out += PhoneticToken(two, false); i += 2; continue
                }
            }

            val c = w[i]
            when (c) {
                'a' -> out += PhoneticToken("AE", true)
                'e' -> out += PhoneticToken("EH", true)
                'i' -> out += PhoneticToken("IH", true)
                'o' -> out += PhoneticToken("AA", true)
                'u' -> out += PhoneticToken("AH", true)
                'y' -> {
                    if (i == 0) {
                        out += PhoneticToken("y", false)
                    } else if (i == w.length - 1) {
                        val hasPriorVowel = out.any { it.isVowel }
                        out += PhoneticToken(if (!hasPriorVowel) "AY" else "IY", true)
                    } else {
                        out += PhoneticToken("IH", true)
                    }
                }
                'c' -> {
                    val next = w.getOrNull(i + 1)
                    out += PhoneticToken(if (next in listOf('e', 'i', 'y')) "s" else "k", false)
                }
                'x' -> {
                    out += PhoneticToken("k", false)
                    out += PhoneticToken("s", false)
                }
                else -> {
                    if (c.isLetter()) {
                        val prev = out.lastOrNull()
                        if (prev == null || prev.isVowel || prev.code != c.toString()) {
                            out += PhoneticToken(c.toString(), false)
                        }
                    }
                }
            }
            i++
        }
        return out
    }

    private data class SchemeToken(val letter: String, val isSlant: Boolean)

    private fun tokenizeSchemePattern(pattern: String): List<SchemeToken> {
        val tokens = mutableListOf<SchemeToken>()
        var i = 0
        while (i < pattern.length) {
            var isSlant = false
            if (pattern[i] == '~') {
                isSlant = true
                i++
                if (i >= pattern.length) break
            }
            val ch = pattern[i]
            if (ch == 'R' && i + 1 < pattern.length && pattern[i + 1].isDigit()) {
                val start = i
                i++
                while (i < pattern.length && pattern[i].isDigit()) i++
                tokens.add(SchemeToken(pattern.substring(start, i), isSlant))
            } else {
                tokens.add(SchemeToken(ch.toString(), isSlant))
                i++
            }
        }
        return tokens
    }

    fun classifyScheme(pattern: String): String {
        if (pattern.isEmpty()) return "Empty"
        val tokens = tokenizeSchemePattern(pattern)
        if (tokens.isEmpty()) return "Empty"
        if (tokens.size == 1) return "Single Line"

        val hasSlant = tokens.any { it.isSlant }
        val letters = tokens.map { it.letter }
        val uniqueCount = letters.toSet().size
        val baseClass = when {
            uniqueCount == letters.size -> "Free Verse"
            uniqueCount == 1 && letters.size >= 2 -> "Monorhyme"
            letters.chunked(2).all { it.size == 2 && it[0] == it[1] } ->
                if (letters.size == 2) "Couplet" else "Couplets"
            letters.size >= 4 && letters.size % 4 == 0 &&
                letters.chunked(4).all { q -> q[0] == q[2] && q[1] == q[3] && q[0] != q[1] } ->
                "Alternate Rhyme"
            letters.size >= 4 && letters.size % 4 == 0 &&
                letters.chunked(4).all { q -> q[0] == q[3] && q[1] == q[2] && q[0] != q[1] } ->
                "Enclosed Rhyme"
            letters.size >= 4 && letters.size % 4 == 0 &&
                letters.chunked(4).all { q -> q[1] == q[3] && q[0] != q[1] && q[0] != q[2] && q[1] != q[2] } ->
                "Ballad Quatrain"
            letters.joinToString("") == "AAB" || letters.joinToString("") == "ABB" -> "Triplet + Line"
            letters.joinToString("") == "ABA" -> "Alternating Trio"
            letters.joinToString("") == "AABBA" -> "Limerick"
            letters.joinToString("") == "ABABCC" || letters.joinToString("") == "AABBCC" -> "Sestet"
            letters.joinToString("") == "AABCCB" -> "Tail Rhyme"
            letters.joinToString("") == "ABCABC" -> "Interlaced Sestet"
            letters.size >= 3 && letters[0] == letters[1] && letters.drop(2).toSet().size == 1 -> "Couplets"
            else -> "Mixed Rhyme"
        }
        return if (hasSlant && baseClass != "Free Verse") "$baseClass (Slant)" else baseClass
    }

    fun parseStructures(lyrics: String): List<LyricStructureBlock> {
        if (lyrics.isEmpty()) return emptyList()
        val lines = lyrics.split("\n")
        val blocks = mutableListOf<LyricStructureBlock>()
        var currentLabel: String? = null
        val currentLines = mutableListOf<String>()
        var seenHeader = false

        fun flushBlock() {
            val body = currentLines.joinToString("\n").trim('\n')
            if (seenHeader || body.isNotEmpty()) {
                blocks.add(
                    LyricStructureBlock(
                        id = "sec_${blocks.size}",
                        label = currentLabel,
                        body = body
                    )
                )
            }
            currentLines.clear()
        }

        lines.forEach { line ->
            val match = sectionHeader.matchEntire(line)
            if (match != null) {
                flushBlock()
                seenHeader = true
                currentLabel = match.groupValues[1].trim()
            } else {
                currentLines.add(line)
            }
        }
        flushBlock()
        return blocks
    }

    fun serializeStructures(blocks: List<LyricStructureBlock>): String {
        return blocks.joinToString("\n\n") { block ->
            val cleanBody = block.body.trimEnd('\n')
            val label = block.label?.trim()?.takeIf { it.isNotEmpty() }
            when {
                label != null && cleanBody.isNotEmpty() -> "[$label]\n$cleanBody"
                label != null -> "[$label]"
                else -> cleanBody
            }
        }
    }

    private val trailingSectionNumberRegex = Regex("""^(.+?)\s+\d+$""")

    fun normalizeSectionBaseName(rawLabel: String): String {
        val clean = rawLabel.trim().replace("[", "").replace("]", "").trim()
        if (clean.isEmpty()) return ""
        return trailingSectionNumberRegex.matchEntire(clean)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: clean
    }

    fun resolveOrderedSections(lyrics: String): List<OrderedSectionItem> {
        val rawLines = lyrics.split("\n")
        val rawBlocks = mutableListOf<Triple<Int, Int, String?>>() // startLineIdx, startCharOffset, label
        val bodies = mutableListOf<MutableList<String>>()
        var seenHeader = false
        var currentLabel: String? = null
        var currentLineIdx = 0
        var currentCharOffset = 0
        var currentLines = mutableListOf<String>()
        var charPos = 0

        fun flush() {
            val bodyText = currentLines.joinToString("\n").trim('\n')
            if (seenHeader || bodyText.isNotEmpty()) {
                rawBlocks.add(Triple(currentLineIdx, currentCharOffset, currentLabel))
                bodies.add(currentLines.toMutableList())
            }
            currentLines = mutableListOf()
        }

        rawLines.forEachIndexed { idx, line ->
            val match = sectionHeader.matchEntire(line)
            if (match != null) {
                flush()
                seenHeader = true
                currentLabel = match.groupValues[1].trim()
                currentLineIdx = idx
                currentCharOffset = charPos
            } else {
                if (!seenHeader && bodies.isEmpty() && currentLines.isEmpty()) {
                    currentLineIdx = idx
                    currentCharOffset = charPos
                }
                currentLines.add(line)
            }
            charPos += line.length + 1
        }
        flush()

        if (rawBlocks.isEmpty()) return emptyList()

        val baseCounts = HashMap<String, Int>()
        rawBlocks.forEach { (_, _, raw) ->
            val base = normalizeSectionBaseName(raw.orEmpty()).lowercase()
            if (base.isNotEmpty()) {
                baseCounts[base] = (baseCounts[base] ?: 0) + 1
            }
        }

        val seenCounts = HashMap<String, Int>()
        return rawBlocks.mapIndexed { idx, (lineIdx, offset, raw) ->
            val cleanRaw = raw?.trim().orEmpty()
            val display = if (cleanRaw.isEmpty()) {
                "Intro / Unlabeled"
            } else {
                val base = normalizeSectionBaseName(cleanRaw)
                val baseKey = base.lowercase()
                val total = baseCounts[baseKey] ?: 1
                val occ = (seenCounts[baseKey] ?: 0) + 1
                seenCounts[baseKey] = occ
                when {
                    total <= 1 -> cleanRaw
                    occ == 1 -> base
                    else -> "$base $occ"
                }
            }
            OrderedSectionItem(
                blockIndex = idx,
                rawLabel = raw,
                displayLabel = display,
                body = bodies[idx].joinToString("\n").trim('\n'),
                charOffset = offset,
                lineIndex = lineIdx
            )
        }
    }

    fun nextStructureHeaderLabel(lyrics: String, desiredKind: String): String {
        val blocks = parseStructures(lyrics)
        return nextStructureHeaderLabel(blocks, desiredKind)
    }

    fun nextStructureHeaderLabel(blocks: List<LyricStructureBlock>, desiredKind: String): String {
        val base = normalizeSectionBaseName(desiredKind).ifBlank { desiredKind.trim() }
        val baseKey = base.lowercase()
        val count = blocks.count { b ->
            val lbl = b.label?.trim().orEmpty()
            lbl.isNotEmpty() && normalizeSectionBaseName(lbl).lowercase() == baseKey
        }
        return if (count <= 0) base else "$base ${count + 1}"
    }

    fun renumberDuplicateStructureLabels(blocks: List<LyricStructureBlock>): List<LyricStructureBlock> {
        if (blocks.isEmpty()) return blocks
        val baseCounts = HashMap<String, Int>()
        blocks.forEach { block ->
            val lbl = block.label?.trim().orEmpty()
            if (lbl.isNotEmpty()) {
                val key = normalizeSectionBaseName(lbl).lowercase()
                baseCounts[key] = (baseCounts[key] ?: 0) + 1
            }
        }
        val seen = HashMap<String, Int>()
        return blocks.map { block ->
            val lbl = block.label?.trim().orEmpty()
            if (lbl.isEmpty()) {
                block
            } else {
                val base = normalizeSectionBaseName(lbl)
                val key = base.lowercase()
                val total = baseCounts[key] ?: 1
                val occ = (seen[key] ?: 0) + 1
                seen[key] = occ
                val nextLabel = when {
                    total <= 1 -> lbl
                    occ == 1 -> base
                    else -> "$base $occ"
                }
                if (nextLabel == block.label) block else block.copy(label = nextLabel)
            }
        }
    }

    private fun indexToSchemeLetter(index: Int): String {
        return if (index < 26) {
            ('A' + index).toString()
        } else {
            "R${index + 1}"
        }
    }

    fun analyze(lyrics: String, cursorIndex: Int): Stats {
        val safeCursor = cursorIndex.coerceIn(0, lyrics.length)
        val rawLines = lyrics.split("\n")
        val currentLineIdx = lyrics.substring(0, safeCursor).count { it == '\n' }
            .coerceIn(0, (rawLines.size - 1).coerceAtLeast(0))

        val sections = mutableListOf<SectionMarker>()
        val rawLineEntries = mutableListOf<RawLineMeta>()
        var pos = 0
        rawLines.forEachIndexed { idx, text ->
            val match = sectionHeader.matchEntire(text)
            val isHeader = match != null
            val headerLabel = match?.groupValues?.get(1)?.trim()
            if (headerLabel != null) {
                sections.add(SectionMarker(label = headerLabel, charOffset = pos, lineIndex = idx))
            }
            val syllables = if (isHeader) 0 else countLineSyllables(text)
            val endWord = if (isHeader) "" else extractEndWord(text)
            val phonetics = if (endWord.isNotEmpty()) computeRhymePhonetics(endWord) else null
            rawLineEntries.add(
                RawLineMeta(
                    lineIndex = idx,
                    charStartOffset = pos,
                    text = text,
                    isHeader = isHeader,
                    headerLabel = headerLabel,
                    syllables = syllables,
                    endWord = endWord,
                    perfectKey = phonetics?.first,
                    vowelKey = phonetics?.second
                )
            )
            pos += text.length + 1
        }

        // Assign sequential perfect + slant rhyme clusters for gutter badges & Detected End Rhymes
        val rhymingEntries = rawLineEntries.filter {
            !it.isHeader && it.endWord.isNotBlank() &&
                (it.perfectKey != null || hasRhymeZoneEntry(it.endWord))
        }
        val overallResolved = assignSchemeClusters(rhymingEntries)
        val lineAssignmentByLineIndex = overallResolved.lineAssignments

        val lineGroupIndexMap = HashMap<Int, Int>()
        val lineLetterMap = HashMap<Int, String>()
        val lineIsSlantMap = HashMap<Int, Boolean>()
        val rhymeGroups = mutableListOf<RhymeGroup>()

        // Build display RhymeGroups for any base letter whose lines actually participate in a rhyme (>= 2 lines)
        val activeClustersByBaseIdx = LinkedHashMap<Int, MutableList<RawLineMeta>>()
        val clusterHasPerfectPair = HashMap<Int, Boolean>()
        val perfectClusterCounts = HashMap<Int, MutableMap<Int, Int>>()

        overallResolved.lineAssignments.values.forEach { assign ->
            activeClustersByBaseIdx.getOrPut(assign.groupBaseIndex) { mutableListOf() }.add(assign.entry)
            if (!assign.isSlant) {
                val m = perfectClusterCounts.getOrPut(assign.groupBaseIndex) { mutableMapOf() }
                // Track how many lines are non-slant in this base group
                m[0] = (m[0] ?: 0) + 1
                if ((m[0] ?: 0) >= 2) {
                    clusterHasPerfectPair[assign.groupBaseIndex] = true
                }
            }
        }

        var nextVisibleGroupIdx = 0
        activeClustersByBaseIdx.forEach { (baseIdx, entriesInGroup) ->
            if (entriesInGroup.size >= 2) {
                val baseLetter = indexToSchemeLetter(baseIdx)
                val isPureSlantGroup = clusterHasPerfectPair[baseIdx] != true
                val groupDisplayLetter = if (isPureSlantGroup) "~$baseLetter" else baseLetter
                val visIdx = nextVisibleGroupIdx++
                rhymeGroups.add(
                    RhymeGroup(
                        letter = groupDisplayLetter,
                        groupIndex = visIdx,
                        rhymeKey = entriesInGroup.first().perfectKey ?: entriesInGroup.first().endWord.lowercase(),
                        words = entriesInGroup.map { it.endWord }.distinctBy { it.lowercase() },
                        lineNumbers = entriesInGroup.map { it.lineIndex + 1 },
                        isSlantGroup = isPureSlantGroup
                    )
                )
                entriesInGroup.forEach { e ->
                    val rawAssign = lineAssignmentByLineIndex[e.lineIndex]
                    val isSlant = isPureSlantGroup || (rawAssign?.isSlant == true)
                    lineGroupIndexMap[e.lineIndex] = visIdx
                    lineLetterMap[e.lineIndex] = if (isSlant) "~$baseLetter" else baseLetter
                    lineIsSlantMap[e.lineIndex] = isSlant
                }
            }
        }

        val analyzedLines = rawLineEntries.map { entry ->
            LineAnalysis(
                lineIndex = entry.lineIndex,
                charStartOffset = entry.charStartOffset,
                text = entry.text,
                isHeader = entry.isHeader,
                headerLabel = entry.headerLabel,
                syllables = entry.syllables,
                endWord = entry.endWord,
                rhymeLetter = lineLetterMap[entry.lineIndex],
                rhymeGroupIndex = lineGroupIndexMap[entry.lineIndex] ?: -1,
                isSlantRhyme = lineIsSlantMap[entry.lineIndex] == true
            )
        }

        val overallPattern = overallResolved.pattern
        val overallLabel = if (overallPattern.isEmpty()) "Start writing" else classifyScheme(overallPattern)

        // Per-section rhyme scheme using top-to-bottom ordered numbered labels
        val orderedSections = resolveOrderedSections(lyrics)
        val orderedByLineIdx = orderedSections.associateBy { it.lineIndex }
        val sectionSchemes = mutableListOf<SectionRhymeScheme>()
        var currentSecName = if (sections.isEmpty()) "Lyrics" else "Intro / Unlabeled"
        val currentSecLines = mutableListOf<RawLineMeta>()

        fun flushSectionScheme() {
            val activeLines = currentSecLines.filter { !it.isHeader && it.text.isNotBlank() }
            if (activeLines.isNotEmpty()) {
                val secResolved = assignSchemeClusters(
                    activeLines.filter {
                        it.endWord.isNotBlank() && (it.perfectKey != null || hasRhymeZoneEntry(it.endWord))
                    }
                )
                val pat = secResolved.pattern
                sectionSchemes.add(
                    SectionRhymeScheme(
                        sectionLabel = currentSecName,
                        pattern = pat.ifEmpty { "—" },
                        classification = if (pat.isEmpty()) "No lines" else classifyScheme(pat),
                        lineCount = activeLines.size,
                        totalSyllables = activeLines.sumOf { it.syllables }
                    )
                )
            }
            currentSecLines.clear()
        }

        rawLineEntries.forEach { entry ->
            if (entry.isHeader) {
                flushSectionScheme()
                currentSecName = orderedByLineIdx[entry.lineIndex]?.displayLabel
                    ?: entry.headerLabel
                    ?: "Section"
            } else {
                currentSecLines.add(entry)
            }
        }
        flushSectionScheme()

        // Accurate near / slant rhymes: check RhymeZone slant matches + coda/frame-compatible pairs
        val slantPairs = mutableListOf<SlantRhymePair>()
        val seenSlantPairs = mutableSetOf<String>()
        val endWordLines = rawLineEntries.filter {
            !it.isHeader && it.endWord.isNotBlank() &&
                ((it.perfectKey != null && it.vowelKey != null) || hasRhymeZoneEntry(it.endWord))
        }
        for (i in endWordLines.indices) {
            val a = endWordLines[i]
            val lookAheadLimit = (i + 6).coerceAtMost(endWordLines.size)
            for (j in (i + 1) until lookAheadLimit) {
                val b = endWordLines[j]
                if (a.endWord.equals(b.endWord, ignoreCase = true)) continue
                if (arePerfectRhymes(a.endWord, b.endWord, a.perfectKey, b.perfectKey)) continue
                if (!areSlantRhymes(a.endWord, b.endWord)) continue
                val pairSignature = listOf(a.endWord.lowercase(), b.endWord.lowercase()).sorted().joinToString("|")
                if (seenSlantPairs.add(pairSignature)) {
                    slantPairs.add(
                        SlantRhymePair(
                            wordA = a.endWord,
                            lineA = a.lineIndex + 1,
                            wordB = b.endWord,
                            lineB = b.lineIndex + 1
                        )
                    )
                }
            }
        }

        // Internal rhymes inside a single line (skip trivial stop-word-only pairs like "to / you")
        val internalRhymes = mutableListOf<InternalRhymeHit>()
        rawLineEntries.filter { !it.isHeader && it.text.isNotBlank() }.forEach { entry ->
            val words = entry.text.trim().split(whitespace)
                .map { it.replace(edgePunct, "") }
                .filter { nonAlpha.replace(it.lowercase(), "").length >= 2 }
            if (words.size >= 2) {
                val buckets = mutableListOf<MutableList<String>>()
                val bucketKeys = mutableListOf<String?>()
                words.forEach { w ->
                    val wKey = computeRhymePhonetics(w)?.first
                    val existingIdx = buckets.indices.firstOrNull { idx ->
                        val rep = buckets[idx].first()
                        arePerfectRhymes(w, rep, wKey, bucketKeys[idx])
                    }
                    if (existingIdx != null) {
                        if (buckets[existingIdx].none { it.equals(w, ignoreCase = true) }) {
                            buckets[existingIdx].add(w)
                        }
                    } else if (wKey != null || hasRhymeZoneEntry(w)) {
                        buckets.add(mutableListOf(w))
                        bucketKeys.add(wKey)
                    }
                }
                val matchBucket = buckets.firstOrNull { bucket ->
                    bucket.size >= 2 && bucket.any { w -> w.lowercase() !in internalStopWords }
                }
                if (matchBucket != null) {
                    internalRhymes.add(
                        InternalRhymeHit(
                            lineNumber = entry.lineIndex + 1,
                            words = matchBucket.take(4)
                        )
                    )
                }
            }
        }

        val currentLineSyllables = rawLineEntries.getOrNull(currentLineIdx)?.syllables ?: 0
        val bracketSectionTag = Regex("\\[[^\\]]*]")
        val words = rawLineEntries
            .asSequence()
            .filter { !it.isHeader && it.text.isNotBlank() }
            .sumOf { entry ->
                val cleaned = bracketSectionTag.replace(entry.text, " ")
                nonWhitespace.findAll(cleaned).count()
            }
        val lyricLines = rawLineEntries.count { !it.isHeader && it.text.isNotBlank() }
        val totalSyllables = rawLineEntries.sumOf { it.syllables }

        return Stats(
            currentLineNumber = currentLineIdx + 1,
            currentLineSyllables = currentLineSyllables,
            wordCount = words,
            lyricLineCount = lyricLines,
            totalSyllables = totalSyllables,
            sections = sections,
            lines = analyzedLines,
            rhymeGroups = rhymeGroups,
            slantPairs = slantPairs.take(8),
            internalRhymes = internalRhymes.take(8),
            overallSchemePattern = overallPattern.ifEmpty { "—" },
            overallSchemeLabel = if (overallPattern.isEmpty()) "Start writing" else overallLabel,
            sectionSchemes = sectionSchemes
        )
    }

    private data class LineSchemeAssignment(
        val entry: RawLineMeta,
        val groupBaseIndex: Int,
        val isSlant: Boolean
    )

    private data class ResolvedSchemeResult(
        val pattern: String,
        val lineAssignments: Map<Int, LineSchemeAssignment>
    )

    private fun assignSchemeClusters(entries: List<RawLineMeta>): ResolvedSchemeResult {
        if (entries.isEmpty()) return ResolvedSchemeResult("", emptyMap())

        // Union/bucket exact rhymes first
        val clusterReps = mutableListOf<RawLineMeta>()
        val clusterMembers = mutableListOf<MutableList<Int>>() // indices into `entries`
        val entryCluster = IntArray(entries.size)

        entries.forEachIndexed { idx, e ->
            val matchC = clusterReps.indexOfFirst { rep ->
                arePerfectRhymes(e.endWord, rep.endWord, e.perfectKey, rep.perfectKey)
            }
            if (matchC >= 0) {
                clusterMembers[matchC].add(idx)
                entryCluster[idx] = matchC
            } else {
                val newC = clusterReps.size
                clusterReps.add(e)
                clusterMembers.add(mutableListOf(idx))
                entryCluster[idx] = newC
            }
        }

        // Link singleton perfect clusters via near/slant rhymes:
        // - If singleton slant-rhymes with a multi-line perfect cluster -> attaches as slant (~A) to that group
        // - If two singletons slant-rhyme with each other -> merge into a slant-only group (~A / ~A)
        val mergedIntoCluster = IntArray(clusterReps.size) { it }
        val isClusterPureSlant = BooleanArray(clusterReps.size) { false }
        val isEntrySlant = BooleanArray(entries.size) { false }

        fun findRoot(c: Int): Int {
            var cur = c
            while (mergedIntoCluster[cur] != cur) cur = mergedIntoCluster[cur]
            return cur
        }

        for (c in clusterReps.indices) {
            if (findRoot(c) != c) continue
            if (clusterMembers[c].size != 1) continue
            val candIdx = clusterMembers[c].first()
            val candEntry = entries[candIdx]

            // Search for an earlier line within reasonable proximity (same verse / 8 lines) that slant-rhymes
            var targetRoot = -1
            for (prevIdx in (candIdx - 1) downTo maxOf(0, candIdx - 8)) {
                val prevEntry = entries[prevIdx]
                if (areSlantRhymes(candEntry.endWord, prevEntry.endWord)) {
                    targetRoot = findRoot(entryCluster[prevIdx])
                    break
                }
            }
            // If none earlier, look ahead within 8 lines (handles 2-line slant couplet or ABAB slant)
            if (targetRoot < 0) {
                for (nextIdx in (candIdx + 1) until minOf(entries.size, candIdx + 8)) {
                    val nextEntry = entries[nextIdx]
                    if (areSlantRhymes(candEntry.endWord, nextEntry.endWord)) {
                        targetRoot = findRoot(entryCluster[nextIdx])
                        break
                    }
                }
            }

            if (targetRoot >= 0 && targetRoot != c) {
                val targetIsSingletonPerfect = clusterMembers[targetRoot].none { !isEntrySlant[it] } ||
                    (clusterMembers[targetRoot].size == 1)
                if (targetIsSingletonPerfect) {
                    isClusterPureSlant[targetRoot] = true
                    clusterMembers[targetRoot].forEach { mIdx -> isEntrySlant[mIdx] = true }
                }
                isEntrySlant[candIdx] = true
                mergedIntoCluster[c] = targetRoot
                clusterMembers[targetRoot].add(candIdx)
            }
        }

        // Assign canonical A, B, C... indices in first-appearance order across lines
        val rootToBaseIdx = LinkedHashMap<Int, Int>()
        val assignments = LinkedHashMap<Int, LineSchemeAssignment>()
        val sb = StringBuilder()
        entries.forEachIndexed { idx, e ->
            val root = findRoot(entryCluster[idx])
            val baseIdx = rootToBaseIdx.getOrPut(root) { rootToBaseIdx.size }
            val slantFlag = isClusterPureSlant[root] || isEntrySlant[idx]
            val baseLetter = indexToSchemeLetter(baseIdx)
            if (slantFlag) sb.append('~')
            sb.append(baseLetter)
            assignments[e.lineIndex] = LineSchemeAssignment(
                entry = e,
                groupBaseIndex = baseIdx,
                isSlant = slantFlag
            )
        }
        return ResolvedSchemeResult(pattern = sb.toString(), lineAssignments = assignments)
    }

    private data class RawLineMeta(
        val lineIndex: Int,
        val charStartOffset: Int,
        val text: String,
        val isHeader: Boolean,
        val headerLabel: String?,
        val syllables: Int,
        val endWord: String,
        val perfectKey: String?,
        val vowelKey: String?
    )
}

data class AltSwapTarget(
    val key: String,
    val label: String,
    val blockIndex: Int?
)

object AltTakesStructureSwapper {
    const val ENTIRE_SONG_KEY = "__ENTIRE_SONG__"
    private val headerLineRegex = Regex("^\\s*\\[(.+?)]\\s*$")

    fun buildTargets(mainLyrics: String): List<AltSwapTarget> {
        val targets = mutableListOf(
            AltSwapTarget(
                key = ENTIRE_SONG_KEY,
                label = "Entire Song",
                blockIndex = null
            )
        )
        val ordered = LyricAnalyzer.resolveOrderedSections(mainLyrics)
        if (ordered.isEmpty()) return targets
        if (ordered.size == 1 && ordered[0].rawLabel.isNullOrBlank()) {
            return targets
        }

        ordered.forEach { sec ->
            targets.add(
                AltSwapTarget(
                    key = "sec_${sec.blockIndex}",
                    label = sec.displayLabel,
                    blockIndex = sec.blockIndex
                )
            )
        }
        return targets
    }

    fun extractTargetBody(mainLyrics: String, target: AltSwapTarget): String {
        val idx = target.blockIndex ?: return mainLyrics
        val blocks = LyricAnalyzer.parseStructures(mainLyrics)
        return blocks.getOrNull(idx)?.body.orEmpty()
    }

    fun swapAltWithTarget(
        mainLyrics: String,
        altText: String,
        target: AltSwapTarget
    ): Pair<String, String> {
        val idx = target.blockIndex ?: return altText.trim('\n') to mainLyrics.trim('\n')
        val blocks = LyricAnalyzer.parseStructures(mainLyrics).toMutableList()
        val chosen = blocks.getOrNull(idx) ?: return altText to mainLyrics
        val previousSectionBody = chosen.body
        val cleanedAltBody = stripRedundantSectionHeader(altText, chosen.label, target.label)
        if (chosen.label.isNullOrBlank() && cleanedAltBody.isBlank()) {
            blocks.removeAt(idx)
        } else {
            blocks[idx] = chosen.copy(body = cleanedAltBody)
        }
        val nextMainLyrics = LyricAnalyzer.serializeStructures(blocks)
        return nextMainLyrics to previousSectionBody
    }

    private fun stripRedundantSectionHeader(
        rawAlt: String,
        rawLabel: String?,
        displayLabel: String
    ): String {
        val expectedRaw = rawLabel?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val expectedDisplay = displayLabel.trim().lowercase().takeIf { it.isNotEmpty() }
        val expectedBase = rawLabel?.let { LyricAnalyzer.normalizeSectionBaseName(it).lowercase() }
        val lines = rawAlt.split("\n").toMutableList()
        while (lines.isNotEmpty() && lines.first().isBlank()) {
            lines.removeAt(0)
        }
        if (lines.isNotEmpty()) {
            val match = headerLineRegex.matchEntire(lines.first())
            if (match != null) {
                val found = match.groupValues[1].trim().lowercase()
                val foundBase = LyricAnalyzer.normalizeSectionBaseName(found).lowercase()
                if (found == expectedRaw || found == expectedDisplay || (expectedBase != null && foundBase == expectedBase)) {
                    lines.removeAt(0)
                }
            }
        }
        return lines.joinToString("\n").trim('\n')
    }
}
