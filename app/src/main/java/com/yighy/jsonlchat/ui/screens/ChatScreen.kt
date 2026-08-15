package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.service.NotificationHelper
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Where a bubble sits in a run of consecutive messages from the same sender. */
private data class BubbleGrouping(val isFirst: Boolean, val isLast: Boolean)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatScreen(
    channelName: String,
    channelUri: String,
    defaultUser: String,
    fileChanges: Flow<Unit>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MainApplication
    val settingsRepository = app.settingsRepository
    val workspaceRepository = app.workspaceRepository
    val documentUri = remember(channelUri) { Uri.parse(channelUri) }

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var loadFailed by remember { mutableStateOf(false) }
    var newMessageText by remember { mutableStateOf("") }
    var currentSender by remember { mutableStateOf(defaultUser) }
    var showSenderDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(channelUri) {
        // Track currently open channel and dismiss its notifications
        settingsRepository.setCurrentOpenChannel(channelUri)
        NotificationHelper.dismissNotification(context, channelUri.hashCode())

        val initial = workspaceRepository.loadMessages(documentUri)
        if (initial != null) {
            messages = initial
        } else {
            loadFailed = true
        }

        fileChanges.collectLatest {
            val fresh = workspaceRepository.loadMessages(documentUri)
            if (fresh != null) {
                loadFailed = false
                if (fresh != messages) messages = fresh
            }
        }
    }

    DisposableEffect(channelUri) {
        onDispose {
            settingsRepository.setCurrentOpenChannel(null)
        }
    }

    // With reverseLayout, item 0 is the newest message: snapping to it on
    // arrival is enough; the keyboard opening needs no handling because the
    // list is anchored to the bottom.
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    // reverseLayout means "scrolled up into history" is a non-zero first visible index.
    val scrolledUp by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    fun sendMessage() {
        if (newMessageText.isBlank()) return
        val msg = Message(
            id = UUID.randomUUID().toString(),
            user = currentSender,
            message = newMessageText,
            timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
        )
        newMessageText = ""

        scope.launch {
            val limit = settingsRepository.maxMessages.first()
            val saved = workspaceRepository.appendMessage(documentUri, msg, limit)
            if (saved) {
                workspaceRepository.loadMessages(documentUri)?.let { messages = it }
                settingsRepository.notifyFileChanged()
            } else {
                Toast.makeText(context, R.string.send_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(channelName, maxLines = 1) },
                subtitle = { Text(stringResource(R.string.acting_as, currentSender), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_button)
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { showSenderDialog = true },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = stringResource(R.string.change_sender_dialog_title)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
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
            if (loadFailed && messages.isEmpty()) {
                CorruptChannelBanner()
            }

            Box(modifier = Modifier.weight(1f)) {
                if (messages.isEmpty() && !loadFailed) {
                    EmptyConversationState()
                }

                LazyColumn(
                    state = listState,
                    // Anchors the list to the bottom: when the keyboard shrinks
                    // the viewport, the newest message stays visible.
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(MaterialTheme.spacing.large),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // reverseLayout lays out item 0 at the bottom, so iterate
                    // newest-first and emit each day's header after its messages
                    // (= visually above them).
                    val newestFirst = messages.asReversed()
                    newestFirst.forEachIndexed { index, message ->
                        val messageDate = parseLocalDate(message.timestamp)
                        // The neighbour above is the older one; the neighbour below is newer.
                        val older = newestFirst.getOrNull(index + 1)
                        val newer = newestFirst.getOrNull(index - 1)
                        val olderDate = older?.let { parseLocalDate(it.timestamp) }
                        val startsNewDay = messageDate != null && messageDate != olderDate

                        item(key = message.id) {
                            MessageBubble(
                                message = message,
                                isMe = message.user == currentSender,
                                grouping = BubbleGrouping(
                                    // A date header or a change of sender breaks the run.
                                    isFirst = startsNewDay || older?.user != message.user,
                                    isLast = newer?.user != message.user
                                )
                            )
                        }

                        if (startsNewDay) {
                            item(key = "date_${messageDate}_${message.id}") {
                                DateHeader(date = messageDate!!)
                            }
                        }
                    }
                }

                // Long backlogs are easy to get lost in; this returns to the newest message.
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(MaterialTheme.spacing.large)
                        .animateFloatingActionButton(
                            visible = scrolledUp,
                            alignment = Alignment.BottomEnd
                        ),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ) {
                    Icon(
                        Icons.Rounded.KeyboardDoubleArrowDown,
                        contentDescription = stringResource(R.string.jump_to_latest)
                    )
                }
            }

            MessageComposer(
                value = newMessageText,
                onValueChange = { newMessageText = it },
                onSend = { sendMessage() }
            )
        }
    }

    if (showSenderDialog) {
        ChangeSenderDialog(
            currentSender = currentSender,
            onDismiss = { showSenderDialog = false },
            onConfirm = {
                currentSender = it
                showSenderDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MessageComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MaterialTheme.spacing.medium,
                    vertical = MaterialTheme.spacing.small
                ),
            verticalAlignment = Alignment.Bottom
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(stringResource(R.string.message_placeholder)) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.extraLargeIncreased,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ),
                maxLines = 5
            )
            Spacer(modifier = Modifier.width(MaterialTheme.spacing.small))
            FilledIconButton(
                onClick = onSend,
                // The round-to-squircle press morph is the expressive tell that the
                // button registered the tap.
                shapes = IconButtonDefaults.shapes(),
                enabled = value.isNotBlank(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.send_button),
                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                )
            }
        }
    }
}

