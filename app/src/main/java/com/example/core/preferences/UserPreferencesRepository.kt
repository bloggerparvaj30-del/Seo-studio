package com.example.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.domain.ai.AiDestinationConsent
import com.example.domain.ai.AiModelCatalog
import com.example.domain.model.EditorMode
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.ScoringConfig
import com.example.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "seo_studio_preferences"
)

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা (Bengali)")
}

enum class AiProviderMode(val displayName: String) {
    FIREBASE_GEMINI("Gemini (Firebase AI Logic)"),
    BACKEND_GEMINI("Gemini (Secure Backend Proxy)"),
    BACKEND_OPENAI("OpenAI (Secure Backend Proxy)")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val defaultEditorMode: EditorMode = EditorMode.RICH_TEXT,
    val defaultPublishStatus: PublishTargetStatus = PublishTargetStatus.DRAFT,
    val autoSaveIntervalSeconds: Int = 5,
    val backgroundSyncEnabled: Boolean = false,
    val scoringConfig: ScoringConfig = ScoringConfig(),
    val bloggerOAuthClientId: String = "",
    val aiProviderMode: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val aiBackendEndpointUrl: String = "",
    val aiModelId: String = AiModelCatalog.FIREBASE_DEFAULT_MODEL,
    val aiConsentGranted: Boolean = false,
    val aiConsentDestinationKey: String = ""
) {
    val hasValidAiConsentForActiveDestination: Boolean
        get() = AiDestinationConsent.isConsentValid(
            consentGranted = aiConsentGranted,
            consentedDestinationKey = aiConsentDestinationKey,
            mode = aiProviderMode,
            backendEndpointUrl = aiBackendEndpointUrl
        )
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DEFAULT_EDITOR_MODE = stringPreferencesKey("default_editor_mode")
        val DEFAULT_PUBLISH_STATUS = stringPreferencesKey("default_publish_status")
        val AUTO_SAVE_SECONDS = intPreferencesKey("auto_save_seconds")
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val SCORING_CONFIG_JSON = stringPreferencesKey("scoring_config_json")
        val BLOGGER_CLIENT_ID = stringPreferencesKey("blogger_client_id")
        val AI_PROVIDER_MODE = stringPreferencesKey("ai_provider_mode")
        val AI_BACKEND_ENDPOINT = stringPreferencesKey("ai_backend_endpoint")
        val AI_MODEL_ID = stringPreferencesKey("ai_model_id")
        val AI_CONSENT_GRANTED = booleanPreferencesKey("ai_consent_granted")
        val AI_CONSENT_DESTINATION_KEY = stringPreferencesKey("ai_consent_destination_key")
    }

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val lang = prefs[Keys.APP_LANGUAGE]?.let { code ->
            AppLanguage.entries.firstOrNull { it.code == code }
        } ?: AppLanguage.ENGLISH
        val editorMode = prefs[Keys.DEFAULT_EDITOR_MODE]?.let {
            runCatching { EditorMode.valueOf(it) }.getOrNull()
        } ?: EditorMode.RICH_TEXT
        val publishStatus = prefs[Keys.DEFAULT_PUBLISH_STATUS]?.let {
            runCatching { PublishTargetStatus.valueOf(it) }.getOrNull()
        } ?: PublishTargetStatus.DRAFT
        val autoSave = prefs[Keys.AUTO_SAVE_SECONDS] ?: 5
        val bgSync = prefs[Keys.BACKGROUND_SYNC_ENABLED] ?: false
        val scoring = prefs[Keys.SCORING_CONFIG_JSON]?.let {
            runCatching { json.decodeFromString<ScoringConfig>(it) }.getOrNull()
        } ?: ScoringConfig()
        val storedClientId = prefs[Keys.BLOGGER_CLIENT_ID].orEmpty()
        val effectiveClientId = storedClientId.ifBlank { BuildConfig.BLOGGER_OAUTH_CLIENT_ID }
        val aiProvider = prefs[Keys.AI_PROVIDER_MODE]?.let {
            runCatching { AiProviderMode.valueOf(it) }.getOrNull()
        } ?: AiProviderMode.FIREBASE_GEMINI
        val aiEndpoint = prefs[Keys.AI_BACKEND_ENDPOINT].orEmpty()
        val aiModel = prefs[Keys.AI_MODEL_ID]?.takeIf { it.isNotBlank() }
            ?: AiModelCatalog.defaultModelFor(aiProvider)
        val rawConsent = prefs[Keys.AI_CONSENT_GRANTED] ?: false
        val consentDestKey = prefs[Keys.AI_CONSENT_DESTINATION_KEY].orEmpty()
        val validConsent = AiDestinationConsent.isConsentValid(
            consentGranted = rawConsent,
            consentedDestinationKey = consentDestKey,
            mode = aiProvider,
            backendEndpointUrl = aiEndpoint
        )

        UserPreferences(
            themeMode = theme,
            appLanguage = lang,
            defaultEditorMode = editorMode,
            defaultPublishStatus = publishStatus,
            autoSaveIntervalSeconds = autoSave.coerceIn(2, 120),
            backgroundSyncEnabled = bgSync,
            scoringConfig = scoring,
            bloggerOAuthClientId = effectiveClientId,
            aiProviderMode = aiProvider,
            aiBackendEndpointUrl = aiEndpoint,
            aiModelId = aiModel,
            aiConsentGranted = validConsent,
            aiConsentDestinationKey = if (validConsent) consentDestKey else ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.userPrefsDataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }

    suspend fun setDefaultEditorMode(mode: EditorMode) {
        context.userPrefsDataStore.edit { it[Keys.DEFAULT_EDITOR_MODE] = mode.name }
    }

    suspend fun setDefaultPublishStatus(status: PublishTargetStatus) {
        context.userPrefsDataStore.edit { it[Keys.DEFAULT_PUBLISH_STATUS] = status.name }
    }

    suspend fun setAutoSaveIntervalSeconds(seconds: Int) {
        context.userPrefsDataStore.edit { it[Keys.AUTO_SAVE_SECONDS] = seconds.coerceIn(2, 120) }
    }

    suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.BACKGROUND_SYNC_ENABLED] = enabled }
    }

    suspend fun setScoringConfig(config: ScoringConfig) {
        context.userPrefsDataStore.edit {
            it[Keys.SCORING_CONFIG_JSON] = json.encodeToString(config)
        }
    }

    suspend fun setBloggerOAuthClientId(clientId: String) {
        context.userPrefsDataStore.edit {
            it[Keys.BLOGGER_CLIENT_ID] = clientId.trim()
        }
    }

    suspend fun setAiProviderMode(mode: AiProviderMode) {
        context.userPrefsDataStore.edit { prefs ->
            val currentEndpoint = prefs[Keys.AI_BACKEND_ENDPOINT].orEmpty()
            val newSig = AiDestinationConsent.signatureFor(mode, currentEndpoint)
            if (prefs[Keys.AI_CONSENT_DESTINATION_KEY].orEmpty() != newSig) {
                prefs[Keys.AI_CONSENT_GRANTED] = false
                prefs[Keys.AI_CONSENT_DESTINATION_KEY] = ""
            }
            prefs[Keys.AI_PROVIDER_MODE] = mode.name
        }
    }

    suspend fun setAiBackendEndpointUrl(url: String) {
        val clean = url.trim()
        context.userPrefsDataStore.edit { prefs ->
            val mode = prefs[Keys.AI_PROVIDER_MODE]?.let {
                runCatching { AiProviderMode.valueOf(it) }.getOrNull()
            } ?: AiProviderMode.FIREBASE_GEMINI
            val newSig = AiDestinationConsent.signatureFor(mode, clean)
            if (prefs[Keys.AI_CONSENT_DESTINATION_KEY].orEmpty() != newSig) {
                prefs[Keys.AI_CONSENT_GRANTED] = false
                prefs[Keys.AI_CONSENT_DESTINATION_KEY] = ""
            }
            prefs[Keys.AI_BACKEND_ENDPOINT] = clean
        }
    }

    suspend fun setAiModelId(modelId: String) {
        context.userPrefsDataStore.edit {
            it[Keys.AI_MODEL_ID] = modelId.trim()
        }
    }

    suspend fun grantAiConsentForCurrentDestination() {
        context.userPrefsDataStore.edit { prefs ->
            val mode = prefs[Keys.AI_PROVIDER_MODE]?.let {
                runCatching { AiProviderMode.valueOf(it) }.getOrNull()
            } ?: AiProviderMode.FIREBASE_GEMINI
            val endpoint = prefs[Keys.AI_BACKEND_ENDPOINT].orEmpty()
            prefs[Keys.AI_CONSENT_GRANTED] = true
            prefs[Keys.AI_CONSENT_DESTINATION_KEY] = AiDestinationConsent.signatureFor(mode, endpoint)
        }
    }

    suspend fun grantAiConsentForDestination(mode: AiProviderMode, backendEndpointUrl: String) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.AI_CONSENT_GRANTED] = true
            prefs[Keys.AI_CONSENT_DESTINATION_KEY] = AiDestinationConsent.signatureFor(mode, backendEndpointUrl)
        }
    }

    suspend fun revokeAiConsent() {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.AI_CONSENT_GRANTED] = false
            prefs[Keys.AI_CONSENT_DESTINATION_KEY] = ""
        }
    }

    suspend fun setAiConsentGranted(granted: Boolean) {
        if (granted) {
            grantAiConsentForCurrentDestination()
        } else {
            revokeAiConsent()
        }
    }
}
