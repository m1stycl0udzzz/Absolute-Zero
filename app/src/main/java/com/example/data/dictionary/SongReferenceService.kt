package com.example.data.dictionary

import com.example.data.model.SongReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

object SongReferenceService {

    private val SPOTIFY_TRACK_ID_REGEX = Regex(
        """(?:https?://(?:open|play)\.spotify\.com/(?:intl-[a-zA-Z0-9-]+/)?(?:embed/)?track/|spotify:track:)([A-Za-z0-9]{10,40})""",
        RegexOption.IGNORE_CASE
    )
    private val SPOTIFY_ALBUM_ID_REGEX = Regex(
        """(?:https?://(?:open|play)\.spotify\.com/(?:intl-[a-zA-Z0-9-]+/)?(?:embed/)?album/|spotify:album:)([A-Za-z0-9]{10,40})""",
        RegexOption.IGNORE_CASE
    )
    private val SPOTIFY_SHORT_LINK_REGEX = Regex(
        """https?://spotify\.(?:link|app\.link)/[A-Za-z0-9_-]+""",
        RegexOption.IGNORE_CASE
    )
    private val SPOTIFY_NON_TRACK_REGEX = Regex(
        """https?://(?:open|play)\.spotify\.com/(?:intl-[a-zA-Z0-9-]+/)?(playlist|artist|episode|show)/""",
        RegexOption.IGNORE_CASE
    )

    data class SpotifyAlbumTrackOption(
        val spotifyTrackId: String,
        val spotifyUrl: String,
        val title: String,
        val artist: String,
        val trackNumber: Int,
        val previewUrl: String = ""
    )

    data class CatalogTrackCandidate(
        val source: String,
        val title: String,
        val artist: String,
        val albumName: String,
        val coverUrl: String = "",
        val previewUrl: String = "",
        val trackCount: Int = 0,
        val collectionType: String = "",
        val isExplicitLiveOrRemix: Boolean = false
    )

    data class SpotifyTrackAudioResolution(
        val spotifyTrackId: String,
        val spotifyUrl: String,
        val title: String,
        val artist: String,
        val albumName: String,
        val isAlbumVersion: Boolean,
        val audioPreviewUrl: String,
        val coverUrl: String = "",
        val deduplicatedCandidateCount: Int = 0
    )

    data class SpotifyAlbumResolution(
        val albumId: String,
        val albumName: String,
        val artist: String,
        val coverUrl: String,
        val spotifyAlbumUrl: String,
        val tracks: List<SpotifyAlbumTrackOption>
    ) {
        fun toSongReferences(selectedTracks: List<SpotifyAlbumTrackOption>): List<SongReference> {
            val sharedKey = buildAlbumKey(artist = artist, albumName = albumName)
            return selectedTracks.map { item ->
                SongReference(
                    id = "sp_${item.spotifyTrackId.take(28)}_${UUID.randomUUID().toString().take(6)}",
                    title = item.title.take(160),
                    artist = item.artist.ifBlank { artist }.take(120),
                    albumName = albumName.take(160),
                    albumKey = sharedKey.take(160),
                    coverUrl = coverUrl.take(400),
                    spotifyUrl = item.spotifyUrl.take(300),
                    spotifyTrackId = item.spotifyTrackId.take(80),
                    isAlbumVersion = true
                )
            }
        }
    }

    fun looksLikeSpotifyTrackInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        return SPOTIFY_TRACK_ID_REGEX.containsMatchIn(trimmed) ||
            SPOTIFY_ALBUM_ID_REGEX.containsMatchIn(trimmed) ||
            SPOTIFY_SHORT_LINK_REGEX.containsMatchIn(trimmed)
    }

    fun looksLikeSpotifyAlbumInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        return SPOTIFY_ALBUM_ID_REGEX.containsMatchIn(trimmed)
    }

    suspend fun resolveSpotifyTrack(rawInput: String): Result<SongReference> =
        resolveSpotifyTrackInternal(rawInput).map { (ref, _) -> ref }

    suspend fun resolveSpotifyTrackForAudioImport(rawInput: String): Result<SpotifyTrackAudioResolution> =
        resolveSpotifyTrackInternal(rawInput).mapCatching { (ref, audioResolution) ->
            if (audioResolution.audioPreviewUrl.isBlank()) {
                throw IllegalStateException(
                    "No downloadable audio preview was found for “${ref.title}”. Try another Spotify track link."
                )
            }
            audioResolution
        }

    private suspend fun resolveSpotifyTrackInternal(
        rawInput: String
    ): Result<Pair<SongReference, SpotifyTrackAudioResolution>> = withContext(Dispatchers.IO) {
        val cleanedInput = rawInput.trim()
        if (cleanedInput.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please paste a Spotify song or album link."))
        }

        val trackId = extractOrFollowTrackId(cleanedInput)
        if (trackId == null) {
            val nonTrackType = SPOTIFY_NON_TRACK_REGEX.find(cleanedInput)?.groupValues?.getOrNull(1)
            val msg = if (!nonTrackType.isNullOrBlank()) {
                "That looks like a Spotify $nonTrackType link. Paste a song link (open.spotify.com/track/...) or an album link (open.spotify.com/album/...)."
            } else {
                "Could not find a Spotify track in that link. Paste a song link like open.spotify.com/track/..."
            }
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        val canonicalSpotifyUrl = "https://open.spotify.com/track/$trackId"

        var spTitle = ""
        var spArtist = ""
        var spAlbum = ""
        var spCoverUrl = ""
        var spPreviewUrl = ""
        var spIsAlbum: Boolean? = null

        // 1. Primary: Spotify embed __NEXT_DATA__ (works reliably without API keys)
        runCatching {
            val embedHtml = fetchUrlText("https://open.spotify.com/embed/track/$trackId")
            if (embedHtml.isNotBlank()) {
                val parsed = parseSpotifyEmbedNextData(embedHtml)
                if (parsed.title.isNotBlank()) spTitle = parsed.title
                if (parsed.artist.isNotBlank()) spArtist = parsed.artist
                if (parsed.albumName.isNotBlank()) spAlbum = parsed.albumName
                if (parsed.coverUrl.isNotBlank()) spCoverUrl = parsed.coverUrl
                if (parsed.previewUrl.isNotBlank()) spPreviewUrl = parsed.previewUrl
                spIsAlbum = parsed.isAlbum
            }
        }

        // 2. Backup / supplement via Spotify oEmbed
        if (spTitle.isBlank() || spCoverUrl.isBlank() || spArtist.isBlank()) {
            runCatching {
                val encoded = URLEncoder.encode(canonicalSpotifyUrl, "UTF-8")
                val oembedRaw = fetchUrlText("https://open.spotify.com/oembed?url=$encoded")
                if (oembedRaw.isNotBlank()) {
                    val obj = JSONObject(oembedRaw)
                    if (spTitle.isBlank()) {
                        spTitle = obj.optString("title").trim()
                    }
                    if (spArtist.isBlank()) {
                        spArtist = obj.optString("author_name").trim()
                    }
                    if (spCoverUrl.isBlank()) {
                        spCoverUrl = obj.optString("thumbnail_url").trim()
                    }
                }
            }
        }

        // 3. Fallback / supplement via Spotify track page meta tags
        if (spTitle.isBlank() || spArtist.isBlank() || spCoverUrl.isBlank()) {
            runCatching {
                val pageHtml = fetchUrlText(canonicalSpotifyUrl)
                if (pageHtml.isNotBlank()) {
                    val ogTitle = extractMetaContent(pageHtml, "og:title")
                    val ogDesc = extractMetaContent(pageHtml, "og:description")
                    val ogImage = extractMetaContent(pageHtml, "og:image")
                    val ogAudio = extractMetaContent(pageHtml, "og:audio")
                    val htmlTitle = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(pageHtml)?.groupValues?.getOrNull(1).orEmpty()

                    if (spTitle.isBlank() && ogTitle.isNotBlank()) {
                        spTitle = ogTitle
                    }
                    if (spArtist.isBlank()) {
                        spArtist = parseArtistFromSpotifyDescription(ogDesc, htmlTitle)
                    }
                    if (spCoverUrl.isBlank() && ogImage.isNotBlank()) {
                        spCoverUrl = ogImage
                    }
                    if (spPreviewUrl.isBlank() && ogAudio.startsWith("https://", ignoreCase = true)) {
                        spPreviewUrl = ogAudio
                    }
                }
            }
        }

        spTitle = cleanTrackTitle(spTitle)
        spArtist = spArtist.trim()

        if (spTitle.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Could not read song details from Spotify. Check your internet connection and link, then try again.")
            )
        }

        // 4. Collect catalog matches across iTunes + Deezer + Spotify embed, deduplicate, and prioritize standard studio albums over singles/compilations
        val itunesCandidates = runCatching {
            collectItunesCandidates(
                targetTitle = spTitle,
                targetArtist = spArtist
            )
        }.getOrDefault(emptyList())

        val needDeezer = itunesCandidates.none {
            !isSingleOrEpRelease(it.albumName, it.title, it.trackCount, it.collectionType) &&
                !isCompilationReleaseName(it.albumName, it.collectionType, spAlbum) &&
                it.previewUrl.isNotBlank()
        }
        val deezerCandidates = if (needDeezer) {
            runCatching {
                collectDeezerCandidates(
                    targetTitle = spTitle,
                    targetArtist = spArtist
                )
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val combinedCandidates = buildList {
            addAll(itunesCandidates)
            addAll(deezerCandidates)
            if (spAlbum.isNotBlank()) {
                add(
                    CatalogTrackCandidate(
                        source = "spotify_embed",
                        title = spTitle,
                        artist = spArtist,
                        albumName = spAlbum,
                        coverUrl = spCoverUrl,
                        previewUrl = spPreviewUrl,
                        trackCount = if (spIsAlbum == true) 10 else if (spIsAlbum == false) 1 else 0,
                        collectionType = when (spIsAlbum) {
                            true -> "album"
                            false -> "single"
                            null -> ""
                        }
                    )
                )
            }
        }

        val deduplicated = deduplicateCatalogCandidates(
            candidates = combinedCandidates,
            targetTitle = spTitle,
            targetArtist = spArtist,
            fallbackAlbum = spAlbum
        )
        val topCandidate = deduplicated.firstOrNull()

        val finalTitle = topCandidate?.title?.takeIf { it.isNotBlank() } ?: spTitle
        val finalArtist = topCandidate?.artist?.takeIf { it.isNotBlank() } ?: spArtist
        val finalAlbum = topCandidate?.albumName?.takeIf { it.isNotBlank() }
            ?: spAlbum.takeIf { it.isNotBlank() }
            ?: finalTitle
        val finalCover = topCandidate?.coverUrl?.takeIf { it.isNotBlank() }
            ?: deduplicated.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl
            ?: spCoverUrl
        val finalIsAlbum = if (topCandidate != null) {
            !isSingleOrEpRelease(topCandidate.albumName, topCandidate.title, topCandidate.trackCount, topCandidate.collectionType) &&
                !isCompilationReleaseName(topCandidate.albumName, topCandidate.collectionType, spAlbum)
        } else {
            spIsAlbum ?: (!isSingleOrEpName(finalAlbum) && !finalAlbum.equals(finalTitle, ignoreCase = true))
        }
        val bestPreviewUrl = topCandidate?.previewUrl?.takeIf { it.isNotBlank() }
            ?: deduplicated.firstOrNull { it.previewUrl.isNotBlank() }?.previewUrl
            ?: spPreviewUrl

        val normalizedAlbumKey = buildAlbumKey(
            artist = finalArtist,
            albumName = finalAlbum
        )

        val ref = SongReference(
            id = "sp_${trackId.take(28)}_${UUID.randomUUID().toString().take(6)}",
            title = finalTitle.take(160),
            artist = finalArtist.take(120),
            albumName = finalAlbum.take(160),
            albumKey = normalizedAlbumKey.take(160),
            coverUrl = finalCover.take(400),
            spotifyUrl = canonicalSpotifyUrl.take(300),
            spotifyTrackId = trackId.take(80),
            isAlbumVersion = finalIsAlbum
        )
        val audioResolution = SpotifyTrackAudioResolution(
            spotifyTrackId = trackId,
            spotifyUrl = canonicalSpotifyUrl,
            title = finalTitle.take(160),
            artist = finalArtist.take(120),
            albumName = finalAlbum.take(160),
            isAlbumVersion = finalIsAlbum,
            audioPreviewUrl = bestPreviewUrl.trim(),
            coverUrl = finalCover.take(400),
            deduplicatedCandidateCount = deduplicated.size
        )
        Result.success(ref to audioResolution)
    }

    suspend fun resolveSpotifyAlbum(rawInput: String): Result<SpotifyAlbumResolution> = withContext(Dispatchers.IO) {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please paste a Spotify album link."))
        }
        val albumId = extractOrFollowAlbumId(cleaned)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Could not find a Spotify album in that link. Paste open.spotify.com/album/...")
            )
        val canonicalAlbumUrl = "https://open.spotify.com/album/$albumId"

        var albumName = ""
        var albumArtist = ""
        var coverUrl = ""
        val parsedTracks = mutableListOf<SpotifyAlbumTrackOption>()

        // 1. Primary: Spotify album embed __NEXT_DATA__
        runCatching {
            val embedHtml = fetchUrlText("https://open.spotify.com/embed/album/$albumId")
            if (embedHtml.isNotBlank()) {
                val regex = Regex(
                    """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )
                val jsonStr = regex.find(embedHtml)?.groupValues?.getOrNull(1)
                val entity = jsonStr?.let { JSONObject(it) }
                    ?.optJSONObject("props")
                    ?.optJSONObject("pageProps")
                    ?.optJSONObject("state")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                if (entity != null) {
                    albumName = entity.optString("name").ifBlank { entity.optString("title") }.trim()
                    val artistsArr = entity.optJSONArray("artists") ?: JSONArray()
                    albumArtist = buildList {
                        for (i in 0 until artistsArr.length()) {
                            val obj = artistsArr.optJSONObject(i)
                            val name = obj?.optString("name")?.trim().orEmpty().ifBlank { artistsArr.optString(i).trim() }
                            if (name.isNotBlank()) add(name)
                        }
                    }.joinToString(", ").ifBlank { entity.optString("subtitle").trim() }
                    coverUrl = pickLargestCoverUrl(
                        entity.optJSONObject("coverArt")?.optJSONArray("sources")
                            ?: entity.optJSONObject("visualIdentity")?.optJSONArray("image")
                            ?: entity.optJSONArray("images")
                    )
                    val trackArr = entity.optJSONArray("trackList") ?: JSONArray()
                    for (i in 0 until trackArr.length()) {
                        val tObj = trackArr.optJSONObject(i) ?: continue
                        val tTitle = tObj.optString("title").ifBlank { tObj.optString("name") }.trim()
                        val uri = tObj.optString("uri").ifBlank { tObj.optString("uid") }.trim()
                        val tid = uri.substringAfterLast(":").substringAfterLast("/").trim()
                            .ifBlank { "alb_${albumId}_${i + 1}" }
                        val tSub = tObj.optString("subtitle").trim()
                        if (tTitle.isNotBlank()) {
                            parsedTracks.add(
                                SpotifyAlbumTrackOption(
                                    spotifyTrackId = tid,
                                    spotifyUrl = if (tid.startsWith("alb_")) canonicalAlbumUrl else "https://open.spotify.com/track/$tid",
                                    title = tTitle,
                                    artist = tSub.ifBlank { albumArtist },
                                    trackNumber = i + 1
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Fallback/supplement via oEmbed & album web page meta
        if (albumName.isBlank() || coverUrl.isBlank()) {
            runCatching {
                val encoded = URLEncoder.encode(canonicalAlbumUrl, "UTF-8")
                val oembedRaw = fetchUrlText("https://open.spotify.com/oembed?url=$encoded")
                if (oembedRaw.isNotBlank()) {
                    val obj = JSONObject(oembedRaw)
                    if (albumName.isBlank()) albumName = obj.optString("title").trim()
                    if (coverUrl.isBlank()) coverUrl = obj.optString("thumbnail_url").trim()
                }
            }
        }
        if (albumName.isBlank() || albumArtist.isBlank() || coverUrl.isBlank()) {
            runCatching {
                val html = fetchUrlText(canonicalAlbumUrl)
                if (html.isNotBlank()) {
                    if (albumName.isBlank()) {
                        albumName = extractMetaContent(html, "og:title")
                            .replace(Regex("""\s*-\s*Album\s+by\s+.*$""", RegexOption.IGNORE_CASE), "")
                            .trim()
                    }
                    if (albumArtist.isBlank()) {
                        albumArtist = parseArtistFromSpotifyDescription(
                            extractMetaContent(html, "og:description"),
                            ""
                        )
                    }
                    if (coverUrl.isBlank()) {
                        coverUrl = extractMetaContent(html, "og:image")
                    }
                }
            }
        }

        // 3. Fallback / supplement tracklist via iTunes & Deezer if Spotify embed list is empty or truncated on long albums
        if (albumName.isNotBlank() && (parsedTracks.isEmpty() || parsedTracks.size >= 50 || parsedTracks.size == 100)) {
            val iTunesTracks = runCatching {
                fetchAlbumTracksFromItunes(albumName, albumArtist)
            }.getOrNull().orEmpty()
            val deezerTracks = if (iTunesTracks.size <= parsedTracks.size) {
                runCatching { fetchAlbumTracksFromDeezer(albumName, albumArtist) }.getOrNull().orEmpty()
            } else {
                emptyList()
            }
            val fuller = if (iTunesTracks.size >= deezerTracks.size) iTunesTracks else deezerTracks
            if (fuller.size > parsedTracks.size) {
                val spotifyByNormTitle = parsedTracks.associateBy { normalizeForCompare(it.title) }
                parsedTracks.clear()
                fuller.forEachIndexed { idx, fallbackTrack ->
                    val existing = spotifyByNormTitle[normalizeForCompare(fallbackTrack.title)]
                    parsedTracks.add(
                        if (existing != null) existing.copy(trackNumber = idx + 1)
                        else fallbackTrack.copy(trackNumber = idx + 1)
                    )
                }
            }
        }

        if (albumName.isBlank() && parsedTracks.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Could not read album tracks from Spotify. Check your link and connection.")
            )
        }

        Result.success(
            SpotifyAlbumResolution(
                albumId = albumId,
                albumName = albumName.ifBlank { "Spotify Album" }.take(160),
                artist = albumArtist.take(120),
                coverUrl = coverUrl.take(400),
                spotifyAlbumUrl = canonicalAlbumUrl,
                tracks = parsedTracks
            )
        )
    }

    private fun extractOrFollowTrackId(input: String): String? {
        SPOTIFY_TRACK_ID_REGEX.find(input)?.groupValues?.getOrNull(1)?.let { return it }

        val shortUrl = SPOTIFY_SHORT_LINK_REGEX.find(input)?.value
        if (!shortUrl.isNullOrBlank()) {
            val resolvedUrl = resolveRedirectUrl(shortUrl)
            if (!resolvedUrl.isNullOrBlank()) {
                SPOTIFY_TRACK_ID_REGEX.find(resolvedUrl)?.groupValues?.getOrNull(1)?.let { return it }
            }
        }
        return null
    }

    private fun extractOrFollowAlbumId(input: String): String? {
        SPOTIFY_ALBUM_ID_REGEX.find(input)?.groupValues?.getOrNull(1)?.let { return it }

        val shortUrl = SPOTIFY_SHORT_LINK_REGEX.find(input)?.value
        if (!shortUrl.isNullOrBlank()) {
            val resolvedUrl = resolveRedirectUrl(shortUrl)
            if (!resolvedUrl.isNullOrBlank()) {
                SPOTIFY_ALBUM_ID_REGEX.find(resolvedUrl)?.groupValues?.getOrNull(1)?.let { return it }
            }
        }
        return null
    }

    private fun resolveRedirectUrl(urlStr: String): String? = runCatching {
        var current = urlStr
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
            }
            try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                    SPOTIFY_TRACK_ID_REGEX.find(current)?.let { return@runCatching current }
                    SPOTIFY_ALBUM_ID_REGEX.find(current)?.let { return@runCatching current }
                } else {
                    if (current == urlStr && code in 200..299) {
                        val body = runCatching {
                            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        }.getOrNull().orEmpty()
                        SPOTIFY_TRACK_ID_REGEX.find(body)?.let { match ->
                            return@runCatching "https://open.spotify.com/track/${match.groupValues[1]}"
                        }
                        SPOTIFY_ALBUM_ID_REGEX.find(body)?.let { match ->
                            return@runCatching "https://open.spotify.com/album/${match.groupValues[1]}"
                        }
                    }
                    return@runCatching current
                }
            } finally {
                conn.disconnect()
            }
        }
        current
    }.getOrNull()

    private fun fetchUrlText(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 8000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        return try {
            if (conn.responseCode !in 200..299) return ""
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private data class SpotifyParsedMeta(
        val title: String = "",
        val artist: String = "",
        val albumName: String = "",
        val coverUrl: String = "",
        val previewUrl: String = "",
        val isAlbum: Boolean? = null
    )

    private fun parseSpotifyEmbedNextData(html: String): SpotifyParsedMeta {
        val regex = Regex(
            """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val jsonStr = regex.find(html)?.groupValues?.getOrNull(1) ?: return SpotifyParsedMeta()
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return SpotifyParsedMeta()
        val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps")
        val entity = pageProps?.optJSONObject("state")?.optJSONObject("data")?.optJSONObject("entity")
            ?: pageProps?.optJSONObject("initialState")?.optJSONObject("data")?.optJSONObject("entity")
            ?: return SpotifyParsedMeta()

        val title = entity.optString("name").ifBlank { entity.optString("title") }.trim()
        val artistsArr = entity.optJSONArray("artists") ?: JSONArray()
        val artists = buildList {
            for (i in 0 until artistsArr.length()) {
                val obj = artistsArr.optJSONObject(i)
                val a = obj?.optString("name")?.trim().orEmpty()
                    .ifBlank { artistsArr.optString(i).trim() }
                if (a.isNotBlank()) add(a)
            }
        }
        val artist = artists.joinToString(", ").ifBlank { entity.optString("subtitle").trim() }
        val albumObj = entity.optJSONObject("album")
        val albumName = albumObj?.optString("name")?.trim().orEmpty()
        val albumType = albumObj?.optString("album_type")?.trim().orEmpty()
        val totalTracks = albumObj?.optInt("total_tracks", 0) ?: 0

        val coverArr = albumObj?.optJSONArray("images")
            ?: entity.optJSONObject("visualIdentity")?.optJSONArray("image")
            ?: entity.optJSONObject("coverArt")?.optJSONArray("sources")
        val coverUrl = pickLargestCoverUrl(coverArr)
        val previewUrl = entity.optJSONObject("audioPreview")?.optString("url")?.trim().orEmpty()
            .ifBlank { entity.optString("previewUrl").trim() }

        val isAlbum = when {
            albumType.equals("album", ignoreCase = true) -> true
            albumType.equals("single", ignoreCase = true) -> false
            totalTracks >= 5 -> true
            totalTracks in 1..3 -> false
            else -> null
        }
        return SpotifyParsedMeta(
            title = title,
            artist = artist,
            albumName = albumName,
            coverUrl = coverUrl,
            previewUrl = previewUrl,
            isAlbum = isAlbum
        )
    }

    private fun pickLargestCoverUrl(coverArr: JSONArray?): String {
        if (coverArr == null || coverArr.length() == 0) return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until coverArr.length()) {
            val item = coverArr.optJSONObject(i) ?: continue
            val url = item.optString("url").trim()
            if (url.isBlank()) continue
            val width = maxOf(item.optInt("maxWidth", 0), item.optInt("width", 0))
            if (bestUrl.isBlank() || width > bestWidth) {
                bestUrl = url
                bestWidth = width
            }
        }
        return bestUrl
    }

    private fun extractMetaContent(html: String, key: String): String {
        val escaped = Regex.escape(key)
        val p1 = Regex(
            """<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["'](.*?)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val p2 = Regex(
            """<meta[^>]+content=["'](.*?)["'][^>]+(?:property|name)=["']$escaped["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val raw = p1.find(html)?.groupValues?.getOrNull(1)
            ?: p2.find(html)?.groupValues?.getOrNull(1)
            ?: ""
        return decodeHtmlEntities(raw).trim()
    }

    private fun parseArtistFromSpotifyDescription(ogDesc: String, htmlTitle: String): String {
        if (ogDesc.isNotBlank()) {
            val parts = ogDesc.split("·").map { it.trim() }.filter { it.isNotEmpty() }
            val filtered = parts.filterNot { part ->
                part.equals("Song", ignoreCase = true) ||
                    part.startsWith("Listen to ", ignoreCase = true) ||
                    part.matches(Regex("\\d{4}"))
            }
            if (filtered.isNotEmpty()) {
                val candidate = filtered.first()
                    .substringAfterLast("Spotify.")
                    .trim()
                if (candidate.isNotBlank()) return candidate
            }
        }
        val byMatch = Regex("""-\s*song(?:\s+and\s+lyrics)?\s+by\s+(.+?)\s*\|\s*Spotify""", RegexOption.IGNORE_CASE)
            .find(htmlTitle)
        if (byMatch != null) {
            return decodeHtmlEntities(byMatch.groupValues[1]).trim()
        }
        return ""
    }

    private fun cleanTrackTitle(raw: String): String {
        return decodeHtmlEntities(raw)
            .replace(Regex("""\s*\|\s*Spotify$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*song(?:\s+and\s+lyrics)?\s+by\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    fun isCompilationReleaseName(
        collectionName: String,
        collectionType: String = "",
        targetAlbumName: String = ""
    ): Boolean {
        if (collectionType.equals("compilation", ignoreCase = true)) return true
        val lowerC = collectionName.trim().lowercase()
        val targetLower = targetAlbumName.trim().lowercase()
        val compilationHints = listOf(
            "greatest hits",
            "best of",
            "now that's what i call",
            "essentials",
            "complete collection",
            "anthology",
            "the ultimate",
            "definitive collection",
            "top hits",
            "chart hits",
            "various artists"
        )
        return compilationHints.any { hint -> lowerC.contains(hint) && !targetLower.contains(hint) }
    }

    fun isSingleOrEpRelease(
        collectionName: String,
        trackTitle: String,
        trackCount: Int,
        collectionType: String = ""
    ): Boolean {
        if (collectionType.equals("single", ignoreCase = true) ||
            collectionType.equals("ep", ignoreCase = true)
        ) return true
        if (isSingleOrEpName(collectionName) || trackCount in 1..3) return true
        return collectionName.trim().equals(trackTitle.trim(), ignoreCase = true) && trackCount in 0..3
    }

    private fun isDeluxeOrReissueAlbumName(collectionName: String): Boolean {
        val lower = collectionName.lowercase()
        return lower.contains("(deluxe") ||
            lower.contains("deluxe edition") ||
            lower.contains("(expanded") ||
            lower.contains("(anniversary") ||
            lower.contains("(platinum") ||
            lower.contains("(special edition")
    }

    /**
     * Ranks and deduplicates catalog candidates so canonical standard studio album releases
     * strictly outrank deluxe reissues, compilation releases, and singles/EPs, while
     * preserving playable audio preview URLs across merged duplicates.
     */
    fun deduplicateCatalogCandidates(
        candidates: List<CatalogTrackCandidate>,
        targetTitle: String,
        targetArtist: String,
        fallbackAlbum: String = ""
    ): List<CatalogTrackCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val baseTitle = stripEditionSuffix(targetTitle)
        val primaryArtist = targetArtist.split(",").firstOrNull()?.trim().orEmpty()
        val normTargetTitle = normalizeForCompare(targetTitle)
        val normBaseTitle = normalizeForCompare(baseTitle)
        val normPrimaryArtist = normalizeForCompare(primaryArtist)
        val targetLower = targetTitle.lowercase()
        val suspiciousWords = listOf("karaoke", "tribute", "originally performed", "lullaby", "in the style of")

        data class ScoredCandidate(
            val candidate: CatalogTrackCandidate,
            val score: Int,
            val isStandardAlbum: Boolean,
            val dedupKey: String
        )

        val scored = candidates.mapNotNull { item ->
            val tName = item.title.trim()
            val aName = item.artist.trim()
            val cName = item.albumName.trim()
            if (tName.isBlank() || aName.isBlank()) return@mapNotNull null

            val lowerC = cName.lowercase()
            val lowerT = tName.lowercase()
            if (suspiciousWords.any { (lowerC.contains(it) || lowerT.contains(it)) && !targetLower.contains(it) }) {
                return@mapNotNull null
            }

            val normT = normalizeForCompare(tName)
            val normTBase = normalizeForCompare(stripEditionSuffix(tName))
            val normA = normalizeForCompare(aName)

            val titleExact = normT == normTargetTitle || normTBase == normBaseTitle
            val titleClose = normBaseTitle.length >= 3 && (normT.contains(normBaseTitle) || normBaseTitle.contains(normTBase))
            if (!titleExact && !titleClose) return@mapNotNull null

            val artistMatches = normPrimaryArtist.isBlank() ||
                normA == normPrimaryArtist ||
                normA.contains(normPrimaryArtist) ||
                normPrimaryArtist.contains(normA)
            if (!artistMatches) return@mapNotNull null

            val isLiveOrRemix = item.isExplicitLiveOrRemix ||
                (lowerT.contains("live") && !targetLower.contains("live")) ||
                (lowerT.contains("remix") && !targetLower.contains("remix")) ||
                (lowerT.contains("acoustic") && !targetLower.contains("acoustic")) ||
                (lowerT.contains("instrumental") && !targetLower.contains("instrumental"))

            val isCompilation = isCompilationReleaseName(cName, item.collectionType, fallbackAlbum)
            val isSingleOrEp = isSingleOrEpRelease(cName, tName, item.trackCount, item.collectionType)
            val isStudioAlbum = !isSingleOrEp && !isCompilation &&
                (item.collectionType.equals("album", ignoreCase = true) || item.trackCount >= 4 || (item.trackCount == 0 && cName.isNotBlank()))

            var score = 0
            if (normT == normTargetTitle) score += 200 else if (normTBase == normBaseTitle) score += 160 else score += 60
            if (normPrimaryArtist.isNotBlank()) {
                score += if (normA == normPrimaryArtist) 180 else 100
            }

            when {
                isStudioAlbum && !isLiveOrRemix -> {
                    score += 1000
                    if (!isDeluxeOrReissueAlbumName(cName)) score += 60
                }
                isCompilation && !isLiveOrRemix -> score += 220
                isSingleOrEp && !isLiveOrRemix -> score += 100
            }

            if (isLiveOrRemix) score -= 400
            if (fallbackAlbum.isNotBlank() && cName.equals(fallbackAlbum, ignoreCase = true) && isStudioAlbum) {
                score += 80
            }
            if (item.trackCount >= 8) score += 30
            if (item.previewUrl.isNotBlank()) score += 25

            val normalizedAlbumForDedup = SongReference.normalizeAlbumTitle(cName)
                .ifBlank { normalizeForCompare(cName) }
            val releaseBucket = when {
                isStudioAlbum -> "album"
                isCompilation -> "comp"
                else -> "single"
            }
            val key = "${normPrimaryArtist.ifBlank { normA }}|${normTBase}|${normalizedAlbumForDedup}|$releaseBucket"
            ScoredCandidate(
                candidate = item.copy(albumName = cleanAlbumTitle(cName)),
                score = score,
                isStandardAlbum = isStudioAlbum && !isLiveOrRemix,
                dedupKey = key
            )
        }

        if (scored.isEmpty()) return emptyList()

        // Collapse duplicates sharing the same (artist, baseTitle, canonicalAlbum, releaseBucket)
        // while preserving any non-blank previewUrl / coverUrl found in merged duplicates.
        val mergedByRelease = scored
            .groupBy { it.dedupKey }
            .values
            .map { group ->
                val sortedGroup = group.sortedByDescending { it.score }
                val winner = sortedGroup.first()
                val mergedPreview = sortedGroup.firstNotNullOfOrNull { it.candidate.previewUrl.takeIf(String::isNotBlank) }.orEmpty()
                val mergedCover = sortedGroup.firstNotNullOfOrNull { it.candidate.coverUrl.takeIf(String::isNotBlank) }.orEmpty()
                winner.copy(
                    candidate = winner.candidate.copy(
                        previewUrl = winner.candidate.previewUrl.ifBlank { mergedPreview },
                        coverUrl = winner.candidate.coverUrl.ifBlank { mergedCover }
                    )
                )
            }
            .sortedByDescending { it.score }

        val bestPreviewAny = mergedByRelease.firstNotNullOfOrNull {
            it.candidate.previewUrl.takeIf(String::isNotBlank)
        }.orEmpty()
        val hasStandardAlbum = mergedByRelease.any { it.isStandardAlbum }

        val filtered = if (hasStandardAlbum) {
            mergedByRelease.filter { it.isStandardAlbum }
        } else {
            mergedByRelease
        }

        return filtered.mapIndexed { idx, entry ->
            if (idx == 0 && entry.candidate.previewUrl.isBlank() && bestPreviewAny.isNotBlank()) {
                entry.candidate.copy(previewUrl = bestPreviewAny)
            } else {
                entry.candidate
            }
        }
    }

    private fun collectItunesCandidates(
        targetTitle: String,
        targetArtist: String
    ): List<CatalogTrackCandidate> {
        val baseTitle = stripEditionSuffix(targetTitle)
        val primaryArtist = targetArtist.split(",").firstOrNull()?.trim().orEmpty()
        val queries = buildList {
            add(listOf(baseTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" "))
            if (primaryArtist.isNotBlank()) {
                add(baseTitle)
            }
        }.distinct()

        val all = mutableListOf<CatalogTrackCandidate>()
        for (queryTerm in queries) {
            val encoded = URLEncoder.encode(queryTerm, "UTF-8")
            val jsonRaw = fetchUrlText("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=35")
            if (jsonRaw.isBlank()) continue
            val root = runCatching { JSONObject(jsonRaw) }.getOrNull() ?: continue
            val results = root.optJSONArray("results") ?: continue
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val tName = item.optString("trackName").trim()
                val aName = item.optString("artistName").trim()
                val cName = item.optString("collectionName").trim()
                if (tName.isBlank() || aName.isBlank()) continue
                val trackCount = item.optInt("trackCount", 0)
                val colType = item.optString("collectionType").trim()
                val art100 = item.optString("artworkUrl100").trim()
                val previewUrl = item.optString("previewUrl").trim()
                all.add(
                    CatalogTrackCandidate(
                        source = "itunes",
                        title = tName,
                        artist = aName,
                        albumName = cleanAlbumTitle(cName),
                        coverUrl = art100.replace("100x100bb", "600x600bb"),
                        previewUrl = previewUrl,
                        trackCount = trackCount,
                        collectionType = colType
                    )
                )
            }
            if (all.isNotEmpty()) break
        }
        return all
    }

    private fun collectDeezerCandidates(
        targetTitle: String,
        targetArtist: String
    ): List<CatalogTrackCandidate> {
        val baseTitle = stripEditionSuffix(targetTitle)
        val primaryArtist = targetArtist.split(",").firstOrNull()?.trim().orEmpty()
        val query = if (primaryArtist.isNotBlank()) {
            """track:"$baseTitle" artist:"$primaryArtist""""
        } else {
            baseTitle
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val raw = fetchUrlText("https://api.deezer.com/search?q=$encoded&limit=25")
        if (raw.isBlank()) return emptyList()

        val data = runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull() ?: return emptyList()
        if (data.length() == 0) return emptyList()

        val interim = mutableListOf<Triple<Long, Int, CatalogTrackCandidate>>()
        val normTargetTitle = normalizeForCompare(targetTitle)
        val normBaseTitle = normalizeForCompare(baseTitle)
        val normPrimaryArtist = normalizeForCompare(primaryArtist)

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val tName = item.optString("title").trim()
            val aName = item.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
            val albObj = item.optJSONObject("album")
            val albId = albObj?.optLong("id", 0L) ?: 0L
            val albTitle = albObj?.optString("title")?.trim().orEmpty()
            val cover = albObj?.optString("cover_big").orEmpty()
                .ifBlank { albObj?.optString("cover_medium").orEmpty() }
            val preview = item.optString("preview").trim()
            if (tName.isBlank() || aName.isBlank()) continue

            val normT = normalizeForCompare(tName)
            val normTBase = normalizeForCompare(stripEditionSuffix(tName))
            val normA = normalizeForCompare(aName)
            val titleOk = normT == normTargetTitle || normTBase == normBaseTitle ||
                (normBaseTitle.length >= 3 && (normT.contains(normBaseTitle) || normBaseTitle.contains(normTBase)))
            val artistOk = normPrimaryArtist.isBlank() ||
                normA == normPrimaryArtist ||
                normA.contains(normPrimaryArtist) ||
                normPrimaryArtist.contains(normA)
            if (!titleOk || !artistOk) continue

            var hintScore = if (normT == normTargetTitle) 200 else 140
            if (isSingleOrEpName(albTitle) || albTitle.equals(tName, ignoreCase = true)) hintScore -= 150 else hintScore += 180
            interim.add(
                Triple(
                    albId,
                    hintScore,
                    CatalogTrackCandidate(
                        source = "deezer",
                        title = tName,
                        artist = aName,
                        albumName = albTitle,
                        coverUrl = cover,
                        previewUrl = preview
                    )
                )
            )
        }

        // Enrich top 4 candidates with album record_type and trackCount so singles vs studio albums vs compilations classify accurately
        val sortedInterim = interim.sortedByDescending { it.second }.take(6)
        return sortedInterim.mapIndexed { idx, (albId, _, cand) ->
            if (idx < 4 && albId > 0L) {
                val albJson = runCatching { fetchUrlText("https://api.deezer.com/album/$albId") }.getOrNull().orEmpty()
                val albRoot = if (albJson.isNotBlank()) runCatching { JSONObject(albJson) }.getOrNull() else null
                val recType = albRoot?.optString("record_type")?.trim().orEmpty()
                val nbTracks = albRoot?.optInt("nb_tracks", 0) ?: 0
                cand.copy(collectionType = recType, trackCount = nbTracks)
            } else {
                cand
            }
        }
    }

    private fun isSingleOrEpName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.endsWith(" - single") ||
            lower.endsWith(" - ep") ||
            lower.contains("(single)") ||
            lower.contains("[single]")
    }

    private fun cleanAlbumTitle(name: String): String = name.trim()

    private fun stripEditionSuffix(title: String): String {
        return title
            .replace(Regex("""\s*\((?:feat\.|ft\.|with)\s+[^)]+\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*(?:Single|Remastered|Radio Edit).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun normalizeForCompare(text: String): String =
        text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun fetchAlbumTracksFromItunes(albumName: String, artist: String): List<SpotifyAlbumTrackOption> {
        val term = URLEncoder.encode(listOf(albumName, artist).filter { it.isNotBlank() }.joinToString(" "), "UTF-8")
        val searchRaw = fetchUrlText("https://itunes.apple.com/search?term=$term&media=music&entity=album&limit=8")
        val results = runCatching { JSONObject(searchRaw).optJSONArray("results") }.getOrNull() ?: return emptyList()
        var bestColId = 0L
        val targetAlb = normalizeForCompare(albumName)
        val targetArt = normalizeForCompare(artist)
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val colId = item.optLong("collectionId", 0L)
            if (colId <= 0L) continue
            val colName = normalizeForCompare(item.optString("collectionName"))
            val colArt = normalizeForCompare(item.optString("artistName"))
            if (colName == targetAlb && (targetArt.isBlank() || colArt.contains(targetArt) || targetArt.contains(colArt))) {
                bestColId = colId
                break
            }
            if (bestColId == 0L && (colName.contains(targetAlb) || targetAlb.contains(colName))) {
                bestColId = colId
            }
        }
        if (bestColId <= 0L) return emptyList()
        val lookupRaw = fetchUrlText("https://itunes.apple.com/lookup?id=$bestColId&entity=song&limit=200")
        val lookupArr = runCatching { JSONObject(lookupRaw).optJSONArray("results") }.getOrNull() ?: return emptyList()
        val tracks = mutableListOf<Pair<Int, SpotifyAlbumTrackOption>>()
        for (i in 0 until lookupArr.length()) {
            val item = lookupArr.optJSONObject(i) ?: continue
            if (item.optString("wrapperType") != "track") continue
            val tName = item.optString("trackName").trim()
            if (tName.isBlank()) continue
            val tArtist = item.optString("artistName").trim().ifBlank { artist }
            val disc = item.optInt("discNumber", 1).coerceAtLeast(1)
            val num = item.optInt("trackNumber", tracks.size + 1)
            val tid = "itunes_${item.optLong("trackId", (disc * 1000 + num).toLong())}"
            tracks.add(
                disc to SpotifyAlbumTrackOption(
                    spotifyTrackId = tid,
                    spotifyUrl = item.optString("trackViewUrl").trim(),
                    title = tName,
                    artist = tArtist,
                    trackNumber = num
                )
            )
        }
        return tracks
            .sortedWith(compareBy<Pair<Int, SpotifyAlbumTrackOption>> { it.first }.thenBy { it.second.trackNumber })
            .mapIndexed { idx, pair -> pair.second.copy(trackNumber = idx + 1) }
    }

    private fun fetchAlbumTracksFromDeezer(albumName: String, artist: String): List<SpotifyAlbumTrackOption> {
        val primaryArtist = SongReference.extractPrimaryArtist(artist)
        val query = if (primaryArtist.isNotBlank()) """album:"$albumName" artist:"$primaryArtist"""" else albumName
        val raw = fetchUrlText("https://api.deezer.com/search/album?q=${URLEncoder.encode(query, "UTF-8")}&limit=5")
        val data = runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull() ?: return emptyList()
        val albId = data.optJSONObject(0)?.optLong("id", 0L) ?: 0L
        if (albId <= 0L) return emptyList()
        val albTracksRaw = fetchUrlText("https://api.deezer.com/album/$albId/tracks?limit=300")
        val trackData = runCatching {
            JSONObject(albTracksRaw).optJSONArray("data")
        }.getOrNull() ?: return emptyList()
        val tracks = mutableListOf<SpotifyAlbumTrackOption>()
        for (i in 0 until trackData.length()) {
            val item = trackData.optJSONObject(i) ?: continue
            val tName = item.optString("title").trim()
            if (tName.isBlank()) continue
            val tArtist = item.optJSONObject("artist")?.optString("name")?.trim().orEmpty().ifBlank { artist }
            tracks.add(
                SpotifyAlbumTrackOption(
                    spotifyTrackId = "dz_${item.optLong("id", (i + 1).toLong())}",
                    spotifyUrl = item.optString("link").trim(),
                    title = tName,
                    artist = tArtist,
                    trackNumber = i + 1
                )
            )
        }
        return tracks
    }

    private fun buildAlbumKey(artist: String, albumName: String): String {
        val a = SongReference.normalizeToken(SongReference.extractPrimaryArtist(artist))
        val alb = SongReference.normalizeAlbumTitle(albumName)
        return if (alb.isNotBlank() && a.isNotBlank()) "${a}__${alb}" else alb.ifBlank { a }
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