@Composable
private fun CorruptChannelBanner() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = MaterialTheme.spacing.large,
                vertical = MaterialTheme.spacing.small
            )
    ) {
        Text(
            stringResource(R.string.channel_corrupt),
            modifier = Modifier.padding(
                horizontal = MaterialTheme.spacing.large,
                vertical = MaterialTheme.spacing.medium
            ),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun EmptyConversationState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MaterialTheme.spacing.section),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.no_messages_yet),
            style = MaterialTheme.typography.titleMediumEmphasized,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun parseLocalDate(timestamp: String): LocalDate? = try {
    LocalDateTime.parse(timestamp).toLocalDate()
} catch (e: Exception) {
    null
}

@Composable
fun DateHeader(date: LocalDate) {
    // Read the locale through the composition local so the header re-formats if the user
    // switches language while the screen is open.
    val locale = LocalLocale.current
    val formatter = remember(locale) {
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale.platformLocale)
    }
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)

    val text = when (date) {
        today -> stringResource(R.string.date_today)
        yesterday -> stringResource(R.string.date_yesterday)
        else -> date.format(formatter)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.spacing.large),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = CircleShape
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(
                    horizontal = MaterialTheme.spacing.large,
                    vertical = MaterialTheme.spacing.extraSmall + 2.dp
                ),
                style = MaterialTheme.typography.labelMediumEmphasized
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MessageBubble(message: Message, isMe: Boolean, grouping: BubbleGrouping) {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val displayTime = remember(message.timestamp) {
        try {
            LocalDateTime.parse(message.timestamp).format(timeFormatter)
        } catch (e: Exception) {
            ""
        }
    }

    // Corners on the side the run is anchored to stay tight between consecutive
    // bubbles, so a burst of messages reads as one block instead of loose pills.
    val round = 22.dp
    val tight = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (!isMe && !grouping.isFirst) tight else round,
        topEnd = if (isMe && !grouping.isFirst) tight else round,
        bottomStart = if (!isMe && !grouping.isLast) tight else round,
        bottomEnd = if (isMe && !grouping.isLast) tight else round
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (grouping.isFirst) MaterialTheme.spacing.small else 0.dp),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        // Only the opening bubble of a run is attributed — repeating the name on
        // every line is noise.
        if (!isMe && grouping.isFirst) {
            Text(
                text = message.user,
                style = MaterialTheme.typography.labelMediumEmphasized,
                modifier = Modifier.padding(
                    start = MaterialTheme.spacing.medium,
                    bottom = 2.dp
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            shape = shape,
            color = if (isMe) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (isMe) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            // Constrained so bubbles stay readable when the detail pane goes wide on
            // tablets instead of stretching to the full column.
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = MaterialTheme.spacing.large,
                    vertical = MaterialTheme.spacing.small + 2.dp
                )
            ) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodyLarge
                )
                // The clock only closes a run, matching how the sender name opens it.
                if (grouping.isLast) {
                    Text(
                        text = displayTime,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 2.dp),
                        color = LocalContentColor.current.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChangeSenderDialog(currentSender: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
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
                onClick = { if (name.isNotBlank()) onConfirm(name) },
                shapes = ButtonDefaults.shapes(),
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
