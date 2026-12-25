package com.ddl.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.QuietHoursConfig
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.data.model.WebDavConfig
import com.ddl.app.data.model.WidgetStyleConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ddl_prefs")

data class AppSettingsState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val aiProfiles: List<AiProviderProfile> = emptyList(),
    val aiPersona: AiPersona = AiPersona.ADVISOR,
    val dailyAnalysisEnabled: Boolean = true,
    val dailyAnalysisHour: Int = 8,
    val dailyAnalysisMinute: Int = 30,
    val autoAnalyzeOnChange: Boolean = true,
    val autoAnalyzeDebounceSec: Int = 8,
    val quietHours: QuietHoursConfig = QuietHoursConfig(),
    val biometricLockEnabled: Boolean = false,
    val webDavConfig: WebDavConfig = WebDavConfig(),
    val pinnedOngoingEnabled: Boolean = true,
    val aiInflightAtMillis: Long = 0L,
    val widgetStyles: Map<Int, WidgetStyleConfig> = emptyMap()
) {
    val activeAiProfile: AiProviderProfile?
        get() = aiProfiles.firstOrNull { it.isActive } ?: aiProfiles.firstOrNull()
}

class AppPreferences(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val AI_PROFILES = stringPreferencesKey("ai_profiles_json")
        val AI_PERSONA = stringPreferencesKey("ai_persona")
        val DAILY_ENABLED = booleanPreferencesKey("daily_ai_enabled")
        val DAILY_HOUR = intPreferencesKey("daily_ai_hour")
        val DAILY_MINUTE = intPreferencesKey("daily_ai_minute")
        val AUTO_ON_CHANGE = booleanPreferencesKey("auto_ai_on_change")
        val AUTO_DEBOUNCE = intPreferencesKey("auto_ai_debounce_sec")
        val QUIET_HOURS = stringPreferencesKey("quiet_hours_json")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val WEBDAV = stringPreferencesKey("webdav_json")
        val PINNED_ONGOING = booleanPreferencesKey("pinned_ongoing_enabled")
        val AI_INFLIGHT = longPreferencesKey("ai_inflight_ts")
        val WIDGET_STYLES = stringPreferencesKey("widget_styles_json")
    }

    val settingsFlow: Flow<AppSettingsState> = context.dataStore.data.map { prefs ->
        val profiles = prefs[Keys.AI_PROFILES]?.let { raw ->
            runCatching { json.decodeFromString<List<AiProviderProfile>>(raw) }.getOrNull()
        } ?: emptyList()

        val quiet = prefs[Keys.QUIET_HOURS]?.let { raw ->
            runCatching { json.decodeFromString<QuietHoursConfig>(raw) }.getOrNull()
        } ?: QuietHoursConfig()

        val webDav = prefs[Keys.WEBDAV]?.let { raw ->
            runCatching { json.decodeFromString<WebDavConfig>(raw) }.getOrNull()
        } ?: WebDavConfig()

        val widgetMap = prefs[Keys.WIDGET_STYLES]?.let { raw ->
            runCatching {
                json.decodeFromString<List<WidgetStyleConfig>>(raw).associateBy { it.widgetId }
            }.getOrNull()
        } ?: emptyMap()

        AppSettingsState(
            themePreference = prefs[Keys.THEME]?.let {
                runCatching { ThemePreference.valueOf(it) }.getOrNull()
            } ?: ThemePreference.SYSTEM,
            aiProfiles = profiles,
            aiPersona = prefs[Keys.AI_PERSONA]?.let {
                runCatching { AiPersona.valueOf(it) }.getOrNull()
            } ?: AiPersona.ADVISOR,
            dailyAnalysisEnabled = prefs[Keys.DAILY_ENABLED] ?: true,
            dailyAnalysisHour = prefs[Keys.DAILY_HOUR] ?: 8,
            dailyAnalysisMinute = prefs[Keys.DAILY_MINUTE] ?: 30,
            autoAnalyzeOnChange = prefs[Keys.AUTO_ON_CHANGE] ?: true,
            autoAnalyzeDebounceSec = prefs[Keys.AUTO_DEBOUNCE] ?: 8,
            quietHours = quiet,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            webDavConfig = webDav,
            pinnedOngoingEnabled = prefs[Keys.PINNED_ONGOING] ?: true,
            aiInflightAtMillis = prefs[Keys.AI_INFLIGHT] ?: 0L,
            widgetStyles = widgetMap
        )
    }

    suspend fun getSettingsOnce(): AppSettingsState = settingsFlow.first()

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun saveAiProfiles(profiles: List<AiProviderProfile>) {
        context.dataStore.edit { it[Keys.AI_PROFILES] = json.encodeToString(profiles) }
    }

    suspend fun setAiPersona(persona: AiPersona) {
        context.dataStore.edit { it[Keys.AI_PERSONA] = persona.name }
    }

    suspend fun setDailyAnalysis(enabled: Boolean, hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.DAILY_ENABLED] = enabled
            it[Keys.DAILY_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DAILY_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setAutoAnalyzeOnChange(enabled: Boolean, debounceSec: Int = 8) {
        context.dataStore.edit {
            it[Keys.AUTO_ON_CHANGE] = enabled
            it[Keys.AUTO_DEBOUNCE] = debounceSec.coerceIn(3, 60)
        }
    }

    suspend fun setQuietHours(config: QuietHoursConfig) {
        context.dataStore.edit { it[Keys.QUIET_HOURS] = json.encodeToString(config) }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setWebDavConfig(config: WebDavConfig) {
        context.dataStore.edit { it[Keys.WEBDAV] = json.encodeToString(config) }
    }

    suspend fun setPinnedOngoingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PINNED_ONGOING] = enabled }
    }

    suspend fun setAiInflight(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.AI_INFLIGHT] = timestampMillis }
    }

    suspend fun saveWidgetStyle(config: WidgetStyleConfig) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.WIDGET_STYLES]?.let { raw ->
                runCatching {
                    json.decodeFromString<List<WidgetStyleConfig>>(raw).associateBy { it.widgetId }.toMutableMap()
                }.getOrNull()
            } ?: mutableMapOf()
            current[config.widgetId] = config
            prefs[Keys.WIDGET_STYLES] = json.encodeToString(current.values.toList())
        }
    }

    suspend fun removeWidgetStyle(widgetId: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.WIDGET_STYLES]?.let { raw ->
                runCatching {
                    json.decodeFromString<List<WidgetStyleConfig>>(raw).associateBy { it.widgetId }.toMutableMap()
                }.getOrNull()
            } ?: return@edit
            current.remove(widgetId)
            prefs[Keys.WIDGET_STYLES] = json.encodeToString(current.values.toList())
        }
    }
}
