package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.newMessage
import com.yighy.jsonlchat.script.TypingMonitor
import com.yighy.jsonlchat.service.NotificationHelper
import com.yighy.jsonlchat.ui.components.ChannelAvatar
import com.yighy.jsonlchat.ui.components.MorphingHero
import com.yighy.jsonlchat.ui.components.describe
import com.yighy.jsonlchat.ui.components.isSetupProblem
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatScreen(
    channelName: String,
    channelUri: String,
    defaultUser: String,
    fileChanges: Flow<Unit>,
    onScriptClick: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MainApplication
    val settings = app.settingsRepository
    val workspace = app.workspaceRepository
    val runner = app.scriptRunner
    val documentUri = remember(channelUri) { Uri.parse(channelUri) }

    var messages by remember(channelUri) { mutableStateOf<List<Message>?>(null) }
    var loadFailed by remember(channelUri) { mutableStateOf(false) }
    var draft by rememberSaveable(channelUri) { mutableStateOf("") }
    var senderOverride by rememberSaveable(channelUri) { mutableStateOf<String?>(null) }
    val sender = senderOverride ?: defaultUser
    var showSenderDialog by remember { mutableStateOf(false) }
    var isStarted by remember { mutableStateOf(false) }

    val answering by runner.answering.collectAsState()
    val typing by app.typingMonitor.typing.collectAsState()
    val failure by remember(channelUri) { settings.scriptFailures.map { it[channelUri] } }
        .collectAsState(initial = null)

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Tied to the screen being visible, not merely composed: a message that comes in once the
    // user has left for the home screen must be notified.
    LifecycleStartEffect(channelUri) {
        isStarted = true
        settings.setCurrentOpenChannel(channelUri)
        NotificationHelper.dismiss(context, channelUri)
        onStopOrDispose {
            isStarted = false
            // Another chat may already have taken its place
            if (settings.currentOpenChannelUri.value == channelUri) settings.setCurrentOpenChannel(null)
        }
    }

    // Messages that came while the chat was open and have not made their entrance yet
    val arrived = remember(channelUri) { mutableSetOf<String>() }

    suspend fun reload() {
        val fresh = workspace.loadMessages(documentUri)
        loadFailed = fresh == null
        if (fresh == null) return
        messages?.let { known -> arrived += fresh.map { it.id } - known.map { it.id }.toSet() }
        messages = fresh
    }

    LaunchedEffect(channelUri) {
        reload()
        fileChanges.collect { reload() }
    }

    LaunchedEffect(messages, isStarted) {
        if (isStarted) messages?.let { app.messageWatcher.markRead(channelUri, it) }
    }

    val shown = messages.orEmpty()
    // reverseLayout puts item 0 at the bottom, so the list is given newest first
    val items = remember(shown) { chatItemsOf(shown).asReversed() }
    val announced = typing[TypingMonitor.keyOf(channelName)]
    // Dropped as soon as a message has come since: it was the one announced
    val lastIdThen = remember(announced, messages == null) { shown.lastOrNull()?.id }
    val writer = announced?.takeIf { shown.lastOrNull()?.id == lastIdThen }
    val isAnswering = channelUri in answering || writer != null

    // Asked for before the list is measured again: it then stays at the bottom, and the older
    // bubbles glide up to make room, instead of the list jumping and scrolling back.
    DisposableEffect(shown.lastOrNull()?.id, isAnswering, failure) {
        if (listState.firstVisibleItemIndex <= 3 || shown.lastOrNull()?.user == sender) {
            listState.requestScrollToItem(0)
        }
        onDispose { }
    }

    val scrolledUp by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        draft = ""
        scope.launch {
            if (workspace.appendMessage(documentUri, newMessage(sender, text), settings.maxMessages.first())) {
                settings.notifyFileChanged()
                runner.onMessageSent(channelUri, channelName)
            } else {
                // Given back, unless something else was typed meanwhile
                if (draft.isEmpty()) draft = text
                Toast.makeText(context, R.string.send_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            ChatTopBar(
                channelName = channelName,
                isAnswering = isAnswering,
                writer = writer,
                senderNotice = senderOverride?.takeIf { it != defaultUser },
                onBack = onBack,
                onScriptClick = onScriptClick,
                onSenderClick = { showSenderDialog = true }
            )
        },
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (messages?.isEmpty() == true) {
                    EmptyChat(stringResource(R.string.no_messages_yet))
                } else if (messages == null && loadFailed) {
                    EmptyChat(stringResource(R.string.channel_corrupt))
                }

                val glide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                LazyColumn(
                    state = listState,
                    // Anchored to the bottom: the keyboard shrinks the list from the top
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(MaterialTheme.spacing.large)
                ) {
                    failure?.let {
                        item(key = "failure") {
                            FailureCard(
                                failure = it,
                                onRetry = { scope.launch { runner.launchReply(channelUri, channelName) } },
                                onSetUp = onScriptClick,
                                modifier = Modifier.animateItem(placementSpec = glide)
                            )
                        }
                    }
                    if (isAnswering) {
                        item(key = "answering") {
                            TypingBubble(
                                name = writer ?: channelName,
                                showName = writer != null && !writer.equals(channelName, ignoreCase = true),
                                modifier = Modifier.animateItem(placementSpec = glide)
                            )
                        }
                    }
                    items(items, key = { it.key }, contentType = { it::class }) { item ->
                        // The entrance of a new bubble is its own
                        val moving = Modifier.animateItem(fadeInSpec = null, placementSpec = glide)
                        when (item) {
                            is ChatItem.Day -> DayPill(item.date, moving)
                            is ChatItem.Bubble -> MessageBubble(
                                bubble = item,
                                isMe = item.message.user == defaultUser,
                                showName = !item.message.user.equals(channelName, ignoreCase = true),
                                arrived = arrived,
                                modifier = moving
                            )
                        }
                    }
                }

                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(MaterialTheme.spacing.large)
                        .animateFloatingActionButton(visible = scrolledUp, alignment = Alignment.BottomEnd)
                ) {
                    Icon(
                        Icons.Rounded.KeyboardDoubleArrowDown,
                        contentDescription = stringResource(R.string.jump_to_latest)
                    )
                }
            }

            Composer(
                value = draft,
                onValueChange = {
                    draft = it
                    runner.postpone(channelUri)
                },
                onSend = ::send
            )
        }
    }

    if (showSenderDialog) {
        ChangeSenderDialog(
            currentSender = sender,
            onDismiss = { showSenderDialog = false },
            onConfirm = {
                senderOverride = it
                showSenderDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatTopBar(
    channelName: String,
    isAnswering: Boolean,
    writer: String?,
    senderNotice: String?,
    onBack: () -> Unit,
    onScriptClick: () -> Unit,
    onSenderClick: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                ChannelAvatar(channelName, active = isAnswering, size = 40.dp)
                Column {
                    Text(
                        channelName,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        writer != null && !writer.equals(channelName, ignoreCase = true) ->
                            stringResource(R.string.answering_named, writer)
                        isAnswering -> stringResource(R.string.answering)
                        // Only worth saying when it is not the usual name
                        senderNotice != null -> stringResource(R.string.acting_as, senderNotice)
                        else -> null
                    }
                    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = subtitle,
                        transitionSpec = {
                            (slideInVertically(slide) { it } + fadeIn(fade)) togetherWith
                                (slideOutVertically(slide) { it } + fadeOut(fade))
                        },
                        label = "subtitle"
                    ) { text ->
                        if (text != null) {
                            Text(
                                text,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back_button)
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = MaterialTheme.shapes.large
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.script_title)) },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onScriptClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.change_sender_dialog_title)) },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onSenderClick()
                        }
                    )
                }
            }
        }
    )
}

