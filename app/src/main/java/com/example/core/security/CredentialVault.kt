package com.example.core.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.credentialDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "seo_studio_secure_vault"
)

@Serializable
data class BloggerOAuthToken(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochMs: Long = 0L,
    val clientId: String = ""
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return expiresAtEpochMs > 0L && nowMs >= (expiresAtEpochMs - 60_000L)
    }
}

@Serializable
data class WordPressCredential(
    val username: String,
    val applicationPassword: String
)

interface CredentialVault {
    suspend fun saveBloggerToken(accountId: String, token: BloggerOAuthToken)
    suspend fun getBloggerToken(accountId: String): BloggerOAuthToken?
    suspend fun saveWordPressCredential(accountId: String, credential: WordPressCredential)
    suspend fun getWordPressCredential(accountId: String): WordPressCredential?
    suspend fun deleteCredential(accountId: String)
}

@Singleton
class EncryptedCredentialVault @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager
) : CredentialVault {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun saveBloggerToken(accountId: String, token: BloggerOAuthToken) {
        val serialized = json.encodeToString(token)
        val encrypted = cryptoManager.encrypt(serialized)
        context.credentialDataStore.edit { prefs ->
            prefs[stringPreferencesKey("blogger_$accountId")] = encrypted
        }
    }

    override suspend fun getBloggerToken(accountId: String): BloggerOAuthToken? {
        val prefs = context.credentialDataStore.data.first()
        val encrypted = prefs[stringPreferencesKey("blogger_$accountId")] ?: return null
        return runCatching {
            val decrypted = cryptoManager.decrypt(encrypted)
            json.decodeFromString<BloggerOAuthToken>(decrypted)
        }.getOrNull()
    }

    override suspend fun saveWordPressCredential(
        accountId: String,
        credential: WordPressCredential
    ) {
        val serialized = json.encodeToString(credential)
        val encrypted = cryptoManager.encrypt(serialized)
        context.credentialDataStore.edit { prefs ->
            prefs[stringPreferencesKey("wp_$accountId")] = encrypted
        }
    }

    override suspend fun getWordPressCredential(accountId: String): WordPressCredential? {
        val prefs = context.credentialDataStore.data.first()
        val encrypted = prefs[stringPreferencesKey("wp_$accountId")] ?: return null
        return runCatching {
            val decrypted = cryptoManager.decrypt(encrypted)
            json.decodeFromString<WordPressCredential>(decrypted)
        }.getOrNull()
    }

    override suspend fun deleteCredential(accountId: String) {
        context.credentialDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("blogger_$accountId"))
            prefs.remove(stringPreferencesKey("wp_$accountId"))
        }
    }
}
