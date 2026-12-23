package com.perfectpdf.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.perfectpdf.app.core.data.datastore.AppPreferences
import com.perfectpdf.app.core.ui.theme.PerfectPdfTheme
import com.perfectpdf.app.navigation.AppRoute
import com.perfectpdf.app.navigation.PerfectPdfNavHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val pendingOpenDocId = MutableStateFlow<Long?>(null)
    private var isLocked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as PerfectPdfApp).container
        handleIncomingIntent(intent, container)

        lifecycleScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            isLocked = container.appLockController.shouldLockOnResume(
                appLockEnabled = prefs.appLockEnabled,
                timeoutMs = prefs.appLockTimeoutMs
            )
        }

        setContent {
            val preferences by container.preferencesRepository.preferencesFlow.collectAsState(
                initial = AppPreferences()
            )
            val navController = rememberNavController()
            val openDocId by pendingOpenDocId.collectAsState()

            LaunchedEffect(openDocId, isLocked) {
                if (isLocked) return@LaunchedEffect
                val id = openDocId ?: return@LaunchedEffect
                navController.navigate(AppRoute.Reader.create(id)) {
                    launchSingleTop = true
                }
                pendingOpenDocId.value = null
            }

            PerfectPdfTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.dynamicColor
            ) {
                if (isLocked && preferences.appLockEnabled) {
                    BiometricLockGate(
                        onUnlocked = {
                            container.appLockController.onUnlocked()
                            isLocked = false
                        }
                    )
                } else {
                    PerfectPdfNavHost(
                        navController = navController,
                        container = container,
                        preferences = preferences
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as PerfectPdfApp).container.appLockController.onAppBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        val container = (application as PerfectPdfApp).container
        lifecycleScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            if (container.appLockController.shouldLockOnResume(prefs.appLockEnabled, prefs.appLockTimeoutMs)) {
                isLocked = true
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as PerfectPdfApp).container
        handleIncomingIntent(intent, container)
    }

    private fun handleIncomingIntent(intent: Intent?, container: com.perfectpdf.app.core.di.AppContainer) {
        if (intent == null) return
        val action = intent.action ?: return
        val mime = intent.type.orEmpty()

        when (action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                lifecycleScope.launch {
                    container.documentRepository.importPdf(uri)
                        .onSuccess { doc -> pendingOpenDocId.value = doc.id }
                }
            }

            Intent.ACTION_SEND -> {
                val streamUri = extractStreamUri(intent) ?: return
                lifecycleScope.launch {
                    if (mime == "application/pdf") {
                        container.documentRepository.importPdf(streamUri)
                            .onSuccess { doc -> pendingOpenDocId.value = doc.id }
                    } else if (mime.startsWith("image/")) {
                        container.documentRepository.createPdfFromImages(listOf(streamUri))
                            .onSuccess { doc -> pendingOpenDocId.value = doc.id }
                    }
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                if (mime.startsWith("image/")) {
                    val uris = extractStreamUriList(intent)
                    if (uris.isNotEmpty()) {
                        lifecycleScope.launch {
                            container.documentRepository.createPdfFromImages(uris)
                                .onSuccess { doc -> pendingOpenDocId.value = doc.id }
                        }
                    }
                }
            }
        }
    }

    private fun extractStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun extractStreamUriList(intent: Intent): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
    }
}

@Composable
private fun BiometricLockGate(onUnlocked: () -> Unit) {
    var statusText by androidx.compose.runtime.remember {
        mutableStateOf("Verify your identity to access EZYpdfeasypdf")
    }

    val authLauncher = rememberAuthenticationLauncher { result ->
        when (result) {
            is AuthenticationResult.Success -> onUnlocked()
            is AuthenticationResult.Error -> {
                statusText = result.errString.toString().ifBlank { "Authentication cancelled. Tap Unlock to retry." }
            }
            else -> {
                statusText = "Not recognized. Try again."
            }
        }
    }

    val launchPrompt = {
        val request = AuthenticationRequest.biometricRequest(
            "Unlock EZYpdfeasypdf",
            AuthenticationRequest.Biometric.Fallback.DeviceCredential
        ) {
            setSubtitle("Use biometrics or device PIN/pattern")
        }
        authLauncher.launch(request)
    }

    LaunchedEffect(Unit) {
        runCatching { launchPrompt() }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("EZYpdfeasypdf is Locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { launchPrompt() }) {
                Text("Unlock")
            }
        }
    }
}
