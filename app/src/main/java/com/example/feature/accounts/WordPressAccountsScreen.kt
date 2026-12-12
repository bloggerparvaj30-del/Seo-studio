package com.example.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordPressAccountsScreen(
    onBack: () -> Unit,
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var siteName by remember { mutableStateOf("") }
    var siteUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var appPassword by remember { mutableStateOf("") }
    var seoEndpointPath by remember { mutableStateOf("") }
    var revokeAccountId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WordPress Websites") },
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add WordPress Site (REST API + Application Password)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = siteName,
                            onValueChange = { siteName = it },
                            label = { Text("Site Label (e.g. Tech Blog)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("wp_site_name_input")
                        )
                        OutlinedTextField(
                            value = siteUrl,
                            onValueChange = { siteUrl = it },
                            label = { Text("HTTPS Site URL (https://example.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("wp_site_url_input")
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("WordPress Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("wp_username_input")
                        )
                        OutlinedTextField(
                            value = appPassword,
                            onValueChange = { appPassword = it },
                            label = { Text("Application Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("wp_app_password_input")
                        )
                        OutlinedTextField(
                            value = seoEndpointPath,
                            onValueChange = { seoEndpointPath = it },
                            label = { Text("Optional Custom SEO REST Path (e.g. wp-json/seo-studio/v1/meta)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.connectWordPressSite(
                                    siteName = siteName,
                                    siteUrl = siteUrl,
                                    username = username,
                                    applicationPassword = appPassword,
                                    seoEndpointPath = seoEndpointPath
                                )
                                appPassword = ""
                            },
                            enabled = !state.isBusy && siteUrl.isNotBlank() && username.isNotBlank() && appPassword.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("wp_connect_button")
                        ) {
                            if (state.isBusy) CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            else Text("Test & Connect WordPress Site")
                        }
                    }
                }
            }

            if (state.wordPressAccounts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Language,
                        title = "No WordPress Sites Connected",
                        message = "Add one or more WordPress websites using HTTPS Application Passwords (stored encrypted via Android Keystore)."
                    )
                }
            } else {
                items(state.wordPressAccounts, key = { it.id }) { acct ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(acct.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text("${acct.baseUrl} • User: ${acct.emailOrUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row {
                                    IconButton(onClick = { viewModel.testWordPressSite(acct.id) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Test Connection & Sync Taxonomy")
                                    }
                                    IconButton(onClick = { revokeAccountId = acct.id }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Revoke Credentials")
                                    }
                                }
                            }
                            OutlinedButton(onClick = { viewModel.inspectWordPressPosts(acct.id) }) {
                                Text("Fetch Existing Posts")
                            }
                        }
                    }
                }
            }

            if (state.inspectedWpPosts.isNotEmpty()) {
                item { Text("Recent WordPress Posts", style = MaterialTheme.typography.titleMedium) }
                items(state.inspectedWpPosts, key = { it.id }) { post ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(post.title?.rendered ?: "(Untitled)", style = MaterialTheme.typography.titleSmall)
                            Text("Status: ${post.status ?: "unknown"} • ID: ${post.id}", style = MaterialTheme.typography.bodySmall)
                            if (!post.link.isNullOrBlank()) {
                                Text(post.link, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    revokeAccountId?.let { id ->
        ConfirmationDialog(
            title = "Revoke WordPress Credentials?",
            message = "This removes the encrypted Application Password and site configuration from SEO Studio.",
            confirmText = "Revoke",
            isDestructive = true,
            onConfirm = {
                viewModel.revokeAccount(id)
                revokeAccountId = null
            },
            onDismiss = { revokeAccountId = null }
        )
    }
}
