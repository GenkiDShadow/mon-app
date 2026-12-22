package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.UserDirectoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.yamiDataStore by preferencesDataStore(name = "yami_settings")

enum class YamiAccentTheme(val id: String, val label: String) {
    CYAN("CYAN", "Nocturne"),
    OCEAN("OCEAN", "Océan"),
    FOREST("FOREST", "Forêt"),
    EMERALD("EMERALD", "Émeraude"),
    NEON("NEON", "Néon"),
    SUNSET("SUNSET", "Sunset"),
    GOLD("GOLD", "Or Royal"),
    AMETHYST("AMETHYST", "Améthyste");

    companion object {
        fun fromId(id: String?): YamiAccentTheme = when (id) {
            "OCEAN" -> OCEAN
            "FOREST" -> FOREST
            "EMERALD" -> EMERALD
            "NEON" -> NEON
            "SUNSET", "CORAL" -> SUNSET
            "GOLD" -> GOLD
            "AMETHYST" -> AMETHYST
            else -> CYAN
        }

        val userSelectable: List<YamiAccentTheme>
            get() = listOf(CYAN, OCEAN, FOREST, EMERALD, NEON, SUNSET, GOLD, AMETHYST)
    }
}

enum class ChatBackgroundStyle(val id: String, val label: String) {
    DEFAULT("DEFAULT", "Thème"),
    SLATE("SLATE", "Ardoise"),
    ABYSS("ABYSS", "Abysses"),
    PINE("PINE", "Pin sombre"),
    DUSK("DUSK", "Crépuscule"),
    BURGUNDY("BURGUNDY", "Bordeaux"),
    CARBON("CARBON", "Carbone"),
    LAVENDER("LAVENDER", "Lavande nuit");

