package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.data.SettingsRepository
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentDefaultUser: String,
    workspaceUri: String?,
    currentTheme: String,
    maxMessages: Int?,
    isMonitoringEnabled: Boolean,
    isInstantPushEnabled: Boolean,
    pollForegroundSec: Int,
    pollBackgroundSec: Int,
    onDefaultUserChanged: (String) -> Unit,
    onWorkspaceSelected: (Uri) -> Unit,
    onThemeChanged: (SettingsRepository.ThemeConfig) -> Unit,
    onMaxMessagesChanged: (Int?) -> Unit,
    onMonitoringToggled: (Boolean) -> Unit,
    onInstantPushToggled: (Boolean) -> Unit,
    onPollForegroundChanged: (Int) -> Unit,
    onPollBackgroundChanged: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val workspaceRepository = (context.applicationContext as MainApplication).workspaceRepository

    var userName by remember { mutableStateOf(currentDefaultUser) }
    var localMaxMessages by remember { mutableStateOf(maxMessages) }

    val workspaceName = remember(workspaceUri) {
        workspaceUri?.let { workspaceRepository.workspaceDisplayName(Uri.parse(it)) } ?: ""
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onWorkspaceSelected(uri)
    }

    val handleBack = {
        onMaxMessagesChanged(localMaxMessages)
        onBack()
    }

    BackHandler(onBack = handleBack)

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back_button))
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme
            SettingsCard(icon = Icons.Rounded.Palette, title = stringResource(R.string.theme_title)) {
                val options = listOf(
                    SettingsRepository.ThemeConfig.SYSTEM to stringResource(R.string.theme_system),
                    SettingsRepository.ThemeConfig.LIGHT to stringResource(R.string.theme_light),
                    SettingsRepository.ThemeConfig.DARK to stringResource(R.string.theme_dark)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (config, label) ->
                        SegmentedButton(
                            selected = currentTheme == config.name,
                            onClick = { onThemeChanged(config) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            // Workspace
            SettingsCard(icon = Icons.Rounded.Folder, title = stringResource(R.string.workspace_title)) {
                Text(
                    text = workspaceName,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.change_workspace))
                }
            }

            // Monitoring & sync frequency
            SettingsCard(icon = Icons.Rounded.Sync, title = stringResource(R.string.sync_title)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.monitoring_title),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            stringResource(R.string.monitoring_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isMonitoringEnabled,
                        onCheckedChange = onMonitoringToggled
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                var fgValue by remember(pollForegroundSec) { mutableFloatStateOf(pollForegroundSec.toFloat()) }
                SliderLabel(
                    label = stringResource(R.string.poll_foreground_label),
                    value = stringResource(R.string.seconds_value, fgValue.roundToInt())
                )
                Slider(
                    value = fgValue,
                    onValueChange = { fgValue = it },
                    valueRange = 1f..15f,
                    steps = 13,
                    enabled = isMonitoringEnabled,
                    onValueChangeFinished = { onPollForegroundChanged(fgValue.roundToInt()) }
                )

                Spacer(modifier = Modifier.height(8.dp))

                var bgValue by remember(pollBackgroundSec) { mutableFloatStateOf(pollBackgroundSec.toFloat()) }
                SliderLabel(
                    label = stringResource(R.string.poll_background_label),
                    value = stringResource(R.string.seconds_value, (bgValue / 5).roundToInt() * 5)
                )
                Slider(
                    value = bgValue,
                    onValueChange = { bgValue = it },
                    valueRange = 5f..120f,
                    steps = 22,
                    enabled = isMonitoringEnabled,
                    onValueChangeFinished = { onPollBackgroundChanged((bgValue / 5).roundToInt() * 5) }
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.instant_push_title),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            stringResource(R.string.instant_push_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isInstantPushEnabled,
                        onCheckedChange = onInstantPushToggled,
                        enabled = isMonitoringEnabled
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.instant_push_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Message history
            SettingsCard(icon = Icons.Rounded.History, title = stringResource(R.string.history_title)) {
                var textFieldValue by remember(maxMessages) {
                    mutableStateOf(maxMessages?.toString() ?: "")
                }
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty()) {
                            textFieldValue = ""
                            localMaxMessages = null
                        } else if (newValue.all { it.isDigit() }) {
                            textFieldValue = newValue
                            localMaxMessages = newValue.toIntOrNull()
                        }
                    },
                    label = { Text(stringResource(R.string.max_messages_label)) },
                    placeholder = { Text(stringResource(R.string.unlimited)) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        Text(
                            if (textFieldValue.isEmpty()) stringResource(R.string.unlimited)
                            else stringResource(R.string.messages_count, textFieldValue.toIntOrNull() ?: 0)
                        )
                    }
                )
            }

            // Identity
            SettingsCard(icon = Icons.Rounded.Person, title = stringResource(R.string.identity_title)) {
                OutlinedTextField(
                    value = userName,
                    onValueChange = {
                        userName = it
                        if (it.isNotBlank()) {
                            onDefaultUserChanged(it)
                        }
                    },
                    label = { Text(stringResource(R.string.default_sender_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = userName.isBlank()
                )
            }

            // About
            SettingsCard(icon = Icons.Rounded.Info, title = stringResource(R.string.about_title)) {
                val appVersion = remember {
                    try {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
                    } catch (e: Exception) {
                        "?"
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.version_label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = appVersion,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                     onClick = { uriHandler.openUri("https://github.com/yighy/jsonlchat") },
                     modifier = Modifier.fillMaxWidth()
                 ) {
                     Text(stringResource(R.string.source_code))
                 }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun SliderLabel(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
