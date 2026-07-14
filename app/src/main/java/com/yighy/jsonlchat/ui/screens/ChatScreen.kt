package com.yighy.jsonlchat.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.service.NotificationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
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
                title = {
                    Column {
                        Text(channelName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.acting_as, currentSender),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back_button))
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = { showSenderDialog = true }) {
                        Icon(Icons.Rounded.Person, contentDescription = stringResource(R.string.change_sender_dialog_title))
                    }
                }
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
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.channel_corrupt),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            LazyColumn(
                state = listState,
                // Anchors the list to the bottom: when the keyboard shrinks
                // the viewport, the newest message stays visible.
                reverseLayout = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // reverseLayout lays out item 0 at the bottom, so iterate
                // newest-first and emit each day's header after its messages
                // (= visually above them).
                val newestFirst = messages.asReversed()
                newestFirst.forEachIndexed { index, message ->
                    item(key = message.id) {
                        MessageBubble(message = message, isMe = message.user == currentSender)
                    }

                    val messageDate = parseLocalDate(message.timestamp)
                    val olderDate = newestFirst.getOrNull(index + 1)?.let { parseLocalDate(it.timestamp) }
                    if (messageDate != null && messageDate != olderDate) {
                        item(key = "date_${messageDate}_${message.id}") {
                            DateHeader(date = messageDate)
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    TextField(
                        value = newMessageText,
                        onValueChange = { newMessageText = it },
                        placeholder = { Text(stringResource(R.string.message_placeholder)) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        maxLines = 5
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = { sendMessage() },
                        enabled = newMessageText.isNotBlank(),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.send_button)
                        )
                    }
                }
            }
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

private fun parseLocalDate(timestamp: String): LocalDate? = try {
    LocalDateTime.parse(timestamp).toLocalDate()
} catch (e: Exception) {
    null
}

@Composable
fun DateHeader(date: LocalDate) {
    val formatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())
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
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MessageBubble(message: Message, isMe: Boolean) {
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    val displayTime = try {
        LocalDateTime.parse(message.timestamp).format(timeFormatter)
    } catch (e: Exception) {
        ""
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        if (!isMe) {
            Text(
                text = message.user,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isMe) 20.dp else 4.dp,
                bottomEnd = if (isMe) 4.dp else 20.dp
            ),
            color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = displayTime,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    color = (if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer).copy(alpha = 0.7f)
                )
            }
        }
    }
}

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
                isError = name.isBlank()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
