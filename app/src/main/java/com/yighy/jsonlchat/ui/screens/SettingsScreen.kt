package com.yighy.jsonlchat.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.ui.components.GroupGap
import com.yighy.jsonlchat.ui.components.groupedBackground
import com.yighy.jsonlchat.ui.components.groupedListItemColors
import com.yighy.jsonlchat.ui.components.groupedListItemShapes
import com.yighy.jsonlchat.ui.components.groupedTopBarColors
import com.yighy.jsonlchat.ui.theme.spacing

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    currentDefaultUser: String,
    workspaceUri: String?,
    currentTheme: String,
    maxMessages: Int?,
    isMonitoringEnabled: Boolean,
    onDefaultUserChanged: (String) -> Unit,
    onWorkspaceSelected: (Uri) -> Unit,
    onThemeChanged: (SettingsRepository.ThemeConfig) -> Unit,
    onMaxMessagesChanged: (Int?) -> Unit,
    onMonitoringToggled: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val workspaceRepository = (context.applicationContext as MainApplication).workspaceRepository

    var userName by remember { mutableStateOf(currentDefaultUser) }

    val workspaceName = remember(workspaceUri) {
        workspaceUri?.let { workspaceRepository.workspaceDisplayName(Uri.parse(it)) } ?: ""
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onWorkspaceSelected(uri)
    }

    val askNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onMonitoringToggled(true) }

    fun toggleMonitoring(wanted: Boolean) {
        if (wanted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onMonitoringToggled(wanted)
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = groupedBackground,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_button)
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = groupedTopBarColors()
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = MaterialTheme.spacing.large)
                .padding(bottom = MaterialTheme.spacing.section),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraLarge)
        ) {
            SettingsSection(icon = Icons.Rounded.Palette, title = stringResource(R.string.theme_title)) {
                ThemeChooser(currentTheme = currentTheme, onThemeChanged = onThemeChanged)
            }

            SettingsSection(icon = Icons.Rounded.Folder, title = stringResource(R.string.workspace_title)) {
                ListItem(
                    onClick = { folderPicker.launch(null) },
                    shapes = groupedListItemShapes(0, 1),
                    colors = groupedListItemColors(),
                    supportingContent = { Text(workspaceName) },
                    trailingContent = {
                        Icon(Icons.Rounded.Folder, contentDescription = null)
                    },
                    content = { Text(stringResource(R.string.change_workspace)) }
                )
            }

            SettingsSection(icon = Icons.Rounded.Sync, title = stringResource(R.string.sync_title)) {
                ListItem(
                    checked = isMonitoringEnabled,
                    onCheckedChange = ::toggleMonitoring,
                    shapes = groupedListItemShapes(0, 1),
                    colors = groupedListItemColors(),
                    supportingContent = { Text(stringResource(R.string.monitoring_description)) },
                    // The row itself is the toggle target, so the switch only mirrors state.
                    trailingContent = { Switch(checked = isMonitoringEnabled, onCheckedChange = null) },
                    content = { Text(stringResource(R.string.monitoring_title)) }
                )

            }

            SettingsSection(icon = Icons.Rounded.History, title = stringResource(R.string.history_title)) {
                HistoryLimitChooser(limit = maxMessages, onLimitChanged = onMaxMessagesChanged)
            }

            SettingsSection(icon = Icons.Rounded.Person, title = stringResource(R.string.identity_title)) {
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
                    shape = MaterialTheme.shapes.large,
                    singleLine = true,
                    isError = userName.isBlank()
                )
            }

            SettingsSection(icon = Icons.Rounded.Info, title = stringResource(R.string.about_title)) {
                val appVersion = remember {
                    try {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
                    } catch (e: Exception) {
                        "?"
                    }
                }
                val uriHandler = LocalUriHandler.current

                ListItem(
                    shapes = groupedListItemShapes(0, 2),
                    colors = groupedListItemColors(),
                    trailingContent = {
                        Text(appVersion, style = MaterialTheme.typography.labelLargeEmphasized)
                    },
                    content = { Text(stringResource(R.string.version_label)) }
                )
                ListItem(
                    onClick = { uriHandler.openUri("https://github.com/yighy/jsonlchat") },
                    shapes = groupedListItemShapes(1, 2),
                    colors = groupedListItemColors(),
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                    },
                    content = { Text(stringResource(R.string.source_code)) }
                )
            }
        }
    }
}

/**
 * Theme picker built from a [ButtonGroup] of toggle buttons: the pressed option swells and
 * squeezes its neighbours, which is the expressive successor to the flat segmented row.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemeChooser(
    currentTheme: String,
    onThemeChanged: (SettingsRepository.ThemeConfig) -> Unit
) {
    val options = listOf(
        SettingsRepository.ThemeConfig.SYSTEM to stringResource(R.string.theme_system),
        SettingsRepository.ThemeConfig.LIGHT to stringResource(R.string.theme_light),
        SettingsRepository.ThemeConfig.DARK to stringResource(R.string.theme_dark)
    )
    val interactionSources = remember { List(options.size) { MutableInteractionSource() } }

    ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEachIndexed { index, (config, label) ->
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = currentTheme == config.name,
                        onCheckedChange = { onThemeChanged(config) },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        interactionSource = interactionSources[index],
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(interactionSources[index])
                    ) {
                        Text(label, maxLines = 1)
                    }
                },
                // Three short labels always fit, so the group never overflows; the menu
                // entry exists only to satisfy the DSL.
                menuContent = {
                    DropdownMenuItem(text = { Text(label) }, onClick = { onThemeChanged(config) })
                }
            )
        }
    }
}

private val HISTORY_LIMITS = listOf(null, 5000, 1000, 500)

/**
 * How many messages each conversation keeps. A list rather than a free field: a limit deletes
 * messages from the files, so a slip of the finger must not set one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HistoryLimitChooser(limit: Int?, onLimitChanged: (Int?) -> Unit) {
    var toConfirm by rememberSaveable { mutableStateOf<Int?>(null) }
    // Another number may have been typed in a former version
    val options = if (limit in HISTORY_LIMITS) HISTORY_LIMITS else HISTORY_LIMITS + limit

    options.forEachIndexed { index, option ->
        ListItem(
            selected = option == limit,
            onClick = {
                when {
                    option == limit -> Unit
                    // Keeping as much as before, or more, deletes nothing
                    option == null || (limit != null && option > limit) -> onLimitChanged(option)
                    else -> toConfirm = option
                }
            },
            shapes = groupedListItemShapes(index, options.size),
            colors = groupedListItemColors(),
            leadingContent = { RadioButton(selected = option == limit, onClick = null) },
            content = {
                Text(
                    if (option == null) stringResource(R.string.history_keep_all)
                    else pluralStringResource(R.plurals.history_keep_last, option, option)
                )
            }
        )
    }

    toConfirm?.let { count ->
        AlertDialog(
            onDismissRequest = { toConfirm = null },
            title = { Text(stringResource(R.string.history_confirm_title)) },
            text = { Text(pluralStringResource(R.plurals.history_confirm_text, count, count)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onLimitChanged(count)
                        toConfirm = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.history_confirm_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { toConfirm = null }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = MaterialTheme.spacing.large,
                bottom = MaterialTheme.spacing.medium
            )
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(MaterialTheme.spacing.small))
            Text(
                title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary
            )
        }
        content()
    }
}
