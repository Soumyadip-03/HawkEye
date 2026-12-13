package com.soumyadip.hawkeye.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.soumyadip.hawkeye.classifier.ClassifierConfigRepository
import com.soumyadip.hawkeye.listener.NotificationListener
import com.soumyadip.hawkeye.navigation.ContactMappingRepository
import com.soumyadip.hawkeye.receiver.BatteryOptimizationHelper
import com.soumyadip.hawkeye.retention.DatabaseSizeCalculator
import com.soumyadip.hawkeye.retention.RetentionManager
import com.soumyadip.hawkeye.ui.theme.AppTheme
import com.soumyadip.hawkeye.ui.theme.StatusGreen
import com.soumyadip.hawkeye.ui.theme.StatusWarning
import com.soumyadip.hawkeye.backup.BackupManager
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    currentTheme: AppTheme,
    onThemeChanged: (AppTheme) -> Unit,
    onNavigateBack: () -> Unit,
    onSelectRingtone: () -> Unit,
    onClearAllMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configRepo = remember { ClassifierConfigRepository(context) }
    val contactRepo = remember { ContactMappingRepository(context) }

    var config by remember { mutableStateOf(configRepo.getConfig()) }
    var dbSizeText by remember { mutableStateOf("Calculating...") }
    var showClearAllDialog by remember { mutableStateOf(value = false) }

    var customKeywordsText by remember { mutableStateOf(config.customKeywords.joinToString(", ")) }
    var heuristicsEnabled by remember { mutableStateOf(config.enableTextHeuristics) }
    var selectedRetentionDays by remember { mutableIntStateOf(config.retentionDays) }

    var newSenderName by remember { mutableStateOf("") }
    var newPhoneNumber by remember { mutableStateOf("") }
    var mappedContacts by remember { mutableStateOf(contactRepo.getAllMappings()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isBatteryIgnored by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }
    var isListenerActive by remember {
        mutableStateOf(NotificationListener.isListenerConnected)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
                isListenerActive = NotificationListener.isListenerConnected
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        dbSizeText = DatabaseSizeCalculator.calculateFormattedSize(context)
    }

    var showBackupDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showMappingsDialog by remember { mutableStateOf(false) }
    var showDeviceGuideDialog by remember { mutableStateOf(false) }

    if (showDeviceGuideDialog) {
        AlertDialog(
            onDismissRequest = { showDeviceGuideDialog = false },
            title = { Text("📱 Device Setup Guide", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Aggressive battery savers (realme UI, ColorOS, MIUI, OxygenOS) may stop HawkEye from receiving background alerts when your screen is off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Recommended Steps:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "1. Enable 'Auto-launch' for HawkEye in Settings ➔ Apps ➔ Auto-launch.\n" +
                                "2. Set Battery Usage to 'Unrestricted' or 'Allow background activity'.\n" +
                                "3. Lock HawkEye in your Recent Apps / Overview screen so the OS won't kill it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeviceGuideDialog = false }) {
                    Text("Got It")
                }
            },
        )
    }

    if (showMappingsDialog) {
        AlertDialog(
            onDismissRequest = { showMappingsDialog = false },
            title = { Text("Saved Contact Mappings", fontWeight = FontWeight.Bold) },
            text = {
                if (mappedContacts.isEmpty()) {
                    Text(
                        text = "No contact mappings saved yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        mappedContacts.forEach { (name, phone) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        contactRepo.removeContactMapping(name)
                                        mappedContacts = contactRepo.getAllMappings()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Mapping",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMappingsDialog = false }) {
                    Text("Close")
                }
            },
        )
    }
    
    if (showBackupDialog) {
        BackupDialog(
            onDismiss = { showBackupDialog = false },
            onBackupRequested = { password, uri ->
                showBackupDialog = false
                coroutineScope.launch {
                    val result = BackupManager.createBackup(context, password, uri)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Backup exported successfully.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Failed to create backup: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showRestoreDialog) {
        RestoreDialog(
            onDismiss = { showRestoreDialog = false },
            onRestoreRequested = { password, uri ->
                showRestoreDialog = false
                coroutineScope.launch {
                    val result = BackupManager.restoreBackup(context, password, uri)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Backup restored successfully.", Toast.LENGTH_LONG).show()
                        dbSizeText = DatabaseSizeCalculator.calculateFormattedSize(context)
                    } else {
                        Toast.makeText(context, "Failed to restore backup: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Delete All Messages?") },
            text = { Text("This will permanently erase all saved urgent messages from your encrypted database. This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllMessages()
                        showClearAllDialog = false
                        coroutineScope.launch {
                            dbSizeText = DatabaseSizeCalculator.calculateFormattedSize(context)
                        }
                    },
                ) {
                    Text("Delete All", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "App Appearance & Theme",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Toggle visual theme:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        ThemeSegmentedCapsule(
                            currentTheme = currentTheme,
                            onThemeSelected = onThemeChanged,
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Background Reliability",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Overall Status Banner
                        val bannerBgColor = when {
                            !isListenerActive -> MaterialTheme.colorScheme.errorContainer
                            !isBatteryIgnored -> StatusWarning.copy(alpha = 0.15f)
                            else -> StatusGreen.copy(alpha = 0.15f)
                        }
                        val bannerBorderColor = when {
                            !isListenerActive -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            !isBatteryIgnored -> StatusWarning.copy(alpha = 0.5f)
                            else -> StatusGreen.copy(alpha = 0.5f)
                        }
                        val bannerTextColor = when {
                            !isListenerActive -> MaterialTheme.colorScheme.onErrorContainer
                            !isBatteryIgnored -> StatusWarning
                            else -> StatusGreen
                        }
                        val bannerTitle = when {
                            !isListenerActive -> "Listener Disconnected"
                            !isBatteryIgnored -> "Alerts May Be Delayed"
                            else -> "Background Alerts Active"
                        }
                        val bannerSubtitle = when {
                            !isListenerActive -> "HawkEye cannot capture incoming notifications. Tap Reconnect."
                            !isBatteryIgnored -> "Battery optimization is active. Set to Unrestricted to prevent delays."
                            else -> "HawkEye is fully configured to catch urgent alerts instantly."
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = bannerBgColor,
                            border = BorderStroke(1.dp, bannerBorderColor),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerTextColor,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = bannerSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Status Row 1: Notification Listener
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notification Listener",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isListenerActive) StatusGreen.copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer,
                                    border = BorderStroke(1.dp, if (isListenerActive) StatusGreen else MaterialTheme.colorScheme.error),
                                ) {
                                    Text(
                                        text = if (isListenerActive) "Connected" else "Disconnected",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isListenerActive) StatusGreen else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                if (!isListenerActive) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    TextButton(
                                        onClick = { NotificationListener.requestReconnect(context) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("Reconnect", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Status Row 2: Battery Usage
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Battery Usage",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isBatteryIgnored) StatusGreen.copy(alpha = 0.15f) else StatusWarning.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, if (isBatteryIgnored) StatusGreen else StatusWarning),
                                ) {
                                    Text(
                                        text = if (isBatteryIgnored) "Unrestricted" else "Optimized",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isBatteryIgnored) StatusGreen else StatusWarning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                if (!isBatteryIgnored) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    TextButton(
                                        onClick = {
                                            val intent = BatteryOptimizationHelper.openBatterySettingsIntent(context)
                                            try {
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "Opening battery settings failed", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("Fix", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Device Guide Button
                        OutlinedButton(
                            onClick = { showDeviceGuideDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = "📱 Device Setup Guide (realme / Xiaomi / Oppo)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Database Security & Storage",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Status: Encrypted at Rest (SQLCipher 256-bit AES)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Storage Used: $dbSizeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = { showClearAllDialog = true },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = "Clear All Messages",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Backup & Restore",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Securely export your encrypted database or restore a previous backup. Keep your password safe!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showBackupDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Export Backup", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = { showRestoreDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Restore Data", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Alert Ringtone",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedButton(
                            onClick = onSelectRingtone,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = "🔔 Ringtone",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Urgency Keywords & Text Heuristics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customKeywordsText,
                            onValueChange = {
                                customKeywordsText = it
                                val newKeywords = it.split(",").asSequence().map { kw -> kw.trim() }.filter { kw -> kw.isNotBlank() }.toSet()
                                config = config.copy(customKeywords = newKeywords)
                                configRepo.saveConfig(config)
                            },
                            label = { Text("Custom Keywords (comma separated)") },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Text Heuristics", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Detect !! exclamations & 70%+ uppercase text",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = heuristicsEnabled,
                                onCheckedChange = { enabled ->
                                    heuristicsEnabled = enabled
                                    config = config.copy(enableTextHeuristics = enabled)
                                    configRepo.saveConfig(config)
                                },
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Auto-Retention Cleanup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Automatically delete messages older than the selected retention period via WorkManager.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val retentionOptions = listOf(7, 30, 60, 90, 0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            retentionOptions.forEach { days ->
                                val label = if (days == 0) "Never" else "${days}d"
                                val isSelected = (selectedRetentionDays == days)
                                OutlinedButton(
                                    onClick = {
                                        selectedRetentionDays = days
                                        config = config.copy(retentionDays = days)
                                        configRepo.saveConfig(config)
                                        if (days > 0) {
                                            RetentionManager.scheduleCleanupWorker(context)
                                        } else {
                                            RetentionManager.cancelCleanupWorker(context)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(4.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Contact Phone Mappings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Map sender display names to verified phone numbers so tapping Open launches WhatsApp chat directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = newSenderName,
                            onValueChange = { newSenderName = it },
                            label = { Text("Sender Name (e.g. John)") },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = newPhoneNumber,
                            onValueChange = { newPhoneNumber = it },
                            label = { Text("Phone Number (e.g. +919876543210)") },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { showMappingsDialog = true },
                            ) {
                                Text("Show List")
                            }

                            Button(
                                onClick = {
                                    if (newSenderName.isNotBlank() && newPhoneNumber.isNotBlank()) {
                                        contactRepo.saveContactMapping(newSenderName, newPhoneNumber)
                                        mappedContacts = contactRepo.getAllMappings()
                                        newSenderName = ""
                                        newPhoneNumber = ""
                                        Toast.makeText(context, "Mapping saved", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) {
                                Text("Save Mapping")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSegmentedCapsule(
    currentTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        AppTheme.DARK to "Dark",
        AppTheme.LIGHT to "Light",
        AppTheme.SYSTEM to "System",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (theme, label) ->
                val isSelected = (currentTheme == theme)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onThemeSelected(theme) },
                    shape = CircleShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
