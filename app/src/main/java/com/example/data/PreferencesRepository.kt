package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PlaybackQualityMode
import com.example.model.ThemeModePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "video_plus_prefs")

data class UserPreferences(
    val languageCode: String = "ar",
    val themeMode: ThemeModePreference = ThemeModePreference.SYSTEM,
    val locationConsentGranted: Boolean = false,
    val playbackQuality: PlaybackQualityMode = PlaybackQualityMode.AUTO,
    val draftTitle: String = "",
    val draftDescription: String = "",
    val draftCategory: String = "general",
    val permissionPromptSeen: Boolean = false,
)

class PreferencesRepository(private val context: Context) {

    private val keyLang = stringPreferencesKey("language_code")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyLocationConsent = booleanPreferencesKey("location_consent")
    private val keyPlaybackQuality = stringPreferencesKey("playback_quality")
    private val keyDraftTitle = stringPreferencesKey("draft_title")
    private val keyDraftDescription = stringPreferencesKey("draft_description")
    private val keyDraftCategory = stringPreferencesKey("draft_category")
    private val keyPermissionPromptSeen = booleanPreferencesKey("permission_prompt_seen")

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            languageCode = prefs[keyLang] ?: "ar",
            themeMode = ThemeModePreference.fromRaw(prefs[keyTheme]),
            locationConsentGranted = prefs[keyLocationConsent] ?: false,
            playbackQuality = PlaybackQualityMode.fromRaw(prefs[keyPlaybackQuality]),
            draftTitle = prefs[keyDraftTitle] ?: "",
            draftDescription = prefs[keyDraftDescription] ?: "",
            draftCategory = prefs[keyDraftCategory] ?: "general",
            permissionPromptSeen = prefs[keyPermissionPromptSeen] ?: false,
        )
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[keyLang] = if (code == "en") "en" else "ar" }
    }

    suspend fun setThemeMode(mode: ThemeModePreference) {
        context.dataStore.edit { it[keyTheme] = mode.raw }
    }

    suspend fun setLocationConsent(granted: Boolean) {
        context.dataStore.edit { it[keyLocationConsent] = granted }
    }

    suspend fun setPlaybackQuality(quality: PlaybackQualityMode) {
        context.dataStore.edit { it[keyPlaybackQuality] = quality.raw }
    }

    suspend fun saveUploadDraft(title: String, description: String, category: String) {
        context.dataStore.edit {
            it[keyDraftTitle] = title.take(160)
            it[keyDraftDescription] = description.take(2000)
            it[keyDraftCategory] = category.take(60)
        }
    }

    suspend fun clearUploadDraft() {
        context.dataStore.edit {
            it.remove(keyDraftTitle)
            it.remove(keyDraftDescription)
            it.remove(keyDraftCategory)
        }
    }

    suspend fun markPermissionPromptSeen() {
        context.dataStore.edit { it[keyPermissionPromptSeen] = true }
    }
}
