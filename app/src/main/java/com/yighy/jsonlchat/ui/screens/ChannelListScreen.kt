package com.yighy.jsonlchat.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Channel
import com.yighy.jsonlchat.ui.components.identityPolygonFor
import com.yighy.jsonlchat.ui.components.MorphingHero
import com.yighy.jsonlchat.ui.components.rememberMorphingShape
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChannelListScreen(
    workspaceUri: String,
    isMonitoringEnabled: Boolean,
    fileChanges: Flow<Unit>,
    selectedChannelUri: String?,
    onMonitoringToggled: (Boolean) -> Unit,
    onWorkspaceSelected: (Uri) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    val repository = (context.applicationContext as MainApplication).workspaceRepository
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var accessLost by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }

    val treeUri = remember(workspaceUri) { Uri.parse(workspaceUri) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onMonitoringToggled(true)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onWorkspaceSelected(uri)
    }

    suspend fun refresh() {
        accessLost = withContext(Dispatchers.IO) { !repository.hasWorkspaceAccess(treeUri) }
        if (!accessLost) {
            channels = repository.loadChannels(treeUri)
        }
    }

    LaunchedEffect(workspaceUri) {
        isLoading = true
        refresh()
        isLoading = false

        fileChanges.collectLatest { refresh() }
    }

    fun requestMonitoring(wanted: Boolean) {
        if (wanted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onMonitoringToggled(wanted)
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()

    // The FAB retracts once the list has scrolled away from the top, and comes back at the end
    // of the list so it is never permanently out of reach.
    val fabVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 || !listState.canScrollForward }
    }

    BackHandler(fabMenuExpanded) { fabMenuExpanded = false }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.conversations_title)) },
                subtitle = {
                    Text(
                        text = stringResource(
                            if (isMonitoringEnabled) R.string.monitoring_active else R.string.monitoring_paused
                        ),
                        color = if (isMonitoringEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                actions = {
                    // AppBarRow's DSL is a plain builder, not a composable scope, so the
                    // labels have to be resolved before entering it.
                    val monitoringLabel = stringResource(R.string.monitoring_title)
                    val settingsLabel = stringResource(R.string.settings_title)
                    // AppBarRow spills actions into an overflow menu when the pane is too
                    // narrow to hold them — the list pane gets squeezed on foldables.
                    AppBarRow(maxItemCount = 2) {
                        toggleableItem(
                            checked = isMonitoringEnabled,
                            onCheckedChange = ::requestMonitoring,
                            icon = {
                                Icon(
                                    if (isMonitoringEnabled) Icons.Rounded.NotificationsActive
                                    else Icons.Rounded.NotificationsOff,
                                    contentDescription = null
                                )
                            },
                            label = monitoringLabel
                        )
                        clickableItem(
                            onClick = onSettingsClick,
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            label = settingsLabel
                        )
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                accessLost -> AccessLostCard(onPickFolder = { folderPicker.launch(null) })

                isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }

                channels.isEmpty() -> EmptyChannelsState()

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = MaterialTheme.spacing.large,
                        end = MaterialTheme.spacing.large,
                        top = MaterialTheme.spacing.small,
                        bottom = 120.dp
                    ),
                    // Grouped list: items sit 2dp apart so the segmented corner treatment
                    // reads as one continuous container rather than separate cards.
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(channels, key = { _, channel -> channel.uri }) { index, channel ->
                        ChannelItem(
                            channel = channel,
                            index = index,
                            count = channels.size,
                            selected = channel.uri == selectedChannelUri,
                            onClick = { onChannelClick(channel) }
                        )
                    }
                }
            }

            if (!accessLost) {
                ChannelListFabMenu(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    expanded = fabMenuExpanded,
                    fabVisible = fabVisible,
                    onExpandedChange = { fabMenuExpanded = it },
                    onCreateChannel = {
                        fabMenuExpanded = false
                        showCreateDialog = true
                    },
                    onRefresh = {
                        fabMenuExpanded = false
                        scope.launch { refresh() }
                    },
                    onChangeFolder = {
                        fabMenuExpanded = false
                        folderPicker.launch(null)
                    }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateChannelDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                showCreateDialog = false
                scope.launch {
                    val created = repository.createChannel(treeUri, name)
                    if (created == null) {
                        Toast.makeText(context, R.string.create_channel_failed, Toast.LENGTH_LONG).show()
                    } else {
                        refresh()
                    }
                }
            }
        )
    }
}

