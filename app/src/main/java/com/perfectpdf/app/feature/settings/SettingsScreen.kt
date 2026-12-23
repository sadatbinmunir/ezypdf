package com.perfectpdf.app.feature.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.R
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.datastore.AppPreferences
import com.perfectpdf.app.core.data.datastore.CompressionLevel
import com.perfectpdf.app.core.data.datastore.DefaultViewMode
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import com.perfectpdf.app.core.data.datastore.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultViewModeChange: (DefaultViewMode) -> Unit,
    onDefaultTintChange: (ReadingTintMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onDefaultCompressionChange: (CompressionLevel) -> Unit,
    onAppLockChange: (Boolean, Long) -> Unit,
    onClearCaches: suspend () -> Long
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val timeouts = listOf(
        0L to "Immediate",
        60_000L to "1 min",
        300_000L to "5 min"
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "100% On-Device • Zero Tracking",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "No INTERNET or AD_ID permission • Zero ads • Zero watermarks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            SettingsCard(title = "Appearance") {
                ThemeRow("Dark mode", preferences.themeMode == ThemeMode.DARK) { onThemeModeChange(ThemeMode.DARK) }
                ThemeRow("Light mode", preferences.themeMode == ThemeMode.LIGHT) { onThemeModeChange(ThemeMode.LIGHT) }
                ThemeRow("System default", preferences.themeMode == ThemeMode.SYSTEM) { onThemeModeChange(ThemeMode.SYSTEM) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic color (Material You)", style = MaterialTheme.typography.bodyLarge)
                            Text("Follow wallpaper accent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = preferences.dynamicColor, onCheckedChange = onDynamicColorChange)
                    }
                }
            }

            SettingsCard(title = "Reader Defaults") {
                Text("Default view mode", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        DefaultViewMode.VERTICAL to "Vertical",
                        DefaultViewMode.SINGLE_PAGE to "Single",
                        DefaultViewMode.HORIZONTAL to "Horiz.",
                        DefaultViewMode.REFLOW to "Reflow"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = preferences.defaultViewMode == mode,
                            onClick = { onDefaultViewModeChange(mode) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Default reading tint", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = preferences.defaultReadingTint == ReadingTintMode.ORIGINAL, onClick = { onDefaultTintChange(ReadingTintMode.ORIGINAL) }, label = { Text("Original") })
                    FilterChip(selected = preferences.defaultReadingTint == ReadingTintMode.NIGHT, onClick = { onDefaultTintChange(ReadingTintMode.NIGHT) }, label = { Text("Night") })
                    FilterChip(selected = preferences.defaultReadingTint == ReadingTintMode.SEPIA, onClick = { onDefaultTintChange(ReadingTintMode.SEPIA) }, label = { Text("Sepia") })
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Keep screen on while reading", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = preferences.keepScreenOn, onCheckedChange = onKeepScreenOnChange)
                }
            }

            SettingsCard(title = "Default Compression") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = preferences.defaultCompression == CompressionLevel.LOW, onClick = { onDefaultCompressionChange(CompressionLevel.LOW) }, label = { Text("Low") })
                    FilterChip(selected = preferences.defaultCompression == CompressionLevel.MEDIUM, onClick = { onDefaultCompressionChange(CompressionLevel.MEDIUM) }, label = { Text("Medium") })
                    FilterChip(selected = preferences.defaultCompression == CompressionLevel.HIGH, onClick = { onDefaultCompressionChange(CompressionLevel.HIGH) }, label = { Text("High") })
                }
            }

            SettingsCard(title = "Security (Biometric App Lock)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Lock with Biometrics / PIN", style = MaterialTheme.typography.bodyLarge)
                            Text("Uses device fingerprint, face, or screen lock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = preferences.appLockEnabled,
                        onCheckedChange = { enabled -> onAppLockChange(enabled, preferences.appLockTimeoutMs) }
                    )
                }
                if (preferences.appLockEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text("Auto-lock timeout", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        timeouts.forEach { (ms, label) ->
                            FilterChip(
                                selected = preferences.appLockTimeoutMs == ms,
                                onClick = { onAppLockChange(true, ms) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            SettingsCard(title = "Storage & Cache") {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val freed = onClearCaches()
                            snackbarHostState.showSnackbar("Cleared ${FileFormatters.formatFileSize(freed)} of cache files")
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Clear thumbnail & staging cache")
                }
            }

            SettingsCard(title = "About") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("${stringResource(R.string.app_name)} v1.0.0", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Built with Android PdfRenderer, PdfBox-Android, ML Kit bundled Latin OCR, CameraX & Jetpack Compose Material 3.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ThemeRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
