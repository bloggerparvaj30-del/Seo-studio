package com.example.feature.accounts

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.domain.model.PlatformType
import java.security.MessageDigest

@Suppress("DEPRECATION")
private fun readAppSigningSha1(context: Context): String {
    return runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return "Unavailable"
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrDefault("Unavailable")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BloggerAccountsScreen(
    onBack: () -> Unit,
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val appSha1 = remember(context) { readAppSigningSha1(context) }
    var clientIdInput by remember(state.bloggerClientId) { mutableStateOf(state.bloggerClientId) }
    var revokeAccountId by remember { mutableStateOf<String?>(null) }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = viewModel.bloggerAuthManager
                    .getPlayServicesAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    viewModel.connectWithGooglePlayAccessToken(token)
                } else {
                    viewModel.reportError("No access token returned by Google Authorization.")
                }
            }.onFailure { err ->
                viewModel.reportError(err.message ?: "Google authorization failed.")
            }
        } else {
            viewModel.reportError(
                "Google Play Authorization cancelled or rejected (code=${result.resultCode}). " +
                    "Ensure Blogger API v3 is enabled, your Gmail is a Test User in Google Auth Platform > Audience, " +
                    "and your Android OAuth Client uses this APK's SHA-1: $appSha1"
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Blogger Accounts (OAuth 2.0)") },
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
                        Text("Connect Google Blogger", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Uses Blogger API v3 scope (https://www.googleapis.com/auth/blogger). Tokens are encrypted with Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val req = viewModel.bloggerAuthManager.buildAuthorizationRequest()
                                viewModel.bloggerAuthManager
                                    .getPlayServicesAuthorizationClient(context)
                                    .authorize(req)
                                    .addOnSuccessListener { authResult ->
                                        if (authResult.hasResolution() && authResult.pendingIntent != null) {
                                            authLauncher.launch(
                                                IntentSenderRequest.Builder(authResult.pendingIntent!!.intentSender).build()
                                            )
                                        } else if (!authResult.accessToken.isNullOrBlank()) {
                                            viewModel.connectWithGooglePlayAccessToken(authResult.accessToken!!)
                                        }
                                    }
                                    .addOnFailureListener { err ->
                                        viewModel.reportError("Google Play Auth unavailable (${err.message}). Use OAuth PKCE Client ID below.")
                                    }
                            },
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("blogger_play_auth_button")
                        ) {
                            if (state.isBusy) CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            else Text("Sign In with Google (Play Authorization)")
                        }

                        OutlinedTextField(
                            value = clientIdInput,
                            onValueChange = { clientIdInput = it },
                            label = { Text("Custom OAuth 2.0 Client ID (PKCE Browser Flow)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { viewModel.startPkceLogin(context, clientIdInput) },
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("blogger_pkce_auth_button")
                        ) {
                            Text("Authorize via OAuth 2.0 PKCE Browser")
                        }
                    }
                }
            }

            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("OAuth Setup Info (This APK)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Package: ${context.packageName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SHA-1: $appSha1",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(appSha1))
                                Toast.makeText(context, "SHA-1 copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy SHA-1")
                            }
                        }
                        Text(
                            text = "Checklist in Google Cloud Console:\n1. Enable Blogger API v3 in APIs & Services > Library.\n2. Add your Gmail under Google Auth Platform > Audience > Test Users.\n3. Add this SHA-1 to your Android OAuth Client (or use a Client ID with custom URI scheme enabled).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.bloggerAccounts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.RssFeed,
                        title = "No Blogger Accounts Connected",
                        message = "Authorize a Google account above to discover your Blogger blogs and publish directly."
                    )
                }
            } else {
                items(state.bloggerAccounts, key = { it.id }) { acct ->
                    val blogs = state.destinations.filter { it.accountId == acct.id && it.platform == PlatformType.BLOGGER }
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(acct.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(acct.emailOrUsername, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row {
                                    IconButton(onClick = { viewModel.refreshBloggerBlogs(acct.id) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Discover Blogs")
                                    }
                                    IconButton(onClick = { revokeAccountId = acct.id }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Revoke")
                                    }
                                }
                            }
                            blogs.forEach { blog ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("• ${blog.blogName}", style = MaterialTheme.typography.bodyMedium)
                                        Text(blog.blogUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedButton(onClick = { viewModel.inspectBloggerPosts(acct.id, blog.remoteBlogId) }) {
                                        Text("Posts")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.inspectedBloggerPosts.isNotEmpty()) {
                item { Text("Recent Blogger Posts", style = MaterialTheme.typography.titleMedium) }
                items(state.inspectedBloggerPosts, key = { it.id }) { post ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(post.title ?: "(Untitled)", style = MaterialTheme.typography.titleSmall)
                            Text("Status: ${post.status ?: "LIVE"} • ID: ${post.id}", style = MaterialTheme.typography.bodySmall)
                            if (!post.url.isNullOrBlank()) {
                                Text(post.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    revokeAccountId?.let { id ->
        ConfirmationDialog(
            title = "Disconnect Blogger Account?",
            message = "This deletes the encrypted OAuth token and blog destinations from this device.",
            confirmText = "Disconnect",
            isDestructive = true,
            onConfirm = {
                viewModel.revokeAccount(id)
                revokeAccountId = null
            },
            onDismiss = { revokeAccountId = null }
        )
    }
}
