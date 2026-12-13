package com.soumyadip.hawkeye.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.soumyadip.hawkeye.R
import com.soumyadip.hawkeye.classifier.ClassifierConfigRepository
import com.soumyadip.hawkeye.data.UrgentMessage
import com.soumyadip.hawkeye.navigation.MessageLauncher
import com.soumyadip.hawkeye.ui.theme.StatusGreen
import com.soumyadip.hawkeye.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ProviderTab(val displayName: String) {
    ALL("All"),
    WHATSAPP("WhatsApp"),
    GMAIL("Gmail"),
    MESSAGES("Messages");

    fun matches(messageProvider: String): Boolean {
        return when (this) {
            ALL -> true
            WHATSAPP -> ((messageProvider == "WhatsApp") || (messageProvider == "WhatsApp Business"))
            GMAIL -> messageProvider == "Gmail"
            MESSAGES -> messageProvider == "Google Messages"
        }
    }
}

enum class DateFilterOption(val label: String) {
    ALL_TIME("All Time"),
    LAST_24_HOURS("24 Hours"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days");

    fun matches(capturedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return when (this) {
            ALL_TIME -> true
            LAST_24_HOURS -> capturedAtMillis >= nowMillis - (24 * 60 * 60 * 1000L)
            LAST_7_DAYS -> capturedAtMillis >= nowMillis - (7 * 24 * 60 * 60 * 1000L)
            LAST_30_DAYS -> capturedAtMillis >= nowMillis - (30 * 24 * 60 * 60 * 1000L)
        }
    }
}

@Composable
fun NotebookScreen(
    isAccessGranted: Boolean,
    hasPostNotificationPermission: Boolean,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestPostNotificationPermission: () -> Unit,
    onOpenSettingsScreen: () -> Unit,
    viewModel: NotebookViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configRepo = remember { ClassifierConfigRepository(context) }
    var config by remember { mutableStateOf(configRepo.getConfig()) }

    val allMessages by viewModel.messages.collectAsState()
    val isDatabaseLocked by viewModel.isDatabaseLocked.collectAsState()
    val isKeyPermanentlyLost by viewModel.isKeyPermanentlyLost.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    var selectedTab by remember { mutableStateOf(ProviderTab.ALL) }
    var selectedDateFilter by remember { mutableStateOf(DateFilterOption.ALL_TIME) }
    var showClearReadDialog by remember { mutableStateOf(value = false) }
    var showFilterDialog by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }

    BackHandler(enabled = isSearchFocused) {
        focusManager.clearFocus()
    }

    if (showFilterDialog) {
        FilterDialog(
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            selectedDateFilter = selectedDateFilter,
            onDateFilterSelected = { selectedDateFilter = it },
            onResetFilters = {
                selectedTab = ProviderTab.ALL
                selectedDateFilter = DateFilterOption.ALL_TIME
            },
            onDismiss = { showFilterDialog = false },
        )
    }

