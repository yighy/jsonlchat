package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Channel
import com.yighy.jsonlchat.script.TypingMonitor
import com.yighy.jsonlchat.ui.components.ChannelAvatar
import com.yighy.jsonlchat.ui.components.GroupGap
import com.yighy.jsonlchat.ui.components.MorphingHero
import com.yighy.jsonlchat.ui.components.groupedBackground
import com.yighy.jsonlchat.ui.components.groupedListItemColors
import com.yighy.jsonlchat.ui.components.groupedListItemShapes
import com.yighy.jsonlchat.ui.components.groupedTopBarColors
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChannelListScreen(
    workspaceUri: String,
    isMonitoringEnabled: Boolean,
    defaultUser: String,
    fileChanges: Flow<Unit>,
    selectedChannelUri: String?,
    onWorkspaceSelected: (Uri) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MainApplication
    val repository = app.workspaceRepository
    val scope = rememberCoroutineScope()
    val treeUri = remember(workspaceUri) { Uri.parse(workspaceUri) }

    // null until the first reading
    var channels by remember(workspaceUri) { mutableStateOf<List<Channel>?>(null) }
    var accessLost by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val answering by app.scriptRunner.answering.collectAsState()
    val typing by app.typingMonitor.typing.collectAsState()
    val failures by app.settingsRepository.scriptFailures.collectAsState(initial = emptyMap())

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onWorkspaceSelected(uri) }

    suspend fun refresh() {
        accessLost = withContext(Dispatchers.IO) { !repository.hasWorkspaceAccess(treeUri) }
        if (!accessLost) channels = app.messageWatcher.loadChannels()
    }

    // Also read again when a chat is opened or closed, as that changes what is unread
    LaunchedEffect(workspaceUri, selectedChannelUri) {
        refresh()
        fileChanges.collectLatest { refresh() }
    }

    Scaffold(
        containerColor = groupedBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.conversations_title),
                        style = MaterialTheme.typography.headlineMediumEmphasized
                    )
                },
                colors = groupedTopBarColors(),
                actions = {
                    if (!isMonitoringEnabled) {
                        IconButton(onClick = onSettingsClick, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                Icons.Rounded.NotificationsOff,
                                contentDescription = stringResource(R.string.monitoring_paused)
                            )
                        }
                    }
                    IconButton(onClick = onSettingsClick, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_title)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.animateFloatingActionButton(
                    visible = !accessLost && channels != null,
                    alignment = Alignment.BottomEnd
                )
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.new_chat))
            }
        }
    ) { padding ->
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            state = pull,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pull,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            onRefresh = {
                scope.launch {
                    refreshing = true
                    app.messageWatcher.scan()
                    refresh()
                    refreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val list = channels
            when {
                accessLost -> ListNote(
                    icon = Icons.Rounded.FolderOff,
                    title = stringResource(R.string.workspace_access_lost),
                    actionLabel = stringResource(R.string.change_workspace),
                    onAction = { folderPicker.launch(null) }
                )

                list == null -> Unit

                list.isEmpty() -> ListNote(
                    icon = Icons.Rounded.Forum,
                    title = stringResource(R.string.no_conversations),
                    text = stringResource(R.string.no_conversations_hint),
                    actionLabel = stringResource(R.string.new_chat),
                    onAction = { showCreateDialog = true }
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = MaterialTheme.spacing.medium,
                        end = MaterialTheme.spacing.medium,
                        top = MaterialTheme.spacing.small,
                        // Keeps the last row clear of the button
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(GroupGap)
                ) {
                    itemsIndexed(list, key = { _, channel -> channel.uri }) { index, channel ->
                        val writer = typing[TypingMonitor.keyOf(channel.name)]
                        ChannelRow(
                            index = index,
                            count = list.size,
                            channel = channel,
                            me = defaultUser,
                            isAnswering = channel.uri in answering || writer != null,
                            writer = writer?.takeIf { !it.equals(channel.name, ignoreCase = true) },
                            hasFailed = channel.uri in failures,
                            selected = channel.uri == selectedChannelUri,
                            onClick = { onChannelClick(channel) },
                            modifier = Modifier.animateItem(
                                placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                            )
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateChannelDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                showCreateDialog = false
                scope.launch {
                    if (repository.createChannel(treeUri, name) == null) {
                        Toast.makeText(context, R.string.create_channel_failed, Toast.LENGTH_LONG).show()
                    } else {
                        refresh()
                    }
                }
            }
        )
    }
}

/** What the second line of a row says. */
private sealed interface RowStatus {
    data class Answering(val name: String?) : RowStatus
    data object Failed : RowStatus
    data class Preview(val text: String) : RowStatus
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChannelRow(
    index: Int,
    count: Int,
    channel: Channel,
    me: String,
    isAnswering: Boolean,
    writer: String?,
    hasFailed: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val isUnread = channel.unread.isNotEmpty()
    val status = when {
        isAnswering -> RowStatus.Answering(writer)
        hasFailed -> RowStatus.Failed
        else -> RowStatus.Preview(previewOf(channel, me))
    }
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    ListItem(
        selected = selected,
        onClick = onClick,
        shapes = groupedListItemShapes(index, count),
        colors = groupedListItemColors(),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = MaterialTheme.spacing.large, vertical = 14.dp),
        modifier = modifier,
        leadingContent = { ChannelAvatar(channel.name, active = isAnswering) },
        supportingContent = {
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    (slideInVertically(slide) { it } + fadeIn(fade)) togetherWith
                        (slideOutVertically(slide) { -it } + fadeOut(fade))
                },
                label = "status"
            ) {
                Text(
                    text = when (it) {
                        is RowStatus.Answering ->
                            if (it.name == null) stringResource(R.string.answering)
                            else stringResource(R.string.answering_named, it.name)
                        RowStatus.Failed -> stringResource(R.string.failure_label)
                        is RowStatus.Preview -> it.text
                    },
                    style = typography.bodyMedium,
                    fontWeight = if (isUnread) FontWeight.SemiBold else null,
                    color = when {
                        it is RowStatus.Answering -> colors.primary
                        it == RowStatus.Failed -> colors.error
                        isUnread -> colors.onSurface
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        trailingContent = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall)
            ) {
                val timeColor by animateColorAsState(
                    if (isUnread) colors.primary else colors.onSurfaceVariant,
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "time"
                )
                Text(
                    channel.lastMessage?.let { shortTime(it.timestamp) }.orEmpty(),
                    style = typography.labelMedium,
                    color = timeColor
                )
                UnreadBadge(channel.unread.size)
            }
        }
    ) {
        Text(
            channel.name,
            style = typography.titleMedium,
            fontWeight = if (isUnread) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Springs in with the first unread message; the count rolls when others follow. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UnreadBadge(count: Int) {
    // Kept for the time the badge takes to leave
    var shown by remember { mutableIntStateOf(count) }
    if (count > 0) shown = count
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val slide = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedVisibility(
        visible = count > 0,
        enter = scaleIn(spring) + fadeIn(fade),
        exit = scaleOut(fade) + fadeOut(fade)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape
        ) {
            AnimatedContent(
                targetState = shown,
                transitionSpec = {
                    (slideInVertically(slide) { it } + fadeIn(fade)) togetherWith
                        (slideOutVertically(slide) { -it } + fadeOut(fade))
                },
                label = "count"
            ) {
                Text(
                    if (it > 99) "99+" else it.toString(),
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 24.dp)
                        .padding(horizontal = 6.dp, vertical = MaterialTheme.spacing.extraSmall)
                )
            }
        }
    }
}

@Composable
private fun previewOf(channel: Channel, me: String): String {
    val last = channel.lastMessage ?: return stringResource(R.string.no_messages_yet)
    val text = last.message.replace('\n', ' ')
    return when {
        last.user == me -> stringResource(R.string.preview_from, stringResource(R.string.you), text)
        // The conversation already bears that name
        last.user.equals(channel.name, ignoreCase = true) -> text
        else -> stringResource(R.string.preview_from, last.user, text)
    }
}

private fun shortTime(timestamp: String): String {
    val time = parseTimestamp(timestamp) ?: return ""
    return if (time.toLocalDate() == LocalDate.now()) hourOf(timestamp)
    else time.format(DateTimeFormatter.ofPattern("d MMM"))
}

/** Stands in for the list when there is none; scrollable so that it can still be pulled. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ListNote(
    icon: ImageVector,
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    text: String? = null
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(
                modifier = Modifier
                    .fillParentMaxSize()
                    .padding(MaterialTheme.spacing.section),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MorphingHero(
                    icon = icon,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = MaterialTheme.spacing.extraLarge)
                )
                if (text != null) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = MaterialTheme.spacing.small)
                    )
                }
                Button(
                    onClick = onAction,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.padding(top = MaterialTheme.spacing.extraLarge)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateChannelDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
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
                onClick = { onCreate(name.trim()) },
                shapes = ButtonDefaults.shapes(),
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.create_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel_button)) }
        }
    )
}
