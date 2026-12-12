package com.example.data.remote.blogger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import com.example.core.security.BloggerOAuthToken
import com.example.core.security.CredentialVault
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

data class PendingPkceSession(
    val codeVerifier: String,
    val state: String,
    val clientId: String
)

@Singleton
class BloggerAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bloggerApiService: BloggerApiService,
    private val credentialVault: CredentialVault
) {
    companion object {
        const val BLOGGER_SCOPE = "https://www.googleapis.com/auth/blogger"
        const val REDIRECT_URI = "com.aistudio.seostudio.kxzqvm:/oauth2redirect"
    }

    private val pkcePrefs by lazy {
        context.getSharedPreferences("blogger_pkce_state", Context.MODE_PRIVATE)
    }

    private var pendingPkce: PendingPkceSession? = null

    private val _incomingOAuthCode = MutableStateFlow<Pair<String, String>?>(null)
    val incomingOAuthCode: StateFlow<Pair<String, String>?> = _incomingOAuthCode.asStateFlow()

    private val _incomingOAuthError = MutableStateFlow<String?>(null)
    val incomingOAuthError: StateFlow<String?> = _incomingOAuthError.asStateFlow()

    fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(BLOGGER_SCOPE),
                    Scope("https://www.googleapis.com/auth/userinfo.email"),
                    Scope("https://www.googleapis.com/auth/userinfo.profile")
                )
            )
            .build()
    }

    fun getPlayServicesAuthorizationClient(activityContext: Context) =
        Identity.getAuthorizationClient(activityContext)

    fun launchPkceBrowserFlow(activityContext: Context, clientId: String): Result<Unit> {
        val trimmed = clientId.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Enter a Google OAuth 2.0 Client ID first or use Google Play Services Sign-In.")
            )
        }
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = generateCodeVerifier().take(24)
        val session = PendingPkceSession(verifier, state, trimmed)
        pendingPkce = session
        pkcePrefs.edit()
            .putString("verifier", verifier)
            .putString("state", state)
            .putString("clientId", trimmed)
            .apply()

        val authUri = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", trimmed)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", "$BLOGGER_SCOPE https://www.googleapis.com/auth/userinfo.email https://www.googleapis.com/auth/userinfo.profile")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("state", state)
            .build()

        return runCatching {
            val customTabs = CustomTabsIntent.Builder().build()
            if (activityContext !is android.app.Activity) {
                customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            customTabs.launchUrl(activityContext, authUri)
        }.recoverCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, authUri).apply {
                if (activityContext !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            activityContext.startActivity(viewIntent)
        }
    }

    fun handleRedirectIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "com.aistudio.seostudio.kxzqvm") return
        val isOAuthRedirect = data.host == "oauth2redirect" || data.path == "/oauth2redirect"
        if (!isOAuthRedirect) return

        val oauthError = data.getQueryParameter("error")
        if (!oauthError.isNullOrBlank()) {
            val desc = data.getQueryParameter("error_description").orEmpty()
            _incomingOAuthError.value = if (desc.isNotBlank()) "$oauthError: $desc" else oauthError
            return
        }

        val code = data.getQueryParameter("code")
        val state = data.getQueryParameter("state").orEmpty()
        if (!code.isNullOrBlank()) {
            _incomingOAuthCode.value = code to state
        }
    }

    fun clearIncomingOAuthCode() {
        _incomingOAuthCode.value = null
    }

    fun clearIncomingOAuthError() {
        _incomingOAuthError.value = null
    }

    private fun restorePendingPkce(): PendingPkceSession? {
        pendingPkce?.let { return it }
        val verifier = pkcePrefs.getString("verifier", null)
        val state = pkcePrefs.getString("state", null)
        val clientId = pkcePrefs.getString("clientId", null)
        if (!verifier.isNullOrBlank() && !state.isNullOrBlank() && !clientId.isNullOrBlank()) {
            return PendingPkceSession(verifier, state, clientId).also { pendingPkce = it }
        }
        return null
    }

    suspend fun exchangePendingCode(code: String, state: String): Result<BloggerOAuthToken> {
        val session = restorePendingPkce()
            ?: return Result.failure(IllegalStateException("No pending OAuth PKCE session found. Please tap Authorize again."))
        if (session.state != state && state.isNotEmpty()) {
            return Result.failure(SecurityException("OAuth state verification failed."))
        }
        return runCatching {
            val response = bloggerApiService.exchangeAuthCode(
                code = code,
                clientId = session.clientId,
                redirectUri = REDIRECT_URI,
                codeVerifier = session.codeVerifier
            )
            if (!response.isSuccessful || response.body() == null) {
                val errDetail = response.errorBody()?.string()?.take(240).orEmpty()
                val suffix = if (errDetail.isNotBlank()) " — $errDetail" else ""
                throw IllegalStateException("Token exchange failed (HTTP ${response.code()}$suffix)")
            }
            val body = response.body()!!
            pendingPkce = null
            pkcePrefs.edit().clear().apply()
            BloggerOAuthToken(
                accessToken = body.accessToken,
                refreshToken = body.refreshToken,
                expiresAtEpochMs = System.currentTimeMillis() + (body.expiresIn * 1000L),
                clientId = session.clientId
            )
        }
    }

    suspend fun getValidAccessToken(accountId: String): String? {
        val token = credentialVault.getBloggerToken(accountId) ?: return null
        if (!token.isExpired()) return token.accessToken

        val refreshToken = token.refreshToken
        if (refreshToken.isNullOrBlank() || token.clientId.isBlank()) {
            return token.accessToken
        }

        val refreshed = runCatching {
            val response = bloggerApiService.refreshAccessToken(
                refreshToken = refreshToken,
                clientId = token.clientId
            )
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val updated = token.copy(
                    accessToken = dto.accessToken,
                    refreshToken = dto.refreshToken ?: refreshToken,
                    expiresAtEpochMs = System.currentTimeMillis() + (dto.expiresIn * 1000L)
                )
                credentialVault.saveBloggerToken(accountId, updated)
                updated.accessToken
            } else {
                null
            }
        }.getOrNull()

        return refreshed ?: token.accessToken
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