    val filteredMessages = remember(allMessages, selectedTab, searchQuery, selectedDateFilter) {
        val now = System.currentTimeMillis()
        allMessages.filter { msg ->
            val matchesTab = selectedTab.matches(msg.provider)
            val matchesDate = selectedDateFilter.matches(msg.capturedAtMillis, now)
            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                val q = searchQuery.trim().lowercase()
                msg.senderName.lowercase().contains(q) ||
                        (msg.groupName?.lowercase()?.contains(q) == true) ||
                        msg.preview.lowercase().contains(q) ||
                        msg.fullText.lowercase().contains(q)
            }
            matchesTab && matchesDate && matchesSearch
        }
    }

    if (showClearReadDialog) {
        AlertDialog(
            onDismissRequest = { showClearReadDialog = false },
            title = { Text("Clear All Read Messages?") },
            text = { Text("This will permanently remove all read messages from your notebook.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearReadMessages()
                        showClearReadDialog = false
                    },
                ) {
                    Text("Clear Read", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearReadDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (isKeyPermanentlyLost) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Key Permanently Lost",
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Encryption Key Lost",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Your OS has permanently invalidated the master encryption key.\n" +
                                "To recover, you must perform a backup restore or clear app data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@Column
        }

        if (isDatabaseLocked) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Database Locked",
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Database is securely locked.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Please unlock your phone to view messages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { viewModel.retryLoadDatabase() }) {
                        Text("Retry")
                    }
                }
            }
            return@Column
        }

        HeaderBar(
            isAccessGranted = isAccessGranted,
            isListeningEnabled = config.isListeningEnabled,
            hasPostNotificationPermission = hasPostNotificationPermission,
            onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
            onRequestPostNotificationPermission = onRequestPostNotificationPermission,
            onOpenSettingsScreen = onOpenSettingsScreen,
            onClearReadClicked = { showClearReadDialog = true },
            onToggleListeningEnabled = {
                val updated = config.copy(isListeningEnabled = !config.isListeningEnabled)
                config = updated
                configRepo.saveConfig(updated)
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Search Bar with Leading Search Icon and Filter Icon
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = { Text("Search sender, group, text...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search Icon",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { viewModel.updateSearchQuery("") },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear Search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    val isFilterActive = (selectedTab != ProviderTab.ALL || selectedDateFilter != DateFilterOption.ALL_TIME)
                    IconButton(
                        onClick = { showFilterDialog = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Filter Messages",
                                tint = if (isFilterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            if (isFilterActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        .align(Alignment.TopEnd),
                                )
                            }
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isSearchFocused = it.isFocused },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )

        if (selectedTab != ProviderTab.ALL || selectedDateFilter != DateFilterOption.ALL_TIME) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val filterText = buildString {
                    if (selectedTab != ProviderTab.ALL) append(selectedTab.displayName)
                    if (selectedTab != ProviderTab.ALL && selectedDateFilter != DateFilterOption.ALL_TIME) append(" • ")
                    if (selectedDateFilter != DateFilterOption.ALL_TIME) append(selectedDateFilter.label)
                }
                Text(
                    text = "Filter: $filterText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = {
                        selectedTab = ProviderTab.ALL
                        selectedDateFilter = DateFilterOption.ALL_TIME
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredMessages.isEmpty()) {
            EmptyState(
                selectedTab = selectedTab,
                selectedDateFilter = selectedDateFilter,
                searchQuery = searchQuery,
                isAccessGranted = isAccessGranted,
                onOpenSettings = onOpenNotificationAccessSettings,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(
                    items = filteredMessages,
                    key = { msg -> msg.id },
                ) { message ->
                    MessageCard(
                        message = message,
                        onToggleRead = { viewModel.toggleReadStatus(message) },
                        onDelete = { viewModel.deleteMessage(message) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterDialog(
    selectedTab: ProviderTab,
    onTabSelected: (ProviderTab) -> Unit,
    selectedDateFilter: DateFilterOption,
    onDateFilterSelected: (DateFilterOption) -> Unit,
    onResetFilters: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Filter Messages",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column {
                    Text(
                        text = "Platform",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipGrid(
                        items = ProviderTab.entries,
                        selectedItem = selectedTab,
                        onItemSelected = onTabSelected,
                        labelMapper = { it.displayName },
                    )
                }

                Column {
                    Text(
                        text = "Time Period",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipGrid(
                        items = DateFilterOption.entries,
                        selectedItem = selectedDateFilter,
                        onItemSelected = onDateFilterSelected,
                        labelMapper = { it.label },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onResetFilters()
                },
            ) {
                Text("Reset All")
            }
        },
    )
}

@Composable
private fun <T> ChipGrid(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    labelMapper: (T) -> String,
    modifier: Modifier = Modifier,
) {
    val rows = items.chunked(3)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEach { item ->
                    val isSelected = (item == selectedItem)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onItemSelected(item) },
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        ),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = labelMapper(item),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (rowItems.size < 3) {
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderBar(
    isAccessGranted: Boolean,
    isListeningEnabled: Boolean,
    hasPostNotificationPermission: Boolean,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestPostNotificationPermission: () -> Unit,
    onOpenSettingsScreen: () -> Unit,
    onClearReadClicked: () -> Unit,
    onToggleListeningEnabled: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "HawkEye Logo",
                    modifier = Modifier.size(42.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "HawkEye",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                    Text(
                        text = "Encrypted Local Notebook",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClearReadClicked,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CleaningServices,
                        contentDescription = "Clear Read Messages",
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onOpenSettingsScreen,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        modifier = Modifier.size(20.dp),
                    )
                }

                val statusText = when {
                    !isAccessGranted -> "Off"
                    !isListeningEnabled -> "Paused"
                    else -> "Active"
                }

                val statusColor = when {
                    !isAccessGranted || !isListeningEnabled -> StatusWarning
                    else -> StatusGreen
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.15f),
                    border = BorderStroke(
                        1.dp,
                        statusColor.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier.clickable {
                        if (!isAccessGranted) {
                            onOpenNotificationAccessSettings()
                        } else {
                            onToggleListeningEnabled()
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = statusColor,
                                    shape = CircleShape,
                                ),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (!isAccessGranted) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Enable permission to capture messages",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenNotificationAccessSettings,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(text = "Enable", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (!hasPostNotificationPermission) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Notification permission needed for alerts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onRequestPostNotificationPermission,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(text = "Grant", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    message: UrgentMessage,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(value = false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { isExpanded = !isExpanded },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (message.isRead) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (message.isRead) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (message.isRead) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = message.provider,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    if (!message.isRead) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatTimestamp(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    TextButton(
                        onClick = onToggleRead,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = if (message.isRead) "Unread" else "Read",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Message",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = message.senderName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (message.isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )

            if (!message.groupName.isNullOrBlank()) {
                Text(
                    text = "Group: ${message.groupName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message.isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (isExpanded) message.fullText else message.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (message.isRead) 0.6f else 1.0f),
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )

            if ((!isExpanded) && (message.fullText.length > message.preview.length)) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap to expand",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        MessageLauncher.launchSourceApp(context, message)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Open ${message.provider}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    selectedTab: ProviderTab,
    selectedDateFilter: DateFilterOption,
    searchQuery: String,
    isAccessGranted: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val messageText = when {
        searchQuery.isNotBlank() -> "No messages found matching '$searchQuery'."
        selectedDateFilter != DateFilterOption.ALL_TIME -> "No messages found for '${selectedDateFilter.label}'."
        !isAccessGranted -> "Notification Access is required so HawkEye can receive incoming messages."
        selectedTab == ProviderTab.ALL -> "HawkEye is actively listening. Incoming urgent messages will appear here."
        selectedTab == ProviderTab.WHATSAPP -> "No WhatsApp or WhatsApp Business messages captured yet."
        selectedTab == ProviderTab.GMAIL -> "No Gmail messages captured yet."
        selectedTab == ProviderTab.MESSAGES -> "No Google Messages captured yet."
        else -> "No messages available for this filter."
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (searchQuery.isNotBlank()) Icons.Default.Search else Icons.Default.Inbox,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (searchQuery.isNotBlank()) "No Matching Search Results" else if (selectedTab == ProviderTab.ALL) "No Messages Captured Yet" else "No ${selectedTab.displayName} Messages",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = messageText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (!isAccessGranted) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onOpenSettings) {
                Text(text = "Enable Notification Access")
            }
        }
    }
}

private fun formatTimestamp(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
