package com.wasummary.ai.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wasummary_settings"
)

data class AppSettings(
    val modelName: String = SettingsRepository.DEFAULT_MODEL_NAME,
    val intervalHours: Int = SettingsRepository.DEFAULT_INTERVAL_HOURS,
    val systemPrompt: String = SettingsRepository.DEFAULT_SYSTEM_PROMPT,
    val isDarkMode: Boolean = true,
    val foregroundServiceEnabled: Boolean = false,
    val autoClearSummarized: Boolean = false,
    val chatBlacklist: Set<String> = emptySet()
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MODEL_NAME = stringPreferencesKey("model_name")
        val INTERVAL_HOURS = intPreferencesKey("interval_hours")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val FOREGROUND_SERVICE_ENABLED = booleanPreferencesKey("foreground_service_enabled")
        val AUTO_CLEAR_SUMMARIZED = booleanPreferencesKey("auto_clear_summarized")
        val CHAT_BLACKLIST = stringSetPreferencesKey("chat_blacklist")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toAppSettings() }

    suspend fun getSettingsSnapshot(): AppSettings {
        return settingsFlow.first()
    }

    suspend fun updateModelName(modelName: String) {
        val clean = modelName.trim().ifBlank { DEFAULT_MODEL_NAME }
        context.settingsDataStore.edit { it[Keys.MODEL_NAME] = clean }
    }

    suspend fun updateIntervalHours(hours: Int) {
        context.settingsDataStore.edit { it[Keys.INTERVAL_HOURS] = hours }
    }

    suspend fun updateSystemPrompt(prompt: String) {
        val clean = prompt.trim().ifBlank { DEFAULT_SYSTEM_PROMPT }
        context.settingsDataStore.edit { it[Keys.SYSTEM_PROMPT] = clean }
    }

    suspend fun resetSystemPrompt() {
        context.settingsDataStore.edit { it[Keys.SYSTEM_PROMPT] = DEFAULT_SYSTEM_PROMPT }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.IS_DARK_MODE] = enabled }
    }

    suspend fun updateForegroundServiceEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.FOREGROUND_SERVICE_ENABLED] = enabled }
    }

    suspend fun updateAutoClearSummarized(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CLEAR_SUMMARIZED] = enabled }
    }

    suspend fun addBlacklistChat(chatTitle: String) {
        val clean = chatTitle.trim()
        if (clean.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CHAT_BLACKLIST] ?: emptySet()
            prefs[Keys.CHAT_BLACKLIST] = current + clean
        }
    }

    suspend fun removeBlacklistChat(chatTitle: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CHAT_BLACKLIST] ?: emptySet()
            prefs[Keys.CHAT_BLACKLIST] = current - chatTitle
        }
    }

    suspend fun mergeSettingsFromBackup(
        modelName: String?,
        intervalHours: Int?,
        systemPrompt: String?,
        isDarkMode: Boolean?,
        foregroundServiceEnabled: Boolean?,
        autoClearSummarized: Boolean?,
        chatBlacklist: Set<String>?
    ) {
        context.settingsDataStore.edit { prefs ->
            if (!modelName.isNullOrBlank()) prefs[Keys.MODEL_NAME] = modelName.trim()
            if (intervalHours != null) prefs[Keys.INTERVAL_HOURS] = intervalHours
            if (!systemPrompt.isNullOrBlank()) prefs[Keys.SYSTEM_PROMPT] = systemPrompt.trim()
            if (isDarkMode != null) prefs[Keys.IS_DARK_MODE] = isDarkMode
            if (foregroundServiceEnabled != null) {
                prefs[Keys.FOREGROUND_SERVICE_ENABLED] = foregroundServiceEnabled
            }
            if (autoClearSummarized != null) {
                prefs[Keys.AUTO_CLEAR_SUMMARIZED] = autoClearSummarized
            }
            if (!chatBlacklist.isNullOrEmpty()) {
                val existing = prefs[Keys.CHAT_BLACKLIST] ?: emptySet()
                prefs[Keys.CHAT_BLACKLIST] = existing + chatBlacklist.map { it.trim() }.filter { it.isNotBlank() }
            }
        }
    }

    private fun Preferences.toAppSettings(): AppSettings {
        return AppSettings(
            modelName = this[Keys.MODEL_NAME]?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL_NAME,
            intervalHours = this[Keys.INTERVAL_HOURS] ?: DEFAULT_INTERVAL_HOURS,
            systemPrompt = this[Keys.SYSTEM_PROMPT]?.takeIf { it.isNotBlank() } ?: DEFAULT_SYSTEM_PROMPT,
            isDarkMode = this[Keys.IS_DARK_MODE] ?: true,
            foregroundServiceEnabled = this[Keys.FOREGROUND_SERVICE_ENABLED] ?: false,
            autoClearSummarized = this[Keys.AUTO_CLEAR_SUMMARIZED] ?: false,
            chatBlacklist = this[Keys.CHAT_BLACKLIST] ?: emptySet()
        )
    }

    companion object {
        const val DEFAULT_MODEL_NAME = "gemini-2.5-flash"
        const val DEFAULT_INTERVAL_HOURS = 2
        const val DEFAULT_SYSTEM_PROMPT =
            "أنت مساعد ذكي لتلخيص رسائل واتساب. لخص لي هذه الرسائل بالدارجة المغربية الواضحة والمختصرة. قسم الملخص إلى: 1) المجموعات (كل مجموعة وحدها)، 2) الرسائل الخاصة المهمة، 3) المواعيد أو المهام العاجلة، 4) تنبيهات الأوديو والصور (إذا أرسل شخص رسالة صوتية أو صورة مهمة نبهني لأدخل وأسمعها). تجاهل الكلام الفارغ والتحيات المتكررة."
    }
}