    companion object {
        fun fromId(id: String?): ChatBackgroundStyle =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

data class YamiUserSettings(
    val accentTheme: YamiAccentTheme = YamiAccentTheme.CYAN,
    val chatBackgroundStyle: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    val callRingtoneEnabled: Boolean = true,
    val callVibrationEnabled: Boolean = true,
    val backgroundSyncEnabled: Boolean = true,
    val autoCompressMedia: Boolean = true,
    val discoverableInDirectory: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val deviceInstallId: String = "",
)

class SettingsPreferences(private val context: Context) {

    private object Keys {
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val CHAT_BACKGROUND_STYLE = stringPreferencesKey("chat_background_style")
        val CALL_RINGTONE = booleanPreferencesKey("call_ringtone")
        val CALL_VIBRATION = booleanPreferencesKey("call_vibration")
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val AUTO_COMPRESS = booleanPreferencesKey("auto_compress")
        val DISCOVERABLE = booleanPreferencesKey("discoverable_directory")
        val SHOW_ONLINE_STATUS = booleanPreferencesKey("show_online_status")
        val READ_RECEIPTS_ENABLED = booleanPreferencesKey("read_receipts_enabled")
        val DEVICE_INSTALL_ID = stringPreferencesKey("device_install_id")
        val CACHED_PROFILE_UID = stringPreferencesKey("cached_profile_uid")
        val CACHED_PROFILE_JSON = stringPreferencesKey("cached_profile_json")
    }

    val settingsFlow: Flow<YamiUserSettings> = context.yamiDataStore.data.map { prefs ->
        YamiUserSettings(
            accentTheme = YamiAccentTheme.fromId(prefs[Keys.ACCENT_THEME]),
            chatBackgroundStyle = ChatBackgroundStyle.fromId(prefs[Keys.CHAT_BACKGROUND_STYLE]),
            callRingtoneEnabled = prefs[Keys.CALL_RINGTONE] ?: true,
            callVibrationEnabled = prefs[Keys.CALL_VIBRATION] ?: true,
            backgroundSyncEnabled = prefs[Keys.BACKGROUND_SYNC_ENABLED] ?: true,
            autoCompressMedia = prefs[Keys.AUTO_COMPRESS] ?: true,
            discoverableInDirectory = prefs[Keys.DISCOVERABLE] ?: true,
            showOnlineStatus = prefs[Keys.SHOW_ONLINE_STATUS] ?: true,
            readReceiptsEnabled = prefs[Keys.READ_RECEIPTS_ENABLED] ?: true,
            deviceInstallId = prefs[Keys.DEVICE_INSTALL_ID].orEmpty(),
        )
    }

    suspend fun getCachedProfile(uid: String): UserDirectoryEntry? = runCatching {
        val prefs = context.yamiDataStore.data.first()
        if (prefs[Keys.CACHED_PROFILE_UID] != uid) return@runCatching null
        val raw = prefs[Keys.CACHED_PROFILE_JSON] ?: return@runCatching null
        val json = JSONObject(raw)
        val friendsArr = json.optJSONArray("friendUids") ?: JSONArray()
        val friends = buildList {
            for (i in 0 until friendsArr.length()) {
                val f = friendsArr.optString(i)
                if (f.isNotBlank()) add(f)
            }
        }
        UserDirectoryEntry(
            id = uid,
            uid = uid,
            displayName = json.optString("displayName", "Moi"),
            firstName = json.optString("firstName").takeIf { it.isNotBlank() },
            lastName = json.optString("lastName").takeIf { it.isNotBlank() },
            searchName = json.optString("searchName", ""),
            handle = json.optString("handle", "@yami"),
            photoUrl = json.optString("photoUrl").takeIf { it.isNotBlank() },
            photoBase64 = json.optString("photoBase64").takeIf { it.isNotBlank() },
            bio = json.optString("bio").takeIf { it.isNotBlank() },
            discoverable = json.optBoolean("discoverable", true),
            sekaiSetupCompleted = json.optBoolean("sekaiSetupCompleted", false),
            phoneVerified = json.optBoolean("phoneVerified", false),
            showOnlineStatus = json.optBoolean("showOnlineStatus", true),
            readReceiptsEnabled = json.optBoolean("readReceiptsEnabled", true),
            friendUids = friends,
        )
    }.getOrNull()

    suspend fun saveCachedProfile(entry: UserDirectoryEntry) {
        if (entry.uid.isBlank()) return
        runCatching {
            val json = JSONObject().apply {
                put("displayName", entry.displayName)
                put("firstName", entry.firstName.orEmpty())
                put("lastName", entry.lastName.orEmpty())
                put("searchName", entry.searchName)
                put("handle", entry.handle)
                put("photoUrl", entry.photoUrl.orEmpty())
                put("photoBase64", entry.photoBase64.orEmpty())
                put("bio", entry.bio.orEmpty())
                put("discoverable", entry.discoverable)
                put("sekaiSetupCompleted", entry.sekaiSetupCompleted)
                put("phoneVerified", entry.phoneVerified)
                put("showOnlineStatus", entry.showOnlineStatus)
                put("readReceiptsEnabled", entry.readReceiptsEnabled)
                put("friendUids", JSONArray(entry.friendUids))
            }
            context.yamiDataStore.edit { prefs ->
                prefs[Keys.CACHED_PROFILE_UID] = entry.uid
                prefs[Keys.CACHED_PROFILE_JSON] = json.toString()
            }
        }
    }

    suspend fun ensureDeviceInstallId(): String {
        val existing = context.yamiDataStore.data.first()[Keys.DEVICE_INSTALL_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "yami_dev_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        context.yamiDataStore.edit { prefs ->
            val current = prefs[Keys.DEVICE_INSTALL_ID]
            if (current.isNullOrBlank()) {
                prefs[Keys.DEVICE_INSTALL_ID] = generated
            }
        }
        return context.yamiDataStore.data.first()[Keys.DEVICE_INSTALL_ID] ?: generated
    }

    suspend fun setAccentTheme(theme: YamiAccentTheme) {
        context.yamiDataStore.edit { prefs ->
            prefs[Keys.ACCENT_THEME] = theme.id
        }
    }

    suspend fun setChatBackgroundStyle(style: ChatBackgroundStyle) {
        context.yamiDataStore.edit { prefs ->
            prefs[Keys.CHAT_BACKGROUND_STYLE] = style.id
        }
    }

    suspend fun setCallRingtoneEnabled(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.CALL_RINGTONE] = enabled }
    }

    suspend fun setCallVibrationEnabled(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.CALL_VIBRATION] = enabled }
    }

    suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.BACKGROUND_SYNC_ENABLED] = enabled }
    }

    suspend fun setAutoCompressMedia(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.AUTO_COMPRESS] = enabled }
    }

    suspend fun setDiscoverableInDirectory(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.DISCOVERABLE] = enabled }
    }

    suspend fun setShowOnlineStatus(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.SHOW_ONLINE_STATUS] = enabled }
    }

    suspend fun setReadReceiptsEnabled(enabled: Boolean) {
        context.yamiDataStore.edit { prefs -> prefs[Keys.READ_RECEIPTS_ENABLED] = enabled }
    }

    suspend fun estimateLocalCacheBytes(): Long = withContext(Dispatchers.IO) {
        directorySize(context.cacheDir) + directorySize(context.codeCacheDir)
    }

    suspend fun clearLocalCache(): Long = withContext(Dispatchers.IO) {
        val before = directorySize(context.cacheDir) + directorySize(context.codeCacheDir)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        context.codeCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        before
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
