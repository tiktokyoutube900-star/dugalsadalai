package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.data.AppLanguage
import com.example.data.ChatRepository
import com.example.data.GeminiAiService
import com.example.firebase.configureAppCheck
import com.example.ui.AuthScreen
import com.example.ui.ChatScreen
import com.example.ui.ChatViewModel
import com.example.ui.theme.DugaalSadaaliTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            DugaalSadaaliTheme {
                DugaalAppNavigation()
            }
        }
    }
}

@Composable
fun DugaalAppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var guestLanguage by remember { mutableStateOf(AppLanguage.SOMALI) }
    var attemptedSilentSignIn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!attemptedSilentSignIn && auth.currentUser == null) {
            attemptedSilentSignIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {},
                onUnauthenticated = {}
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            language = guestLanguage,
            onLanguageToggle = {
                guestLanguage = if (guestLanguage == AppLanguage.SOMALI) {
                    AppLanguage.ENGLISH
                } else {
                    AppLanguage.SOMALI
                }
            },
            onAuthSuccess = {}
        )
    } else {
        key(user.uid) {
            val chatViewModel: ChatViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        ChatViewModel(
                            repository = ChatRepository(db, auth),
                            aiService = GeminiAiService(),
                            currentUserId = user.uid,
                            userDisplayName = user.displayName.orEmpty(),
                            userEmail = user.email,
                            initialLanguage = guestLanguage
                        )
                    }
                }
            )
            ChatScreen(
                viewModel = chatViewModel,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email
            )
        }
    }
}