private val RoundCorner = 22.dp
private val TightCorner = 6.dp

/** A corner that eases to its new size when the bubble gets a neighbour. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun corner(tight: Boolean): Dp {
    val size by animateDpAsState(
        targetValue = if (tight) TightCorner else RoundCorner,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "corner"
    )
    // The spring goes past its target before settling
    return size.coerceAtLeast(0.dp)
}

/**
 * One message. The corners on its sender's side tighten between the bubbles of a run, so that a
 * burst reads as one block. A message in [arrived] grows out of the corner it is spoken from.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MessageBubble(
    bubble: ChatItem.Bubble,
    isMe: Boolean,
    showName: Boolean,
    arrived: MutableSet<String>,
    modifier: Modifier = Modifier
) {
    val message = bubble.message
    val entrance = remember { Animatable(if (message.id in arrived) 0f else 1f) }
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (arrived.remove(message.id)) entrance.animateTo(1f, spring)
    }

    val above = corner(tight = !bubble.opensRun)
    val below = corner(tight = !bubble.closesRun)
    val shape = if (isMe) RoundedCornerShape(RoundCorner, above, below, RoundCorner)
    else RoundedCornerShape(above, RoundCorner, RoundCorner, below)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (bubble.opensRun) MaterialTheme.spacing.medium else 2.dp)
            .graphicsLayer {
                transformOrigin = TransformOrigin(if (isMe) 1f else 0f, 1f)
                scaleX = 0.4f + 0.6f * entrance.value
                scaleY = scaleX
                alpha = (entrance.value * 2).coerceIn(0f, 1f)
            },
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        if (!isMe && showName && bubble.opensRun) {
            Text(
                message.user,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = MaterialTheme.spacing.medium, bottom = 2.dp)
            )
        }
        Surface(
            shape = shape,
            color = if (isMe) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (isMe) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                // Leaves the other side visible, so that one sees at a glance who is speaking
                .padding(start = if (isMe) 48.dp else 0.dp, end = if (isMe) 0.dp else 48.dp)
                .widthIn(max = 560.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = MaterialTheme.spacing.large, vertical = 10.dp)) {
                Text(message.message, style = MaterialTheme.typography.bodyLarge)
                val time = remember(message.timestamp) { hourOf(message.timestamp) }
                if (bubble.closesRun && time.isNotEmpty()) {
                    Text(
                        time,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current.copy(alpha = 0.75f),
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayPill(date: LocalDate, modifier: Modifier = Modifier) {
    // Read through the composition local so that it follows a change of language
    val locale = LocalLocale.current
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale.platformLocale) }
    val today = LocalDate.now()
    val text = when (date) {
        today -> stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> date.format(formatter)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = MaterialTheme.spacing.extraLarge, bottom = MaterialTheme.spacing.extraSmall),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = CircleShape
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMediumEmphasized,
                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = 6.dp)
            )
        }
    }
}

/** Where the answer will appear, while it is being written. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingBubble(name: String, showName: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.answering_named, name)
    Column(
        modifier = modifier
            .padding(top = MaterialTheme.spacing.medium)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        if (showName) {
            Text(
                name,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = MaterialTheme.spacing.medium, bottom = 2.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(RoundCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            LoadingIndicator(
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.spacing.large, vertical = MaterialTheme.spacing.extraSmall)
                    .size(36.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FailureCard(
    failure: ScriptFailure,
    onRetry: () -> Unit,
    onSetUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        modifier = modifier
            .padding(top = MaterialTheme.spacing.medium)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(MaterialTheme.spacing.large)) {
            Text(
                stringResource(R.string.failure_label),
                style = MaterialTheme.typography.titleMediumEmphasized
            )
            Text(
                failure.describe(context),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = MaterialTheme.spacing.extraSmall)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                modifier = Modifier.padding(top = MaterialTheme.spacing.medium)
            ) {
                val main = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                if (failure.isSetupProblem) {
                    Button(onClick = onSetUp, shapes = ButtonDefaults.shapes(), colors = main) {
                        Text(stringResource(R.string.failure_how_to))
                    }
                    TextButton(
                        onClick = onRetry,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
                    ) { Text(stringResource(R.string.failure_retry)) }
                } else {
                    Button(onClick = onRetry, shapes = ButtonDefaults.shapes(), colors = main) {
                        Text(stringResource(R.string.failure_retry))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Composer(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(stringResource(R.string.message_placeholder)) },
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 5,
            modifier = Modifier.weight(1f)
        )
        val ready = value.isNotBlank()
        val scale by animateFloatAsState(
            targetValue = if (ready) 1f else 0.8f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "send"
        )
        FilledIconButton(
            onClick = onSend,
            // Round at rest, squarer under the finger
            shapes = IconButtonDefaults.shapes(),
            enabled = ready,
            modifier = Modifier
                .size(IconButtonDefaults.mediumContainerSize())
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.send_button),
                modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
            )
        }
    }
}

@Composable
private fun EmptyChat(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MaterialTheme.spacing.section),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MorphingHero(
            icon = Icons.Rounded.Forum,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = MaterialTheme.spacing.extraLarge)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChangeSenderDialog(currentSender: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(currentSender) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_sender_dialog_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.sender_name_label)) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                singleLine = true,
                isError = name.isBlank()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                shapes = ButtonDefaults.shapes(),
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel_button)) }
        }
    )
}
