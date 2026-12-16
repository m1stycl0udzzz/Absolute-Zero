package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BannerModes
import com.example.data.model.ProjectFolder
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.ui.theme.HslColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToInt

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "absolute_zero_prefs")

data class LocalThemePrefs(
    val themeMode: String = "dark",
    val fxEnabled: Boolean = true,
    val fxSpeed: Float = 1f,
    val accentMode: String = "grad",
    val accentA: HslColor = HslColor(222, 88, 38),
    val accentB: HslColor = HslColor(198, 94, 64),
    val accentAngleDeg: Int = 135
)

data class SavedAccountSession(
    val slotName: String,
    val uid: String,
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarFileName: String = "",
    val avatarData: String = "",
    val availabilityKey: String = "open",
    val preferredAvailabilityKey: String = "open",
    val wasAutoOffline: Boolean = false,
    val lastUsedEpochMs: Long = 0L,
    val isGuest: Boolean = false
) {
    fun effectiveTitle(): String =
        if (isGuest) displayName.ifBlank { "Guest Artist" }
        else displayName.ifBlank { username.ifBlank { email.substringBefore("@").ifBlank { "Artist" } } }

    companion object {
        fun encodeList(list: List<SavedAccountSession>): String {
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("slotName", item.slotName)
                        put("uid", item.uid)
                        put("email", item.email)
                        put("displayName", item.displayName)
                        put("username", item.username)
                        put("avatarFileName", item.avatarFileName)
                        put("avatarData", item.avatarData)
                        put("availabilityKey", item.availabilityKey)
                        put("preferredAvailabilityKey", item.preferredAvailabilityKey)
                        put("wasAutoOffline", item.wasAutoOffline)
                        put("lastUsedEpochMs", item.lastUsedEpochMs)
                        put("isGuest", item.isGuest)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeList(raw: String?): List<SavedAccountSession> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val slot = obj.optString("slotName", "")
                        val uid = obj.optString("uid", "")
                        if (slot.isNotBlank() && uid.isNotBlank()) {
                            val avail = obj.optString("availabilityKey", "open").ifBlank { "open" }
                            val prefAvail = obj.optString("preferredAvailabilityKey", "").ifBlank {
                                if (avail != "offline") avail else "open"
                            }
                            add(
                                SavedAccountSession(
                                    slotName = slot,
                                    uid = uid,
                                    email = obj.optString("email", ""),
                                    displayName = obj.optString("displayName", ""),
                                    username = obj.optString("username", ""),
                                    avatarFileName = obj.optString("avatarFileName", ""),
                                    avatarData = obj.optString("avatarData", ""),
                                    availabilityKey = avail,
                                    preferredAvailabilityKey = prefAvail,
                                    wasAutoOffline = obj.optBoolean("wasAutoOffline", false),
                                    lastUsedEpochMs = obj.optLong("lastUsedEpochMs", 0L),
                                    isGuest = obj.optBoolean("isGuest", false)
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun upsert(
            list: List<SavedAccountSession>,
            item: SavedAccountSession
        ): List<SavedAccountSession> {
            val filtered = list.filterNot { it.uid == item.uid || it.slotName == item.slotName }
            return (filtered + item).sortedByDescending { it.lastUsedEpochMs }
        }

        fun removeByUid(list: List<SavedAccountSession>, uid: String): List<SavedAccountSession> =
            list.filterNot { it.uid == uid }
    }
}

class LocalMediaStore(context: Context) {
    private val appContext = context.applicationContext
    private val coversDir: File = File(appContext.filesDir, "covers").apply { mkdirs() }
    private val memosDir: File = File(appContext.filesDir, "memos").apply { mkdirs() }
    private val avatarsDir: File = File(appContext.filesDir, "avatars").apply { mkdirs() }
    private val bannersDir: File = File(appContext.filesDir, "banners").apply { mkdirs() }

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val FX = booleanPreferencesKey("fx_enabled")
        val FX_SPEED = doublePreferencesKey("fx_speed")
        val ACCENT_MODE = stringPreferencesKey("accent_mode")
        val AH = intPreferencesKey("accent_ah")
        val AS = intPreferencesKey("accent_as")
        val AL = intPreferencesKey("accent_al")
        val BH = intPreferencesKey("accent_bh")
        val BS = intPreferencesKey("accent_bs")
        val BL = intPreferencesKey("accent_bl")
        val ACCENT_ANGLE = intPreferencesKey("accent_angle_deg")
        val SAVED_ACCOUNTS_JSON = stringPreferencesKey("saved_accounts_json")
        val ACTIVE_ACCOUNT_UID = stringPreferencesKey("active_account_uid")
        val CUSTOM_STRUCTURES_JSON = stringPreferencesKey("custom_lyric_structures")
    }

    private fun userThemeKey(uid: String) = stringPreferencesKey("theme_prefs_$uid")
    private fun fxV2MigratedKey(uid: String) = booleanPreferencesKey("fx_shapes_v2_migrated_$uid")
    private fun sharedSortKey(uid: String) = stringPreferencesKey("shared_sort_$uid")
    private fun sharedOrderKey(uid: String) = stringPreferencesKey("shared_order_$uid")

    suspend fun hasMigratedFxV2Once(uid: String): Boolean {
        if (uid.isBlank()) return true
        val prefs = appContext.studioDataStore.data.first()
        return prefs[fxV2MigratedKey(uid)] == true
    }

    suspend fun markFxV2Migrated(uid: String) {
        if (uid.isBlank()) return
        appContext.studioDataStore.edit { prefs ->
            prefs[fxV2MigratedKey(uid)] = true
        }
    }

    fun sharedSortForUid(uid: String): Flow<String> = appContext.studioDataStore.data.map { prefs ->
        if (uid.isBlank()) "modified" else prefs[sharedSortKey(uid)] ?: "modified"
    }

    suspend fun saveSharedSort(uid: String, modeKey: String) {
        if (uid.isBlank()) return
        appContext.studioDataStore.edit { prefs ->
            prefs[sharedSortKey(uid)] = modeKey
        }
    }

    fun sharedOrderForUid(uid: String): Flow<List<String>> = appContext.studioDataStore.data.map { prefs ->
        if (uid.isBlank()) emptyList() else decodeStringList(prefs[sharedOrderKey(uid)])
    }

    suspend fun saveSharedOrder(uid: String, orderedKeys: List<String>) {
        if (uid.isBlank()) return
        appContext.studioDataStore.edit { prefs ->
            prefs[sharedOrderKey(uid)] = encodeStringList(orderedKeys.distinct())
        }
    }

    private fun extractGlobalThemePrefs(prefs: Preferences): LocalThemePrefs = LocalThemePrefs(
        themeMode = prefs[Keys.THEME] ?: "dark",
        fxEnabled = prefs[Keys.FX] ?: true,
        fxSpeed = (prefs[Keys.FX_SPEED] ?: 1.0).toFloat().coerceIn(0.25f, 3.0f),
        accentMode = prefs[Keys.ACCENT_MODE] ?: "grad",
        accentA = HslColor(
            h = prefs[Keys.AH] ?: 222,
            s = prefs[Keys.AS] ?: 88,
            l = prefs[Keys.AL] ?: 38
        ),
        accentB = HslColor(
            h = prefs[Keys.BH] ?: 198,
            s = prefs[Keys.BS] ?: 94,
            l = prefs[Keys.BL] ?: 64
        ),
        accentAngleDeg = (prefs[Keys.ACCENT_ANGLE] ?: 135).coerceIn(0, 360)
    )

    val themePrefs: Flow<LocalThemePrefs> = appContext.studioDataStore.data.map { prefs ->
        extractGlobalThemePrefs(prefs)
    }

    fun themePrefsForUid(uid: String): Flow<LocalThemePrefs> = appContext.studioDataStore.data.map { prefs ->
        val raw = if (uid.isNotBlank()) prefs[userThemeKey(uid)] else null
        if (!raw.isNullOrBlank()) {
            decodeThemePrefsJson(raw) ?: extractGlobalThemePrefs(prefs)
        } else {
            extractGlobalThemePrefs(prefs)
        }
    }

    suspend fun saveThemePrefs(settings: UserSettings) {
        appContext.studioDataStore.edit { prefs ->
            prefs[Keys.THEME] = settings.theme
            prefs[Keys.FX] = settings.fxEnabled
            prefs[Keys.FX_SPEED] = settings.clampedFxSpeed().toDouble()
            prefs[Keys.ACCENT_MODE] = settings.accentMode
            prefs[Keys.AH] = settings.accentAH.toInt()
            prefs[Keys.AS] = settings.accentAS.toInt()
            prefs[Keys.AL] = settings.accentAL.toInt()
            prefs[Keys.BH] = settings.accentBH.toInt()
            prefs[Keys.BS] = settings.accentBS.toInt()
            prefs[Keys.BL] = settings.accentBL.toInt()
            prefs[Keys.ACCENT_ANGLE] = settings.accentAngleDeg.toInt().coerceIn(0, 360)
            if (settings.userId.isNotBlank()) {
                prefs[userThemeKey(settings.userId)] = encodeThemePrefsJson(settings)
            }
        }
    }

    private fun encodeThemePrefsJson(settings: UserSettings): String = JSONObject().apply {
        put("theme", settings.theme)
        put("fx", settings.fxEnabled)
        put("fxSpeed", settings.clampedFxSpeed().toDouble())
        put("accentMode", settings.accentMode)
        put("ah", settings.accentAH.toInt())
        put("as", settings.accentAS.toInt())
        put("al", settings.accentAL.toInt())
        put("bh", settings.accentBH.toInt())
        put("bs", settings.accentBS.toInt())
        put("bl", settings.accentBL.toInt())
        put("angle", settings.accentAngleDeg.toInt().coerceIn(0, 360))
    }.toString()

    private fun decodeThemePrefsJson(raw: String): LocalThemePrefs? = runCatching {
        val obj = JSONObject(raw)
        LocalThemePrefs(
            themeMode = obj.optString("theme", "dark"),
            fxEnabled = obj.optBoolean("fx", true),
            fxSpeed = obj.optDouble("fxSpeed", 1.0).toFloat().let { if (it.isNaN()) 1f else it.coerceIn(0.25f, 3.0f) },
            accentMode = obj.optString("accentMode", "grad"),
            accentA = HslColor(
                h = obj.optInt("ah", 222).coerceIn(0, 360),
                s = obj.optInt("as", 88).coerceIn(0, 100),
                l = obj.optInt("al", 38).coerceIn(25, 80)
            ),
            accentB = HslColor(
                h = obj.optInt("bh", 198).coerceIn(0, 360),
                s = obj.optInt("bs", 94).coerceIn(0, 100),
                l = obj.optInt("bl", 64).coerceIn(25, 80)
            ),
            accentAngleDeg = obj.optInt("angle", 135).coerceIn(0, 360)
        )
    }.getOrNull()

    suspend fun readSavedAccountsOnce(): List<SavedAccountSession> {
        val prefs = appContext.studioDataStore.data.first()
        return SavedAccountSession.decodeList(prefs[Keys.SAVED_ACCOUNTS_JSON])
    }

    suspend fun readActiveAccountUidOnce(): String? {
        val prefs = appContext.studioDataStore.data.first()
        return prefs[Keys.ACTIVE_ACCOUNT_UID]?.takeIf { it.isNotBlank() }
    }

    suspend fun saveAccountSessions(
        sessions: List<SavedAccountSession>,
        activeUid: String?
    ) {
        appContext.studioDataStore.edit { prefs ->
            prefs[Keys.SAVED_ACCOUNTS_JSON] = SavedAccountSession.encodeList(sessions)
            if (activeUid.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_ACCOUNT_UID)
            } else {
                prefs[Keys.ACTIVE_ACCOUNT_UID] = activeUid
            }
        }
    }

    val customStructures: Flow<List<String>> = appContext.studioDataStore.data.map { prefs ->
        decodeStringList(prefs[Keys.CUSTOM_STRUCTURES_JSON])
    }

    suspend fun addCustomStructure(name: String): Boolean {
        val cleaned = name.trim().replace("[", "").replace("]", "").take(32)
        if (cleaned.isEmpty()) return false
        var added = false
        appContext.studioDataStore.edit { prefs ->
            val existing = decodeStringList(prefs[Keys.CUSTOM_STRUCTURES_JSON]).toMutableList()
            if (existing.none { it.equals(cleaned, ignoreCase = true) }) {
                existing.add(cleaned)
                prefs[Keys.CUSTOM_STRUCTURES_JSON] = encodeStringList(existing)
                added = true
            }
        }
        return added
    }

    suspend fun removeCustomStructure(name: String) {
        appContext.studioDataStore.edit { prefs ->
            val updated = decodeStringList(prefs[Keys.CUSTOM_STRUCTURES_JSON])
                .filterNot { it.equals(name, ignoreCase = true) }
            prefs[Keys.CUSTOM_STRUCTURES_JSON] = encodeStringList(updated)
        }
    }

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isGifUri(uri: Uri): Boolean {
        val mime = appContext.contentResolver.getType(uri)
        if (mime != null && mime.equals("image/gif", ignoreCase = true)) return true
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(6)
                val read = stream.read(header)
                if (read == 6) {
                    val sig = String(header, Charsets.US_ASCII)
                    sig == "GIF87a" || sig == "GIF89a"
                } else {
                    false
                }
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun saveCroppedCover(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val fileName = "cover_${UUID.randomUUID()}.jpg"
        val file = File(coversDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }
        fileName
    }

    fun getCoverFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(coversDir, fileName)
        return if (file.exists()) file else null
    }

    fun deleteCoverFile(fileName: String) {
        if (fileName.isBlank()) return
        runCatching { File(coversDir, fileName).delete() }
    }

    suspend fun saveAvatarBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val fileName = "avatar_${UUID.randomUUID()}.jpg"
        val file = File(avatarsDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        fileName
    }

    suspend fun saveAvatarGif(uri: Uri): String = withContext(Dispatchers.IO) {
        val fileName = "avatar_${UUID.randomUUID()}.gif"
        copyUriToFile(uri, File(avatarsDir, fileName))
        fileName
    }

    fun getAvatarFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(avatarsDir, fileName)
        return if (file.exists()) file else null
    }

    fun deleteAvatarFile(fileName: String) {
        if (fileName.isBlank()) return
        runCatching { File(avatarsDir, fileName).delete() }
    }

    suspend fun saveBannerBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val fileName = "banner_${UUID.randomUUID()}.jpg"
        val file = File(bannersDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        fileName
    }

    suspend fun saveBannerGif(uri: Uri): String = withContext(Dispatchers.IO) {
        val fileName = "banner_${UUID.randomUUID()}.gif"
        copyUriToFile(uri, File(bannersDir, fileName))
        fileName
    }

    fun getBannerFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(bannersDir, fileName)
        return if (file.exists()) file else null
    }

    fun deleteBannerFile(fileName: String) {
        if (fileName.isBlank()) return
        runCatching { File(bannersDir, fileName).delete() }
    }

    suspend fun encodeCoverThumbnailData(fileName: String): String = withContext(Dispatchers.IO) {
        val file = getCoverFile(fileName) ?: return@withContext ""
        encodeFileThumbnailBase64(file = file, maxWidth = 384, maxHeight = 384, initialQuality = 82, maxBase64Chars = MAX_CLOUD_BASE64_CHARS)
    }

    suspend fun encodeAvatarThumbnailData(fileName: String): String = withContext(Dispatchers.IO) {
        val file = getAvatarFile(fileName) ?: return@withContext ""
        encodeFileThumbnailBase64(file = file, maxWidth = 256, maxHeight = 256, initialQuality = 82, maxBase64Chars = MAX_CLOUD_BASE64_CHARS)
    }

    suspend fun encodeBannerThumbnailData(fileName: String): String = withContext(Dispatchers.IO) {
        val file = getBannerFile(fileName) ?: return@withContext ""
        encodeFileThumbnailBase64(file = file, maxWidth = 640, maxHeight = 256, initialQuality = 80, maxBase64Chars = MAX_CLOUD_BASE64_CHARS)
    }

    suspend fun encodeGroupIconBitmapToData(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        encodeBitmapThumbnailBase64(
            source = bitmap,
            maxWidth = 256,
            maxHeight = 256,
            initialQuality = 84,
            maxBase64Chars = MAX_CLOUD_BASE64_CHARS
        )
    }

    suspend fun restoreCoverFileIfMissing(fileName: String, coverData: String): File? = withContext(Dispatchers.IO) {
        restoreMediaFileIfMissing(coversDir, fileName, coverData)
    }

    suspend fun restoreAvatarFileIfMissing(fileName: String, avatarData: String): File? = withContext(Dispatchers.IO) {
        restoreMediaFileIfMissing(avatarsDir, fileName, avatarData)
    }

    suspend fun restoreBannerFileIfMissing(fileName: String, bannerData: String): File? = withContext(Dispatchers.IO) {
        restoreMediaFileIfMissing(bannersDir, fileName, bannerData)
    }

    suspend fun hydrateSnapshotMedia(
        settings: UserSettings,
        folders: List<ProjectFolder>,
        tracks: List<TrackItem>
    ) = withContext(Dispatchers.IO) {
        if (settings.avatarFileName.isNotBlank() && settings.avatarData.isNotBlank()) {
            restoreMediaFileIfMissing(avatarsDir, settings.avatarFileName, settings.avatarData)
        }
        if (settings.bannerMode == BannerModes.MEDIA && settings.bannerFileName.isNotBlank() && settings.bannerData.isNotBlank()) {
            restoreMediaFileIfMissing(bannersDir, settings.bannerFileName, settings.bannerData)
        }
        folders.forEach { folder ->
            if (folder.coverFileName.isNotBlank() && folder.coverData.isNotBlank()) {
                restoreMediaFileIfMissing(coversDir, folder.coverFileName, folder.coverData)
            }
        }
        tracks.forEach { track ->
            if (track.coverFileName.isNotBlank() && track.coverData.isNotBlank()) {
                restoreMediaFileIfMissing(coversDir, track.coverFileName, track.coverData)
            }
        }
    }

    private fun restoreMediaFileIfMissing(dir: File, fileName: String, rawBase64: String): File? {
        val safeName = sanitizeLocalFileName(fileName) ?: return null
        val target = File(dir, safeName)
        if (target.exists() && target.length() > 0L) return target
        val bytes = decodeBase64Bytes(rawBase64) ?: return null
        if (bytes.isEmpty()) return null
        return runCatching {
            val tmp = File(dir, "$safeName.tmp")
            FileOutputStream(tmp).use { it.write(bytes) }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                FileOutputStream(target).use { it.write(bytes) }
                tmp.delete()
            }
            target.takeIf { it.exists() && it.length() > 0L }
        }.getOrNull()
    }

    private fun sanitizeLocalFileName(fileName: String): String? {
        val trimmed = fileName.trim()
        if (trimmed.isEmpty() || trimmed.length > 200) return null
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..")) return null
        return trimmed
    }

    private fun isGifFile(file: File): Boolean {
        if (file.name.endsWith(".gif", ignoreCase = true)) return true
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(6)
                if (stream.read(header) == 6) {
                    val sig = String(header, Charsets.US_ASCII)
                    sig == "GIF87a" || sig == "GIF89a"
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    private fun encodeFileThumbnailBase64(
        file: File,
        maxWidth: Int,
        maxHeight: Int,
        initialQuality: Int,
        maxBase64Chars: Int
    ): String {
        val maxRawBytes = (maxBase64Chars * 3) / 4
        if (isGifFile(file)) {
            val gifEncoded = runCatching {
                if (file.length() in 1L..maxRawBytes.toLong()) {
                    val rawBytes = file.readBytes()
                    Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                } else {
                    ""
                }
            }.getOrDefault("")
            if (gifEncoded.isNotEmpty() && gifEncoded.length <= maxBase64Chars) {
                return gifEncoded
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ""

        var sample = 1
        while ((bounds.outWidth / (sample * 2)) >= maxWidth && (bounds.outHeight / (sample * 2)) >= maxHeight) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return ""

        return try {
            encodeBitmapThumbnailBase64(
                source = decoded,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                initialQuality = initialQuality,
                maxBase64Chars = maxBase64Chars
            )
        } finally {
            decoded.recycle()
        }
    }

    private fun encodeBitmapThumbnailBase64(
        source: Bitmap,
        maxWidth: Int,
        maxHeight: Int,
        initialQuality: Int,
        maxBase64Chars: Int
    ): String {
        val initialScale = min(maxWidth.toFloat() / source.width.toFloat(), maxHeight.toFloat() / source.height.toFloat())
            .coerceAtMost(1f)
        var targetW = (source.width * initialScale).roundToInt().coerceAtLeast(1)
        var targetH = (source.height * initialScale).roundToInt().coerceAtLeast(1)
        val baos = ByteArrayOutputStream()

        var bestCandidate = ""
        for (pass in 0..7) {
            val scaled = if (targetW != source.width || targetH != source.height) {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }
            try {
                var quality = initialQuality
                while (quality >= 26) {
                    baos.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    bestCandidate = encoded
                    if (encoded.length <= maxBase64Chars) {
                        return encoded
                    }
                    quality -= 14
                }
            } finally {
                if (scaled !== source) scaled.recycle()
            }
            if (targetW <= 32 && targetH <= 32) break
            targetW = (targetW * 0.72f).roundToInt().coerceAtLeast(32)
            targetH = (targetH * 0.72f).roundToInt().coerceAtLeast(32)
        }
        return if (bestCandidate.length <= maxBase64Chars) bestCandidate else ""
    }

    companion object {
        const val MAX_CLOUD_BASE64_CHARS = 220_000

        fun stripDataUriPrefix(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.startsWith("data:", ignoreCase = true)) {
                val commaIdx = trimmed.indexOf(',')
                if (commaIdx in 0 until trimmed.length - 1) {
                    return trimmed.substring(commaIdx + 1)
                }
            }
            return trimmed
        }

        fun decodeBase64Bytes(raw: String): ByteArray? {
            val cleaned = stripDataUriPrefix(raw)
            if (cleaned.isEmpty()) return null
            return runCatching { Base64.decode(cleaned, Base64.DEFAULT) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        }
    }

    fun createMemoOutputFile(): Pair<String, File> {
        val fileName = "memo_${UUID.randomUUID()}.m4a"
        return fileName to File(memosDir, fileName)
    }

    fun getMemoFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(memosDir, fileName)
        return if (file.exists()) file else null
    }

    suspend fun encodeMemoFileToData(fileName: String): String = withContext(Dispatchers.IO) {
        if (fileName.isBlank()) return@withContext ""
        val file = File(memosDir, fileName)
        if (!file.exists() || file.length() <= 0L) return@withContext ""
        if (file.length() > 515_000L) return@withContext ""
        runCatching {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length <= 700_000) encoded else ""
        }.getOrDefault("")
    }

    suspend fun resolvePlayableMemoFile(
        memoId: String,
        audioFileName: String,
        audioData: String
    ): File? = withContext(Dispatchers.IO) {
        getMemoFile(audioFileName)?.let { return@withContext it }
        val bytes = decodeBase64Bytes(audioData) ?: return@withContext null
        val safeKey = memoId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { UUID.randomUUID().toString() }
        val target = if (audioFileName.isNotBlank() && !audioFileName.contains("/")) {
            File(memosDir, audioFileName)
        } else {
            File(memosDir, "cached_$safeKey.m4a")
        }
        if (target.exists() && target.length() > 0L) return@withContext target
        runCatching {
            memosDir.mkdirs()
            FileOutputStream(target).use { out -> out.write(bytes) }
            target
        }.getOrNull()
    }

    fun deleteMemoFile(fileName: String) {
        if (fileName.isBlank()) return
        runCatching { File(memosDir, fileName).delete() }
    }

    suspend fun copyAudioFileIntoMemos(source: File, targetFileName: String = ""): Pair<String, File> =
        withContext(Dispatchers.IO) {
            memosDir.mkdirs()
            val safeTargetName = sanitizeLocalFileName(targetFileName)?.takeIf {
                it.endsWith(".m4a", ignoreCase = true) || it.endsWith(".mp3", ignoreCase = true) || it.endsWith(".aac", ignoreCase = true)
            } ?: "memo_${UUID.randomUUID()}.m4a"
            val dest = File(memosDir, safeTargetName)
            if (source.absolutePath != dest.absolutePath) {
                val tmp = File(memosDir, "$safeTargetName.tmp")
                source.inputStream().use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    source.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
            safeTargetName to dest
        }

    suspend fun writeBase64AudioToMemos(audioData: String, preferredName: String): String =
        withContext(Dispatchers.IO) {
            val bytes = decodeBase64Bytes(audioData) ?: return@withContext ""
            memosDir.mkdirs()
            val safe = sanitizeLocalFileName(preferredName) ?: "memo_${UUID.randomUUID()}.m4a"
            val dest = File(memosDir, safe)
            runCatching {
                FileOutputStream(dest).use { it.write(bytes) }
                safe
            }.getOrDefault("")
        }

    suspend fun importAudioUriToMemo(uri: Uri): Result<com.example.audio.ImportedMemoAudio> =
        com.example.audio.Mp3AudioConverter.importUriToMemo(appContext, uri, memosDir)

    suspend fun importAudioUrlToMemo(urlStr: String): Result<com.example.audio.ImportedMemoAudio> =
        com.example.audio.Mp3AudioConverter.importAudioUrlToMemo(urlStr, memosDir)

    suspend fun exportMemoFileToMp3(file: File, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = appContext.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("Could not open destination MP3 file.")
            out.use { stream ->
                com.example.audio.Mp3AudioConverter.exportFileAsMp3(file, stream).getOrThrow()
            }
        }
    }

    data class AudioPreviewPayload(
        val data: String,
        val fileName: String,
        val durationMs: Long
    )

    suspend fun prepareAudioPreviewFromMemo(memo: com.example.data.model.VoiceMemoItem): Result<AudioPreviewPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeDuration = memo.durationMs.coerceAtLeast(0L)
                require(safeDuration <= 180_000L) {
                    "Audio preview snippet must be 3 minutes or shorter."
                }
                val encoded = memo.audioData.takeIf { it.isNotBlank() && it.length <= 700_000 }
                    ?: encodeMemoFileToData(memo.audioFileName)
                require(encoded.isNotBlank() && encoded.length <= 700_000) {
                    "Selected memo is too large for Showcase audio preview (max ~2.5 min)."
                }
                AudioPreviewPayload(
                    data = encoded,
                    fileName = memo.audioFileName.ifBlank { "preview_${memo.id}.m4a" }.take(200),
                    durationMs = safeDuration.coerceIn(0L, 180_000L)
                )
            }
        }

    suspend fun prepareAudioPreviewFromUri(uri: Uri): Result<AudioPreviewPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val imported = com.example.audio.Mp3AudioConverter.importUriToMemo(appContext, uri, memosDir).getOrThrow()
                try {
                    require(imported.durationMs in 1L..180_000L) {
                        "Audio preview must be between 1 second and 3 minutes."
                    }
                    val encoded = encodeMemoFileToData(imported.fileName)
                    require(encoded.isNotBlank() && encoded.length <= 700_000) {
                        "Imported audio exceeds the Showcase preview cap (max ~2.5 min)."
                    }
                    AudioPreviewPayload(
                        data = encoded,
                        fileName = imported.fileName,
                        durationMs = imported.durationMs.coerceIn(0L, 180_000L)
                    )
                } finally {
                    deleteMemoFile(imported.fileName)
                }
            }
        }

    private fun copyUriToFile(uri: Uri, target: File) {
        val maxBytes = 15L * 1024L * 1024L
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        target.delete()
                        throw IllegalArgumentException("GIF file is larger than 15 MB.")
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IllegalStateException("Could not read selected image.")
    }
}
