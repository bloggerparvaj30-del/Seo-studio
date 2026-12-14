package com.example.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.UserPreferences
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.AccountRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.EditorMode
import com.example.domain.model.PublishTargetStatus
import com.example.ui.theme.ThemeMode
import com.example.core.design.components.SeoCard
import com.google.firebase.FirebaseApp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val articleCount: Int = 0,
    val accountCount: Int = 0
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    articleRepository: ArticleRepository,
    accountRepository: AccountRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        articleRepository.observeAllArticles(),
        accountRepository.observeAllAccounts()
    ) { prefs, articles, accounts ->
        SettingsUiState(
            prefs = prefs,
            articleCount = articles.size,
            accountCount = accounts.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { preferencesRepository.setAppLanguage(lang) }
    fun setDefaultEditorMode(mode: EditorMode) = viewModelScope.launch { preferencesRepository.setDefaultEditorMode(mode) }
    fun setDefaultPublishStatus(status: PublishTargetStatus) = viewModelScope.launch { preferencesRepository.setDefaultPublishStatus(status) }
    fun setAutoSaveSeconds(sec: Int) = viewModelScope.launch { preferencesRepository.setAutoSaveIntervalSeconds(sec) }
    fun setBackgroundSync(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setBackgroundSyncEnabled(enabled) }
}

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
    val context = LocalContext.current
    val hasFirebase = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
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
                                text = if (hasFirebase) userDisplayName.ifBlank { "Google Account" } else "Local Offline Workspace",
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
                            Text("  Sign Out")
                        }
                    }
                }
            }
        }

        // Theme Selection
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium)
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

        // Language Selection
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Interface Language", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.appLanguage == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang.displayName) }
                            )
                        }
                    }
                }
            }
        }

        // Editor & Publishing Defaults
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Editor & Publishing Defaults", style = MaterialTheme.typography.titleMedium)
                    Text("Default Editor Mode", style = MaterialTheme.typography.labelMedium)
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
                    Text("Default Publishing Status", style = MaterialTheme.typography.labelMedium)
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
                    Text("Auto-Save Interval: ${prefs.autoSaveIntervalSeconds}s", style = MaterialTheme.typography.labelMedium)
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
                            Text("Background Sync Queue", style = MaterialTheme.typography.bodyMedium)
                            Text("Sync explicitly queued posts when online", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("Accounts & Data Management", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onOpenBloggerAccounts, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.RssFeed, contentDescription = null)
                        Text("  Blogger Accounts (OAuth 2.0)")
                    }
                    OutlinedButton(onClick = onOpenWordPressAccounts, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Language, contentDescription = null)
                        Text("  WordPress Websites")
                    }
                    OutlinedButton(onClick = onOpenBackupRestore, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Backup, contentDescription = null)
                        Text("  Backup & Restore (JSON / HTML)")
                    }
                }
            }
        }

        // Security, Storage, About
        item {
            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Security & Storage", style = MaterialTheme.typography.titleMedium)
                    Text("Credentials encrypted at rest via Android Keystore (AES-256-GCM).", style = MaterialTheme.typography.bodySmall)
                    Text("Stored articles: ${state.articleCount} • Connected accounts: ${state.accountCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("SEO Studio — Deterministic Offline SEO Engine + Optional AI Writer & Assistant", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
