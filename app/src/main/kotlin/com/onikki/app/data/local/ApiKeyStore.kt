package com.onikki.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "onikki_settings")
private val KEY_CLAUDE_API_KEY = stringPreferencesKey("claude_api_key")
private val KEY_CLAUDE_MODEL = stringPreferencesKey("claude_model")
private val KEY_CLAUDE_EFFORT = stringPreferencesKey("claude_effort")

/**
 * Stores the user's own Claude API key locally — there's no server or login
 * (TZ), so the user supplies their own key for the one module that calls
 * the network. Plain DataStore, not encrypted-at-rest: acceptable for a
 * personal, side-loaded, single-user device app. Worth upgrading to
 * EncryptedSharedPreferences/Keystore-backed storage later since this does
 * hold a billable API credential.
 */
class ApiKeyStore(private val context: Context) {
    val apiKey: Flow<String?> = context.settingsDataStore.data.map { prefs -> prefs[KEY_CLAUDE_API_KEY] }

    suspend fun setApiKey(key: String) {
        context.settingsDataStore.edit { prefs -> prefs[KEY_CLAUDE_API_KEY] = key }
    }

    /** The model every AI feature uses (Sozlamalar → AI modeli). */
    val model: Flow<com.onikki.app.domain.ai.AiModel> = context.settingsDataStore.data.map { prefs ->
        com.onikki.app.domain.ai.AiModel.of(prefs[KEY_CLAUDE_MODEL])
    }

    suspend fun setModel(model: com.onikki.app.domain.ai.AiModel) {
        context.settingsDataStore.edit { prefs -> prefs[KEY_CLAUDE_MODEL] = model.id }
    }

    /** How hard the model thinks, for every AI feature (Sozlamalar → AI). */
    val effort: Flow<com.onikki.app.domain.ai.AiEffort> = context.settingsDataStore.data.map { prefs ->
        com.onikki.app.domain.ai.AiEffort.of(prefs[KEY_CLAUDE_EFFORT])
    }

    suspend fun setEffort(effort: com.onikki.app.domain.ai.AiEffort) {
        context.settingsDataStore.edit { prefs -> prefs[KEY_CLAUDE_EFFORT] = effort.id }
    }

    suspend fun clearApiKey() {
        context.settingsDataStore.edit { prefs -> prefs.remove(KEY_CLAUDE_API_KEY) }
    }
}
