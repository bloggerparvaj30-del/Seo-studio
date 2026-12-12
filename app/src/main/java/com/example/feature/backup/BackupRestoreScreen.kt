package com.example.feature.backup

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.SeoCard
import com.example.data.remote.firebase.FirestoreSyncRepository
import com.example.data.repository.ArticleRepository
import com.example.data.repository.BackupRepository
import com.example.domain.model.Article
import com.example.domain.model.BackupBundle
import com.example.domain.model.BackupImportPreview
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BackupUiState(
    val articles: List<Article> = emptyList(),
    val statusMessage: String? = null,
    val pendingImport: Pair<BackupBundle, BackupImportPreview>? = null
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val articleRepository: ArticleRepository,
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val msgFlow = MutableStateFlow<String?>(null)
    private val pendingFlow = MutableStateFlow<Pair<BackupBundle, BackupImportPreview>?>(null)

    val uiState: StateFlow<BackupUiState> = combine(
        articleRepository.observeAllArticles(),
        msgFlow,
        pendingFlow
    ) { articles, msg, pending ->
        BackupUiState(articles = articles, statusMessage = msg, pendingImport = pending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    fun writeFullBackupToUri(uri: android.net.Uri) {
        viewModelScope.launch {
            runCatching {
                val json = backupRepository.exportFullBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                msgFlow.value = "Full JSON backup exported (articles, SEO reports, and revisions)."
            }.onFailure {
                msgFlow.value = "Export failed: ${it.message}"
            }
        }
    }

    fun writeArticleHtmlToUri(article: Article, uri: android.net.Uri) {
        viewModelScope.launch {
            runCatching {
                val html = backupRepository.exportArticleAsHtmlDocument(article)
                context.contentResolver.openOutputStream(uri)?.use { it.write(html.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                msgFlow.value = "Exported \"${article.title.ifBlank { "Untitled" }}\" as HTML."
            }.onFailure {
                msgFlow.value = "HTML export failed: ${it.message}"
            }
        }
    }

    fun inspectImportUri(uri: android.net.Uri) {
        viewModelScope.launch {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            backupRepository.previewBackupImport(raw)
                .onSuccess { pair -> pendingFlow.value = pair }
                .onFailure { err -> msgFlow.value = "Invalid backup file: ${err.message}" }
        }
    }

    fun applyImport(overwriteExisting: Boolean) {
        val bundle = pendingFlow.value?.first ?: return
        pendingFlow.value = null
        viewModelScope.launch {
            val imported = backupRepository.applyBackupImport(bundle, overwriteExisting)
            msgFlow.value = "Imported $imported article(s) successfully."
        }
    }

    fun cancelImport() {
        pendingFlow.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    currentUserId: String,
    onBack: () -> Unit,
    viewModel: BackupRestoreViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty() && currentUserId.isNotBlank()
    }
    var articleForHtmlExport by remember { mutableStateOf<Article?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.writeFullBackupToUri(uri)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.inspectImportUri(uri)
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val art = articleForHtmlExport
        if (uri != null && art != null) viewModel.writeArticleHtmlToUri(art, uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.statusMessage?.let { msg ->
                item {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(12.dp))
                    }
                }
            }

            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Cloud Firestore Sync", style = MaterialTheme.typography.titleMedium)
                        }
                        if (!isFirebaseReady) {
                            Text(
                                text = "Cloud sync is unavailable in this build because Firebase config (google-services.json) was not bundled. Use Local JSON Backup or HTML Export below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                                key = currentUserId,
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                        CloudSyncViewModel(
                                            syncRepository = FirestoreSyncRepository(db),
                                            articleRepository = viewModel.articleRepository,
                                            currentUserId = currentUserId
                                        )
                                    }
                                }
                            )
                            val cloudState by cloudSyncViewModel.cloudArticlesState.collectAsStateWithLifecycle()
                            val cloudSyncMsg by cloudSyncViewModel.syncMessage.collectAsStateWithLifecycle()
                            val isSyncingCloud by cloudSyncViewModel.isSyncing.collectAsStateWithLifecycle()

                            when (val cs = cloudState) {
                                is CloudArticlesUiState.Loading -> {
                                    CircularProgressIndicator(modifier = Modifier.padding(vertical = 4.dp))
                                }
                                is CloudArticlesUiState.Error -> {
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                                        Text(
                                            text = cs.message,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                                        )
                                    }
                                }
                                is CloudArticlesUiState.Success -> {
                                    Text(
                                        text = "${cs.articles.size} article(s) backed up in Cloud Firestore.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { cloudSyncViewModel.syncLocalArticlesToCloud(state.articles) },
                                        enabled = !isSyncingCloud,
                                        modifier = Modifier.fillMaxWidth().testTag("cloud_sync_upload_button")
                                    ) {
                                        Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                                        Text("  Sync ${state.articles.size} Local Article(s) to Cloud")
                                    }
                                    if (cs.articles.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { cloudSyncViewModel.restoreCloudArticlesToLocal(cs.articles) },
                                            enabled = !isSyncingCloud,
                                            modifier = Modifier.fillMaxWidth().testTag("cloud_sync_restore_button")
                                        ) {
                                            Text("Restore ${cs.articles.size} Cloud Article(s) to Device")
                                        }
                                        cs.articles.take(5).forEach { cloudArt ->
                                            androidx.compose.foundation.layout.Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = cloudArt.title.ifBlank { "Untitled Cloud Draft" },
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                    Text(
                                                        text = "SEO Score: ${cloudArt.lastSeoScore}/100 • ${cloudArt.wordCount} words",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(onClick = { cloudSyncViewModel.deleteFromCloud(cloudArt.id) }) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from Cloud")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            cloudSyncMsg?.let { msg ->
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(10.dp))
                                }
                            }
                        }
                    }
                }
            }

            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Local JSON Backup & Recovery", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Exports all ${state.articles.size} local articles, SEO reports, and revision snapshots. Credentials are never included in backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { exportJsonLauncher.launch("seo-studio-backup.json") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Export Full JSON Backup")
                        }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Import JSON Backup")
                        }
                    }
                }
            }

            if (state.articles.isNotEmpty()) {
                item { Text("Export Individual Article as HTML", style = MaterialTheme.typography.titleMedium) }
                items(state.articles, key = { it.id }) { art ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(art.title.ifBlank { "Untitled Draft" }, style = MaterialTheme.typography.titleSmall)
                            OutlinedButton(onClick = {
                                articleForHtmlExport = art
                                val filename = (art.slug.ifBlank { "article" }) + ".html"
                                exportHtmlLauncher.launch(filename)
                            }) {
                                Text("Export HTML File")
                            }
                        }
                    }
                }
            }
        }
    }

    state.pendingImport?.let { (_, preview) ->
        val conflicts = preview.conflictingArticleIds.size
        ConfirmationDialog(
            title = "Confirm Backup Import",
            message = "Found ${preview.totalArticles} article(s) (${preview.newArticleCount} new, $conflicts existing conflict(s)) and ${preview.totalReports} SEO report(s). Overwrite existing matching articles?",
            confirmText = if (conflicts > 0) "Overwrite & Import" else "Import All",
            onConfirm = { viewModel.applyImport(overwriteExisting = true) },
            onDismiss = {
                if (conflicts > 0) viewModel.applyImport(overwriteExisting = false)
                else viewModel.cancelImport()
            },
            dismissText = if (conflicts > 0) "Import New Only" else "Cancel"
        )
    }
}
