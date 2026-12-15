package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.core.design.components.SeoCard
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.UserPreferences
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.AccountRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiArticleGenerator
import com.example.domain.ai.AiDestinationConsent
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderException
import com.example.domain.model.EditorMode
import com.example.domain.model.PublishTargetStatus
import com.example.ui.theme.SeoTheme
import com.example.ui.theme.ThemeMode
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val articleCount: Int = 0,
    val accountCount: Int = 0,
    val aiStatusMessage: String? = null,
    val aiErrorMessage: String? = null,
    val isTestingAiConnection: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val aiArticleGenerator: AiArticleGenerator,
    articleRepository: ArticleRepository,
    accountRepository: AccountRepository
) : ViewModel() {

    private val aiFeedback = MutableStateFlow<Pair<String?, String?>>(null to null)
    private val isTestingConnection = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        articleRepository.observeAllArticles(),
        accountRepository.observeAllAccounts(),
        aiFeedback,
        isTestingConnection
    ) { prefs, articles, accounts, feedback, testing ->
        SettingsUiState(
            prefs = prefs,
            articleCount = articles.size,
            accountCount = accounts.size,
            aiStatusMessage = feedback.first,
            aiErrorMessage = feedback.second,
            isTestingAiConnection = testing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { preferencesRepository.setAppLanguage(lang) }
    fun setDefaultEditorMode(mode: EditorMode) = viewModelScope.launch { preferencesRepository.setDefaultEditorMode(mode) }
    fun setDefaultPublishStatus(status: PublishTargetStatus) = viewModelScope.launch { preferencesRepository.setDefaultPublishStatus(status) }
    fun setAutoSaveSeconds(sec: Int) = viewModelScope.launch { preferencesRepository.setAutoSaveIntervalSeconds(sec) }
    fun setBackgroundSync(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setBackgroundSyncEnabled(enabled) }

    fun testAiConnection(mode: AiProviderMode, endpointUrl: String, modelId: String) {
        viewModelScope.launch {
            isTestingConnection.value = true
            aiFeedback.value = null to null
            val res = aiArticleGenerator.testProviderConnection(mode, endpointUrl, modelId)
            res.onSuccess { msg ->
                aiFeedback.value = msg to null
            }.onFailure { err ->
                aiFeedback.value = null to (err.localizedMessage ?: "AI connection test failed.")
            }
            isTestingConnection.value = false
        }
    }

    fun saveAiConfiguration(mode: AiProviderMode, endpointUrl: String, modelId: String) {
        viewModelScope.launch {
            try {
                val validatedModel = AiModelCatalog.validateModel(mode, modelId)
                val validatedEndpoint = if (mode == AiProviderMode.FIREBASE_GEMINI) {
                    endpointUrl.trim()
                } else {
                    AiModelCatalog.validateHttpsBackendEndpoint(endpointUrl)
                }
                preferencesRepository.setAiProviderMode(mode)
                preferencesRepository.setAiBackendEndpointUrl(validatedEndpoint)
                preferencesRepository.setAiModelId(validatedModel)
                aiFeedback.value = "Saved AI config ($validatedModel)." to null
            } catch (e: AiProviderException) {
                aiFeedback.value = null to (e.message ?: "Invalid AI configuration.")
            }
        }
    }

    fun revokeAiConsent() {
        viewModelScope.launch {
            preferencesRepository.revokeAiConsent()
            aiFeedback.value = "AI data sharing consent revoked." to null
        }
    }

    fun clearAiFeedback() {
        aiFeedback.value = null to null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    userEmail: String,
    userDisplayName: String,
    onSignOut: () -> Unit,
    onOpenBloggerAccounts: () -> Unit,
    onOpenWordPressAccounts: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.prefs
    val bn = prefs.appLanguage == AppLanguage.BENGALI
    val semantic = SeoTheme.semantic
    val context = LocalContext.current
    val hasFirebase = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    val hasSignedInUser = remember(context, userEmail) {
        hasFirebase && runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
    }

    var draftAiMode by remember(prefs.aiProviderMode) { mutableStateOf(prefs.aiProviderMode) }
    var draftAiEndpoint by remember(prefs.aiBackendEndpointUrl) { mutableStateOf(prefs.aiBackendEndpointUrl) }
    var draftAiModel by remember(prefs.aiModelId) { mutableStateOf(prefs.aiModelId) }
    var endpointValidationError by remember { mutableStateOf<String?>(null) }
    var modelValidationError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (bn) "সেটিংস" else "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Cloud Account (Firebase Google Sign-In)
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = "Google Account",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasFirebase) {
                                    userDisplayName.ifBlank { if (bn) "গুগল অ্যাকাউন্ট" else "Google Account" }
                                } else {
                                    if (bn) "লোকাল অফলাইন ওয়ার্কস্পেস" else "Local Offline Workspace"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (hasFirebase) {
                                    userEmail.ifBlank { "Authenticated Cloud Firestore Sync" }
                                } else {
                                    "Offline Room storage active (add GOOGLE_SERVICES_JSON secret to enable Cloud Sync)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (hasFirebase) {
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firebase_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Text(if (bn) "  সাইন আউট" else "  Sign Out")
                        }
                    }
                }
            }
        }

        // Theme Selection
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (bn) "থিম ও ডিজাইন" else "Appearance & Theme",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Language Selection (UI Language independent of article generation language)
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (bn) "ইন্টারফেস ভাষা (UI)" else "Interface Language",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (bn) {
                            "অ্যাপের মেনু ভাষা পরিবর্তন করুন (এটি AI আর্টিকেলের ভাষাকে প্রভাবিত করে না)।"
                        } else {
                            "Controls app menus & labels independently from article writing language."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.appLanguage == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang.displayName) },
                                modifier = Modifier.testTag("settings_lang_${lang.code}")
                            )
                        }
                    }
                }
            }
        }

        // AI Writer & Assistant Settings
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "AI Writer & Assistant",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (bn) "AI রাইটার ও অ্যাসিস্ট্যান্ট" else "AI Writer & Assistant",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val configReadyStatus = when (prefs.aiProviderMode) {
                        AiProviderMode.FIREBASE_GEMINI -> if (hasFirebase) {
                            true to "Ready • Firebase AI Logic (${prefs.aiModelId})"
                        } else {
                            false to "Firebase unavailable in this environment"
                        }
                        AiProviderMode.BACKEND_GEMINI, AiProviderMode.BACKEND_OPENAI -> {
                            val host = AiModelCatalog.extractHostOrEmpty(prefs.aiBackendEndpointUrl)
                            when {
                                host.isBlank() || !prefs.aiBackendEndpointUrl.startsWith("https://", ignoreCase = true) ->
                                    false to "Endpoint Needed • Configure valid https:// proxy URL"
                                !hasSignedInUser ->
                                    false to "Sign-in Needed • Backend proxy verifies Firebase ID token"
                                else ->
                                    true to "Ready • HTTPS Proxy ($host)"
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (configReadyStatus.first) semantic.passContainer else semantic.warningContainer,
                        border = BorderStroke(
                            1.dp,
                            (if (configReadyStatus.first) semantic.pass else semantic.warning).copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = configReadyStatus.second,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (configReadyStatus.first) semantic.pass else semantic.warning,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    Text(
                        text = if (bn) "AI প্রোভাইডার মোড" else "AI Provider Mode",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiProviderMode.entries.forEach { mode ->
                            FilterChip(
                                selected = draftAiMode == mode,
                                onClick = {
                                    draftAiMode = mode
                                    draftAiModel = AiModelCatalog.defaultModelFor(mode)
                                    endpointValidationError = null
                                    modelValidationError = null
                                    viewModel.clearAiFeedback()
                                },
                                label = { Text(mode.displayName) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_ai_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    if (draftAiMode != AiProviderMode.FIREBASE_GEMINI) {
                        OutlinedTextField(
                            value = draftAiEndpoint,
                            onValueChange = {
                                draftAiEndpoint = it
                                endpointValidationError = null
                                viewModel.clearAiFeedback()
                            },
                            label = { Text("HTTPS Backend Proxy URL") },
                            placeholder = { Text("https://your-service.run.app/v1/ai/generate") },
                            singleLine = true,
                            isError = endpointValidationError != null,
                            supportingText = endpointValidationError?.let { err -> { Text(err) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_ai_endpoint_input")
                        )
                    }

                    Text(
                        text = if (bn) "মডেল নির্বাচন" else "Model Selection",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiModelCatalog.modelsFor(draftAiMode).forEach { spec ->
                            FilterChip(
                                selected = draftAiModel.equals(spec.id, ignoreCase = true),
                                onClick = {
                                    draftAiModel = spec.id
                                    modelValidationError = null
                                    viewModel.clearAiFeedback()
                                },
                                label = { Text(spec.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draftAiModel,
                        onValueChange = {
                            draftAiModel = it
                            modelValidationError = null
                            viewModel.clearAiFeedback()
                        },
                        label = { Text("Model ID") },
                        singleLine = true,
                        isError = modelValidationError != null,
                        supportingText = modelValidationError?.let { err -> { Text(err) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_ai_model_input")
                    )

                    state.aiErrorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.error,
                            modifier = Modifier.testTag("settings_ai_feedback_text")
                        )
                    }
                    state.aiStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.pass,
                            modifier = Modifier.testTag("settings_ai_feedback_text")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val validEndpoint = if (draftAiMode == AiProviderMode.FIREBASE_GEMINI) {
                                draftAiEndpoint.trim()
                            } else {
                                try {
                                    AiModelCatalog.validateHttpsBackendEndpoint(draftAiEndpoint)
                                } catch (e: AiProviderException) {
                                    endpointValidationError = e.message
                                    return@OutlinedButton
                                }
                            }
                            val validModel = try {
                                AiModelCatalog.validateModel(draftAiMode, draftAiModel)
                            } catch (e: AiProviderException) {
                                modelValidationError = e.message
                                return@OutlinedButton
                            }
                            viewModel.testAiConnection(draftAiMode, validEndpoint, validModel)
                        },
                        enabled = !state.isTestingAiConnection,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_test_ai_connection_btn")
                    ) {
                        if (state.isTestingAiConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (bn) "সংযোগ পরীক্ষা হচ্ছে..." else "Testing AI Connection...")
                        } else {
                            Text(if (bn) "AI সংযোগ পরীক্ষা করুন" else "Test AI Connection")
                        }
                    }

                    Button(
                        onClick = {
                            val validEndpoint = if (draftAiMode == AiProviderMode.FIREBASE_GEMINI) {
                                draftAiEndpoint.trim()
                            } else {
                                try {
                                    AiModelCatalog.validateHttpsBackendEndpoint(draftAiEndpoint)
                                } catch (e: AiProviderException) {
                                    endpointValidationError = e.message
                                    return@Button
                                }
                            }
                            val validModel = try {
                                AiModelCatalog.validateModel(draftAiMode, draftAiModel)
                            } catch (e: AiProviderException) {
                                modelValidationError = e.message
                                return@Button
                            }
                            viewModel.saveAiConfiguration(draftAiMode, validEndpoint, validModel)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_save_ai_config_btn")
                    ) {
                        Text(if (bn) "AI সেটিংস সংরক্ষণ করুন" else "Save AI Configuration")
                    }

                    HorizontalDivider()

                    val consentHost = AiDestinationConsent.destinationHostLabel(
                        prefs.aiProviderMode,
                        prefs.aiBackendEndpointUrl
                    )
                    Text(
                        text = if (prefs.hasValidAiConsentForActiveDestination) {
                            "AI Data Consent: Active for ${prefs.aiProviderMode.displayName} ($consentHost)"
                        } else {
                            "AI Data Consent: Not granted yet for active destination ($consentHost)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (prefs.hasValidAiConsentForActiveDestination) {
                        OutlinedButton(
                            onClick = viewModel::revokeAiConsent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_revoke_ai_consent_btn")
                        ) {
                            Text(if (bn) "AI সম্মতি বাতিল করুন" else "Revoke AI Consent")
                        }
                    }
                }
            }
        }

        // Editor & Publishing Defaults
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (bn) "এডিটর ও প্রকাশনা ডিফল্ট" else "Editor & Publishing Defaults",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(if (bn) "ডিফল্ট এডিটর মোড" else "Default Editor Mode", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EditorMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.defaultEditorMode == mode,
                                onClick = { viewModel.setDefaultEditorMode(mode) },
                                label = { Text(if (mode == EditorMode.RICH_TEXT) "Rich Text" else "HTML Source") }
                            )
                        }
                    }
                    Text(if (bn) "ডিফল্ট প্রকাশনা অবস্থা" else "Default Publishing Status", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PublishTargetStatus.entries.forEach { st ->
                            FilterChip(
                                selected = prefs.defaultPublishStatus == st,
                                onClick = { viewModel.setDefaultPublishStatus(st) },
                                label = { Text(st.name) }
                            )
                        }
                    }
                    Text(
                        text = if (bn) "অটো-সেভ সময়: ${prefs.autoSaveIntervalSeconds} সেকেন্ড" else "Auto-Save Interval: ${prefs.autoSaveIntervalSeconds}s",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = prefs.autoSaveIntervalSeconds.toFloat(),
                        onValueChange = { viewModel.setAutoSaveSeconds(it.toInt()) },
                        valueRange = 2f..30f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (bn) "ব্যাকগ্রাউন্ড সিঙ্ক কিউ" else "Background Sync Queue", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (bn) "অনলাইনে থাকলে কিউ করা পোস্ট সিঙ্ক করুন" else "Sync explicitly queued posts when online",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.backgroundSyncEnabled,
                            onCheckedChange = viewModel::setBackgroundSync
                        )
                    }
                }
            }
        }

        // Connected Accounts & Backup
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (bn) "অ্যাকাউন্ট ও ব্যাকআপ" else "Accounts & Data Management", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onOpenBloggerAccounts, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.RssFeed, contentDescription = null)
                        Text(if (bn) "  Blogger অ্যাকাউন্ট (OAuth 2.0)" else "  Blogger Accounts (OAuth 2.0)")
                    }
                    OutlinedButton(onClick = onOpenWordPressAccounts, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Language, contentDescription = null)
                        Text(if (bn) "  WordPress ওয়েবসাইট" else "  WordPress Websites")
                    }
                    OutlinedButton(onClick = onOpenBackupRestore, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Backup, contentDescription = null)
                        Text(if (bn) "  ব্যাকআপ ও রিস্টোর (JSON / HTML)" else "  Backup & Restore (JSON / HTML)")
                    }
                }
            }
        }

        // Security, Storage, About
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (bn) "নিরাপত্তা ও স্টোরেজ" else "Security & Storage", style = MaterialTheme.typography.titleMedium)
                    Text("Credentials encrypted at rest via Android Keystore (AES-256-GCM).", style = MaterialTheme.typography.bodySmall)
                    Text("Stored articles: ${state.articleCount} • Connected accounts: ${state.accountCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("SEO Studio — Deterministic Offline SEO Engine + Optional AI Writer & Assistant", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
