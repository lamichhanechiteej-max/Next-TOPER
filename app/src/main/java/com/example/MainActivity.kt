package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppPrefs
import com.example.core.NetworkMonitor
import com.example.core.NotificationHelper
import com.example.core.StudyPreferences
import com.example.core.ThemeMode
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.local.NextStudyDatabase
import com.example.data.model.UiState
import com.example.data.repository.AiTutorRepository
import com.example.data.repository.AuthAndUserRepository
import com.example.data.repository.ChatAndNotificationRepository
import com.example.data.repository.ContentRepository
import com.example.data.repository.PaymentRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.theme.NextStudyTheme
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingPaymentUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute first before any Compose UI, ViewModel, or Firebase operation
        configureAppCheck(this, intent)
        NotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)

        enableEdgeToEdge()
        setContent {
            NextStudyRoot(
                pendingPaymentUri = pendingPaymentUri,
                onPaymentUriConsumed = { pendingPaymentUri = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "nextstudy" && data.host == "payment") {
            pendingPaymentUri = data
        }
    }
}

private fun FirebaseAuth.authStateFlow() = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}.distinctUntilChanged { old, new -> old?.uid == new?.uid }

@Composable
private fun NextStudyRoot(
    pendingPaymentUri: Uri?,
    onPaymentUriConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val preferences = remember { StudyPreferences(appContext) }
    val prefs by preferences.prefsFlow.collectAsStateWithLifecycle(initialValue = AppPrefs())
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val systemDark = isSystemInDarkTheme()
    val isDark = when (prefs.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var attemptedAutoSignIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!attemptedAutoSignIn && Firebase.auth.currentUser == null) {
            attemptedAutoSignIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    NextStudyTheme(darkTheme = isDark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    isDark = isDark,
                    onToggleTheme = {
                        val next = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                        scope.launch { preferences.setThemeMode(next) }
                    },
                    onAuthSuccess = {},
                )
            } else {
                key(user.uid) {
                    AuthenticatedAppContent(
                        firebaseUser = user,
                        preferences = preferences,
                        pendingPaymentUri = pendingPaymentUri,
                        onPaymentUriConsumed = onPaymentUriConsumed,
                        onSignOut = {
                            signOutUser(credentialManager, scope)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    firebaseUser: FirebaseUser,
    preferences: StudyPreferences,
    pendingPaymentUri: Uri?,
    onPaymentUriConsumed: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val uid = firebaseUser.uid

    // Named Firestore database bound explicitly at the factory boundary
    val databaseId = remember { appContext.getString(R.string.firestore_database_id) }
    val firestore = remember(databaseId) { FirebaseFirestore.getInstance(databaseId) }
    val offlineDb = remember { NextStudyDatabase.getInstance(appContext) }
    val networkMonitor = remember { NetworkMonitor(appContext) }

    val mainViewModel: MainViewModel = viewModel(
        key = "main_$uid",
        factory = viewModelFactory {
            addInitializer(MainViewModel::class) {
                val userRepo = AuthAndUserRepository(firestore)
                val contentRepo = ContentRepository(appContext, firestore, offlineDb.offlineDao())
                val paymentRepo = PaymentRepository(appContext, firestore)
                val chatRepo = ChatAndNotificationRepository(firestore)
                MainViewModel(
                    appContext = appContext,
                    currentUserId = uid,
                    firebaseUser = firebaseUser,
                    networkMonitor = networkMonitor,
                    preferences = preferences,
                    userRepo = userRepo,
                    contentRepo = contentRepo,
                    paymentRepo = paymentRepo,
                    chatRepo = chatRepo,
                )
            }
        },
    )

    val aiViewModel: AiAssistantViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            addInitializer(AiAssistantViewModel::class) {
                AiAssistantViewModel(
                    appContext = appContext,
                    userId = uid,
                    aiRepo = AiTutorRepository(firestore),
                )
            }
        },
    )

    LaunchedEffect(pendingPaymentUri) {
        if (pendingPaymentUri != null) {
            mainViewModel.handlePaymentCallbackUri(pendingPaymentUri)
            onPaymentUriConsumed()
        }
    }

    val profileState by mainViewModel.profileState.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Loading NEXT STUDY...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Could not load your profile", style = MaterialTheme.typography.titleLarge)
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = onSignOut) { Text("Back to Sign In") }
                }
            }
        }
        is UiState.Success -> {
            MainAppShell(
                userId = uid,
                profile = state.data,
                viewModel = mainViewModel,
                aiViewModel = aiViewModel,
                onSignOut = onSignOut,
            )
        }
    }
}
