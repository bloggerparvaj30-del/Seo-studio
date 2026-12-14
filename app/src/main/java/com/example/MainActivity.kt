package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.preferences.UserPreferences
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.security.configureAppCheck
import com.example.data.remote.blogger.BloggerAuthManager
import com.example.feature.auth.AuthScreen
import com.example.feature.auth.signOutFromFirebase
import com.example.feature.navigation.SeoStudioAppShell
import com.example.ui.theme.SeoStudioTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var bloggerAuthManager: BloggerAuthManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        bloggerAuthManager.handleRedirectIntent(intent)

        setContent {
            val prefs by preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val isBengali = prefs.appLanguage.code == "bn"
            val scope = rememberCoroutineScope()
            val credentialManager = remember(this) { CredentialManager.create(this) }

            val isFirebaseInitialized = remember { FirebaseApp.getApps(this).isNotEmpty() }

            if (isFirebaseInitialized) {
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                SeoStudioTheme(themeMode = prefs.themeMode) {
                    val user = currentUser
                    if (user == null) {
                        AuthScreen(
                            isBengaliUi = isBengali,
                            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                        )
                    } else {
                        val uid = user.uid
                        key(uid) {
                            SeoStudioAppShell(
                                isBengaliUi = isBengali,
                                currentUserId = uid,
                                userEmail = user.email.orEmpty(),
                                userDisplayName = user.displayName.orEmpty(),
                                onSignOut = {
                                    signOutFromFirebase(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            } else {
                SeoStudioTheme(themeMode = prefs.themeMode) {
                    SeoStudioAppShell(
                        isBengaliUi = isBengali,
                        currentUserId = "",
                        userEmail = "",
                        userDisplayName = "",
                        onSignOut = {}
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bloggerAuthManager.handleRedirectIntent(intent)
    }
}