/**
 * The expressive FAB menu: the primary action stays a single tap away while the secondary
 * workspace actions fan out above it, instead of being buried in the app bar overflow.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChannelListFabMenu(
    expanded: Boolean,
    fabVisible: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCreateChannel: () -> Unit,
    onRefresh: () -> Unit,
    onChangeFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButtonMenu(
        modifier = modifier,
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                modifier = Modifier.animateFloatingActionButton(
                    visible = fabVisible || expanded,
                    alignment = Alignment.BottomEnd
                )
            ) {
                val icon by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(icon),
                    contentDescription = stringResource(R.string.workspace_actions),
                    modifier = Modifier.animateIcon({ checkedProgress })
                )
            }
        }
    ) {
        FloatingActionButtonMenuItem(
            onClick = onCreateChannel,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.new_chat)) }
        )
        FloatingActionButtonMenuItem(
            onClick = onRefresh,
            icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
            text = { Text(stringResource(R.string.refresh_now)) }
        )
        FloatingActionButtonMenuItem(
            onClick = onChangeFolder,
            icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
            text = { Text(stringResource(R.string.change_workspace)) }
        )
    }
}

@Composable
private fun AccessLostCard(onPickFolder: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(MaterialTheme.spacing.large),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(MaterialTheme.spacing.extraLarge),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Rounded.FolderOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.medium))
            Text(
                stringResource(R.string.workspace_access_lost),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))
            Button(
                onClick = onPickFolder,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onErrorContainer,
                    contentColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(stringResource(R.string.change_workspace))
            }
        }
    }
}

@Composable
private fun EmptyChannelsState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MaterialTheme.spacing.section),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MorphingHero(
            icon = Icons.Rounded.FolderOpen,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))
        Text(
            stringResource(R.string.no_conversations),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.small))
        Text(
            stringResource(R.string.no_conversations_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChannelItem(
    channel: Channel,
    index: Int,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    ListItem(
        selected = selected,
        onClick = onClick,
        interactionSource = interactionSource,
        // The first and last rows keep the group's outer radius; the rows between them
        // square off, so a run of conversations reads as one container.
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        leadingContent = {
            ChannelAvatar(name = channel.name, morphed = pressed || selected)
        },
        trailingContent = {
            Text(
                text = formatChannelTime(channel.lastMessage?.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        supportingContent = {
            Text(
                text = channel.lastMessage?.let { "${it.user}: ${it.message}" }
                    ?: stringResource(R.string.no_messages_yet),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        content = {
            Text(
                text = channel.name,
                style = if (selected) MaterialTheme.typography.titleMediumEmphasized
                else MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

/**
 * A conversation's identity mark: a polygon derived from its name that relaxes into a circle
 * while the row is pressed or selected.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChannelAvatar(name: String, morphed: Boolean) {
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    )
    val (container, onContainer) = palette[abs(name.hashCode()) % palette.size]

    val shape = rememberMorphingShape(
        start = identityPolygonFor(name),
        end = MaterialShapes.Circle,
        morphed = morphed
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.take(1).uppercase(),
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = onContainer
        )
    }
}

private fun formatChannelTime(timestamp: String?): String {
    if (timestamp == null) return ""
    val dateTime = try {
        LocalDateTime.parse(timestamp)
    } catch (e: Exception) {
        return ""
    }
    return if (dateTime.toLocalDate() == LocalDate.now()) {
        dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        dateTime.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CreateChannelDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_conversation_dialog_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.channel_name_label)) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                shapes = ButtonDefaults.shapes(),
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.create_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
