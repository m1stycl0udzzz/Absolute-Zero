package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun readStringFromContext() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Absolute Zero", appName)
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.isNotBlank())
    }

    @Test
    fun savedAccountSession_jsonRoundTrip() {
        val original = listOf(
            com.example.data.local.SavedAccountSession(
                slotName = "[DEFAULT]",
                uid = "uid_1",
                email = "one@gmail.com",
                displayName = "Artist One",
                username = "artist_one",
                avatarFileName = "avatar_1.jpg",
                availabilityKey = "studio",
                lastUsedEpochMs = 123456L
            ),
            com.example.data.local.SavedAccountSession(
                slotName = "studio_slot_1",
                uid = "uid_2",
                email = "two@gmail.com",
                displayName = "Artist Two",
                username = "artist_two",
                lastUsedEpochMs = 234567L
            )
        )
        val encoded = com.example.data.local.SavedAccountSession.encodeList(original)
        val decoded = com.example.data.local.SavedAccountSession.decodeList(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun localMediaStore_encodesComplexImagesAndRestoresAfterUninstallWipe() = kotlinx.coroutines.test.runTest {
        val store = com.example.data.local.LocalMediaStore(context)
        val bmp = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(512 * 512)
        for (i in pixels.indices) {
            val r = (i * 73) and 0xFF
            val g = (i * 151) and 0xFF
            val b = (i * 197) and 0xFF
            pixels[i] = android.graphics.Color.rgb(r, g, b)
        }
        bmp.setPixels(pixels, 0, 512, 0, 0, 512, 512)

        val coverFileName = store.saveCroppedCover(bmp)
        val avatarFileName = store.saveAvatarBitmap(bmp)
        val bannerFileName = store.saveBannerBitmap(bmp)
        bmp.recycle()

        val coverData = store.encodeCoverThumbnailData(coverFileName)
        val avatarData = store.encodeAvatarThumbnailData(avatarFileName)
        val bannerData = store.encodeBannerThumbnailData(bannerFileName)

        assertTrue(coverData.isNotBlank())
        assertTrue(avatarData.isNotBlank())
        assertTrue(bannerData.isNotBlank())
        assertTrue(coverData.length <= com.example.data.local.LocalMediaStore.MAX_CLOUD_BASE64_CHARS)
        assertTrue(avatarData.length <= com.example.data.local.LocalMediaStore.MAX_CLOUD_BASE64_CHARS)
        assertTrue(bannerData.length <= com.example.data.local.LocalMediaStore.MAX_CLOUD_BASE64_CHARS)

        // Simulate uninstall/reinstall wiping local app storage
        store.deleteCoverFile(coverFileName)
        store.deleteAvatarFile(avatarFileName)
        store.deleteBannerFile(bannerFileName)
        assertEquals(null, store.getCoverFile(coverFileName))
        assertEquals(null, store.getAvatarFile(avatarFileName))
        assertEquals(null, store.getBannerFile(bannerFileName))

        // Hydrate back from Firestore snapshot fields
        store.hydrateSnapshotMedia(
            settings = com.example.data.model.UserSettings(
                userId = "u1",
                avatarFileName = avatarFileName,
                avatarData = avatarData,
                bannerMode = com.example.data.model.BannerModes.MEDIA,
                bannerFileName = bannerFileName,
                bannerData = bannerData
            ),
            folders = listOf(
                com.example.data.model.ProjectFolder(
                    id = "f1",
                    userId = "u1",
                    coverFileName = coverFileName,
                    coverData = coverData
                )
            ),
            tracks = emptyList()
        )

        val restoredCover = store.getCoverFile(coverFileName)
        val restoredAvatar = store.getAvatarFile(avatarFileName)
        val restoredBanner = store.getBannerFile(bannerFileName)
        assertTrue(restoredCover != null && restoredCover.exists() && restoredCover.length() > 0L)
        assertTrue(restoredAvatar != null && restoredAvatar.exists() && restoredAvatar.length() > 0L)
        assertTrue(restoredBanner != null && restoredBanner.exists() && restoredBanner.length() > 0L)

        // Verify data URI stripping helper
        val decodedUri = com.example.data.local.LocalMediaStore.decodeBase64Bytes("data:image/jpeg;base64,$coverData")
        assertTrue(decodedUri != null && decodedUri.isNotEmpty())
    }

    @Test
    fun dictionaryService_parsesApiJsonResponse() {
        val sampleJson = """
            [
              {
                "word": "silver",
                "phonetic": "/ˈsɪlvər/",
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "A precious shiny greyish-white metal.",
                        "example": "Rings crafted from pure silver.",
                        "synonyms": ["argent"]
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()
        val parsed = com.example.data.dictionary.DictionaryService.parseApiJson("silver", sampleJson)
        assertEquals("silver", parsed.word)
        assertEquals("/ˈsɪlvər/", parsed.phonetic)
        assertEquals(1, parsed.meanings.size)
        assertEquals("Noun", parsed.meanings[0].partOfSpeech)
        assertEquals("A precious shiny greyish-white metal.", parsed.meanings[0].definitions[0].definition)
        assertEquals(listOf("argent"), parsed.meanings[0].definitions[0].synonyms)
    }

    @Test
    fun rhymeService_parsesRhymeZoneJsonResponse() {
        val sampleJson = """
            [
              {"word":"twilight","score":1800,"numSyllables":2,"tags":["f:14.2","pron:T W AY L AY T"]},
              {"word":"satellite","score":1200,"numSyllables":3,"tags":["f:9.5"]},
              {"word":"kryptonite","score":900,"numSyllables":3,"tags":["f:2.1"]}
            ]
        """.trimIndent()
        val parsed = com.example.data.dictionary.RhymeService.parseRhymeZoneJson(sampleJson)
        assertEquals(3, parsed.size)
        assertEquals("twilight", parsed[0].word)
        assertEquals(2, parsed[0].syllables)
        assertEquals(1800, parsed[0].score)
    }
}
