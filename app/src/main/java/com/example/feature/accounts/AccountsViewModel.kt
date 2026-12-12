package com.example.feature.accounts

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.security.BloggerOAuthToken
import com.example.data.remote.blogger.BloggerAuthManager
import com.example.data.remote.blogger.BloggerPostDto
import com.example.data.remote.wordpress.WpPostDto
import com.example.data.repository.AccountRepository
import com.example.domain.model.BlogAccount
import com.example.domain.model.BlogDestination
import com.example.domain.model.PlatformType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountsUiState(
    val bloggerAccounts: List<BlogAccount> = emptyList(),
    val wordPressAccounts: List<BlogAccount> = emptyList(),
    val destinations: List<BlogDestination> = emptyList(),
    val bloggerClientId: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val inspectedBloggerPosts: List<BloggerPostDto> = emptyList(),
    val inspectedWpPosts: List<WpPostDto> = emptyList()
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    val bloggerAuthManager: BloggerAuthManager,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val busyFlow = MutableStateFlow(false)
    private val msgFlow = MutableStateFlow<String?>(null)
    private val bloggerPostsFlow = MutableStateFlow<List<BloggerPostDto>>(emptyList())
    private val wpPostsFlow = MutableStateFlow<List<WpPostDto>>(emptyList())

    init {
        viewModelScope.launch {
            bloggerAuthManager.incomingOAuthCode.collect { pair ->
                if (pair != null) {
                    val (code, state) = pair
                    bloggerAuthManager.clearIncomingOAuthCode()
                    completePkceCodeExchange(code, state)
                }
            }
        }
        viewModelScope.launch {
            bloggerAuthManager.incomingOAuthError.collect { err ->
                if (!err.isNullOrBlank()) {
                    bloggerAuthManager.clearIncomingOAuthError()
                    msgFlow.value = "Google OAuth error: $err"
                }
            }
        }
    }

    val uiState: StateFlow<AccountsUiState> = combine(
        accountRepository.observeAllAccounts(),
        accountRepository.observeAllDestinations(),
        preferencesRepository.preferences,
        busyFlow,
        combine(msgFlow, bloggerPostsFlow, wpPostsFlow) { m, bp, wp -> Triple(m, bp, wp) }
    ) { accounts, dests, prefs, busy, extra ->
        AccountsUiState(
            bloggerAccounts = accounts.filter { it.platform == PlatformType.BLOGGER },
            wordPressAccounts = accounts.filter { it.platform == PlatformType.WORDPRESS },
            destinations = dests,
            bloggerClientId = prefs.bloggerOAuthClientId,
            isBusy = busy,
            statusMessage = extra.first,
            inspectedBloggerPosts = extra.second,
            inspectedWpPosts = extra.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun saveBloggerClientId(clientId: String) {
        viewModelScope.launch {
            preferencesRepository.setBloggerOAuthClientId(clientId)
            msgFlow.value = "Saved Google OAuth Client ID."
        }
    }

    fun startPkceLogin(activityContext: Context, clientId: String) {
        viewModelScope.launch {
            preferencesRepository.setBloggerOAuthClientId(clientId)
            val launched = bloggerAuthManager.launchPkceBrowserFlow(activityContext, clientId)
            launched.onFailure { err ->
                msgFlow.value = err.message ?: "Unable to launch OAuth flow."
            }
        }
    }

    private fun completePkceCodeExchange(code: String, state: String) {
        viewModelScope.launch {
            busyFlow.value = true
            val tokenRes = bloggerAuthManager.exchangePendingCode(code, state)
            tokenRes.onSuccess { token ->
                val blogsRes = accountRepository.connectBloggerAccountWithToken(token)
                blogsRes.onSuccess { blogs ->
                    msgFlow.value = "Connected Blogger account (${blogs.size} blog(s) discovered)."
                }.onFailure { err ->
                    msgFlow.value = err.message ?: "Connected token, but blog discovery failed."
                }
            }.onFailure { err ->
                msgFlow.value = err.message ?: "OAuth token exchange failed."
            }
            busyFlow.value = false
        }
    }

    fun connectWithGooglePlayAccessToken(accessToken: String) {
        viewModelScope.launch {
            busyFlow.value = true
            val res = accountRepository.connectBloggerAccountWithToken(
                BloggerOAuthToken(accessToken = accessToken)
            )
            res.onSuccess { blogs ->
                msgFlow.value = "Connected Google Blogger (${blogs.size} blog(s))."
            }.onFailure { err ->
                msgFlow.value = err.message ?: "Blogger connection failed."
            }
            busyFlow.value = false
        }
    }

    fun refreshBloggerBlogs(accountId: String) {
        viewModelScope.launch {
            busyFlow.value = true
            accountRepository.refreshBloggerBlogs(accountId)
                .onSuccess { msgFlow.value = "Refreshed ${it.size} Blogger blog(s)." }
                .onFailure { msgFlow.value = it.message ?: "Refresh failed." }
            busyFlow.value = false
        }
    }

    fun inspectBloggerPosts(accountId: String, remoteBlogId: String) {
        viewModelScope.launch {
            busyFlow.value = true
            accountRepository.fetchBloggerPosts(accountId, remoteBlogId)
                .onSuccess {
                    bloggerPostsFlow.value = it
                    msgFlow.value = "Fetched ${it.size} post(s) from Blogger."
                }
                .onFailure { msgFlow.value = it.message ?: "Failed to fetch posts." }
            busyFlow.value = false
        }
    }

    fun connectWordPressSite(
        siteName: String,
        siteUrl: String,
        username: String,
        applicationPassword: String,
        seoEndpointPath: String
    ) {
        viewModelScope.launch {
            busyFlow.value = true
            accountRepository.connectWordPressSite(
                siteName = siteName,
                siteUrl = siteUrl,
                username = username,
                applicationPassword = applicationPassword,
                seoEndpointPath = seoEndpointPath
            ).onSuccess { dest ->
                msgFlow.value = "Connected ${dest.blogName} and synced categories/tags."
            }.onFailure { err ->
                msgFlow.value = err.message ?: "WordPress connection failed."
            }
            busyFlow.value = false
        }
    }

    fun testWordPressSite(accountId: String) {
        viewModelScope.launch {
            busyFlow.value = true
            accountRepository.testAndRefreshWordPressSite(accountId)
                .onSuccess { msgFlow.value = it }
                .onFailure { msgFlow.value = it.message ?: "Connection test failed." }
            busyFlow.value = false
        }
    }

    fun inspectWordPressPosts(accountId: String) {
        viewModelScope.launch {
            busyFlow.value = true
            accountRepository.fetchWordPressPosts(accountId)
                .onSuccess {
                    wpPostsFlow.value = it
                    msgFlow.value = "Fetched ${it.size} post(s) from WordPress."
                }
                .onFailure { msgFlow.value = it.message ?: "Failed to fetch WordPress posts." }
            busyFlow.value = false
        }
    }

    fun revokeAccount(accountId: String) {
        viewModelScope.launch {
            accountRepository.disconnectAndRevokeAccount(accountId)
            msgFlow.value = "Account disconnected and encrypted credentials revoked."
        }
    }

    fun reportError(message: String) {
        msgFlow.value = message
    }
}
