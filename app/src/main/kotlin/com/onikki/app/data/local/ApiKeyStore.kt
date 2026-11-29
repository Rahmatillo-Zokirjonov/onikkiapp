package com.onikki.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "onikki_settings")
private val KEY_CLAUDE_API_KEY = stringPreferencesKey("claude_api_key")
private val KEY_CLAUDE_MODEL = stringPreferencesKey("claude_model")
private val KEY_CLAUDE_EFFORT = stringPreferencesKey("claude_effort")
private val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
private val KEY_ROUTER_KEY = stringPreferencesKey("openrouter_key")
private val KEY_ROUTER_MODEL = stringPreferencesKey("openrouter_model")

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

    /** Claude directly, or OpenRouter. */
    val provider: Flow<com.onikki.app.domain.ai.AiProvider> = context.settingsDataStore.data.map { prefs ->
        com.onikki.app.domain.ai.AiProvider.of(prefs[KEY_AI_PROVIDER])
    }

    suspend fun setProvider(p: com.onikki.app.domain.ai.AiProvider) {
        context.settingsDataStore.edit { prefs -> prefs[KEY_AI_PROVIDER] = p.id }
    }

    val routerKey: Flow<String?> = context.settingsDataStore.data.map { prefs -> prefs[KEY_ROUTER_KEY] }

    suspend fun setRouterKey(key: String) {
        context.settingsDataStore.edit { prefs -> if (key.isBlank()) prefs.remove(KEY_ROUTER_KEY) else prefs[KEY_ROUTER_KEY] = key.trim() }
    }

    val routerModel: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_ROUTER_MODEL]?.takeIf { it.isNotBlank() } ?: com.onikki.app.domain.ai.RouterModels.DEFAULT
    }

    suspend fun setRouterModel(id: String) {
        context.settingsDataStore.edit { prefs -> prefs[KEY_ROUTER_MODEL] = id.trim() }
    }

    /** The key of the chosen provider (what "is there a key?" means now). */
    val activeKey: Flow<String?> = context.settingsDataStore.data.map { prefs ->
        if (com.onikki.app.domain.ai.AiProvider.of(prefs[KEY_AI_PROVIDER]) == com.onikki.app.domain.ai.AiProvider.OPENROUTER) prefs[KEY_ROUTER_KEY] else prefs[KEY_CLAUDE_API_KEY]
    }

    /** A key typed anywhere: an `sk-or-...` key is OpenRouter's (and switches to it), any other is Claude's. */
    suspend fun saveAnyKey(key: String) {
        val k = key.trim()
        if (k.startsWith("sk-or-")) { setRouterKey(k); setProvider(com.onikki.app.domain.ai.AiProvider.OPENROUTER) }
        else { setApiKey(k); setProvider(com.onikki.app.domain.ai.AiProvider.ANTHROPIC) }
    }

    /** The client every AI feature uses, set up for the chosen provider; null without its key. */
    suspend fun client(): com.onikki.app.domain.ai.ClaudeApiClient? {
        val prefs = context.settingsDataStore.data.first()
        val provider = com.onikki.app.domain.ai.AiProvider.of(prefs[KEY_AI_PROVIDER])
        return if (provider == com.onikki.app.domain.ai.AiProvider.OPENROUTER) {
            val key = prefs[KEY_ROUTER_KEY]?.takeIf { it.isNotBlank() } ?: return null
            com.onikki.app.domain.ai.ClaudeApiClient(key, provider = provider, routerModel = prefs[KEY_ROUTER_MODEL]?.takeIf { it.isNotBlank() } ?: com.onikki.app.domain.ai.RouterModels.DEFAULT)
        } else {
            val key = prefs[KEY_CLAUDE_API_KEY]?.takeIf { it.isNotBlank() } ?: return null
            com.onikki.app.domain.ai.ClaudeApiClient(key, com.onikki.app.domain.ai.AiModel.of(prefs[KEY_CLAUDE_MODEL]), com.onikki.app.domain.ai.AiEffort.of(prefs[KEY_CLAUDE_EFFORT]))
        }
    }

    /** Removes the key of the chosen provider. */
    suspend fun clearApiKey() {
        context.settingsDataStore.edit { prefs ->
            if (com.onikki.app.domain.ai.AiProvider.of(prefs[KEY_AI_PROVIDER]) == com.onikki.app.domain.ai.AiProvider.OPENROUTER) prefs.remove(KEY_ROUTER_KEY)
            else prefs.remove(KEY_CLAUDE_API_KEY)
        }
    }
}
