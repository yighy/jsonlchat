package com.yighy.jsonlchat

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.yighy.jsonlchat.service.ChatMonitorService
import com.yighy.jsonlchat.ui.navigation.Route
import com.yighy.jsonlchat.ui.screens.ChannelListScreen
import com.yighy.jsonlchat.ui.screens.ChatScreen
import com.yighy.jsonlchat.ui.screens.SettingsScreen
import com.yighy.jsonlchat.ui.screens.SetupScreen
import com.yighy.jsonlchat.ui.components.MorphingHero
import com.yighy.jsonlchat.ui.theme.JsonlChatTheme
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val intentFlow = MutableStateFlow<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intentFlow.value = intent
    }

    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intentFlow.value = intent

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        enableEdgeToEdge()
        setContent {
            val workspaceUri by viewModel.workspaceUri.collectAsState()
            val themePreference by viewModel.themePreference.collectAsState()
            val defaultUser by viewModel.defaultUserName.collectAsState()
            val isMonitoringEnabled by viewModel.isMonitoringEnabled.collectAsState()
            val isInstantPushEnabled by viewModel.isInstantPushEnabled.collectAsState()
            val maxMessages by viewModel.maxMessages.collectAsState()
            val pollForegroundSec by viewModel.pollForegroundSec.collectAsState()
            val pollBackgroundSec by viewModel.pollBackgroundSec.collectAsState()
            val incomingIntent by intentFlow.collectAsState()

            LaunchedEffect(workspaceUri, isMonitoringEnabled) {
                val intent = Intent(this@MainActivity, ChatMonitorService::class.java)
                if (workspaceUri != null && isMonitoringEnabled) {
                    startForegroundService(intent)
                } else {
                    stopService(intent)
                }
            }

            val isDarkTheme = when (themePreference) {
                "DARK" -> true
                "LIGHT" -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            JsonlChatTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val backStack = remember { mutableStateListOf<Route>() }

                    LaunchedEffect(workspaceUri) {
                        if (workspaceUri == null) {
                            if (backStack.isEmpty() || backStack.last() != Route.Setup) {
                                backStack.clear()
                                backStack.add(Route.Setup)
                            }
                        } else if (backStack.isEmpty() || backStack.last() == Route.Setup) {
                            backStack.clear()
                            backStack.add(Route.ChannelList)
                        }
                    }

                    LaunchedEffect(incomingIntent, workspaceUri) {
                        val intent = incomingIntent
                        val uri = intent?.getStringExtra("channelPath")
                        val name = intent?.getStringExtra("channelName")
                        if (uri != null && name != null && workspaceUri != null) {
                            if (backStack.lastOrNull() == Route.Setup) return@LaunchedEffect

                            val chatRoute = Route.Chat(name, uri)
                            if (backStack.lastOrNull() != chatRoute) {
                                if (backStack.lastOrNull() is Route.Chat) {
                                    backStack.removeAt(backStack.size - 1)
                                }
                                backStack.add(chatRoute)
                            }
                            intentFlow.value = null
                        }
                    }

                    if (backStack.isNotEmpty()) {
                        NavDisplay(
                            modifier = Modifier.fillMaxSize().imePadding(),
                            backStack = backStack,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                            entryProvider = { route ->
                                when (route) {
                                    is Route.Setup -> NavEntry(route) {
                                        SetupScreen(onFolderSelected = { viewModel.selectWorkspace(it) })
                                    }

                                    is Route.ChannelList -> NavEntry(route) {
                                        AdaptiveChat(
                                            workspaceUri = workspaceUri!!,
                                            isMonitoringEnabled = isMonitoringEnabled,
                                            defaultUser = defaultUser,
                                            fileChanges = viewModel.fileChanges,
                                            onMonitoringToggled = { viewModel.setMonitoringEnabled(it) },
                                            onWorkspaceSelected = { viewModel.selectWorkspace(it) },
                                            onSettingsClick = { backStack.add(Route.Settings) }
                                        )
                                    }

                                    is Route.Chat -> NavEntry(route) {
                                        ChatScreen(
                                            channelName = route.channelName,
                                            channelUri = route.channelUri,
                                            defaultUser = defaultUser,
                                            fileChanges = viewModel.fileChanges,
                                            onBack = { backStack.removeAt(backStack.size - 1) }
                                        )
                                    }

                                    is Route.Settings -> NavEntry(route) {
                                        SettingsScreen(
                                            currentDefaultUser = defaultUser,
                                            workspaceUri = workspaceUri,
                                            currentTheme = themePreference,
                                            maxMessages = maxMessages,
                                            isMonitoringEnabled = isMonitoringEnabled,
                                            isInstantPushEnabled = isInstantPushEnabled,
                                            pollForegroundSec = pollForegroundSec,
                                            pollBackgroundSec = pollBackgroundSec,
                                            onDefaultUserChanged = { viewModel.setDefaultUserName(it) },
                                            onWorkspaceSelected = { viewModel.selectWorkspace(it) },
                                            onThemeChanged = { viewModel.setThemePreference(it) },
                                            onMaxMessagesChanged = { viewModel.setMaxMessages(it) },
                                            onMonitoringToggled = { viewModel.setMonitoringEnabled(it) },
                                            onInstantPushToggled = { viewModel.setInstantPushEnabled(it) },
                                            onPollForegroundChanged = { viewModel.setPollForegroundSec(it) },
                                            onPollBackgroundChanged = { viewModel.setPollBackgroundSec(it) },
                                            onBack = { backStack.removeAt(backStack.size - 1) }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveChat(
    workspaceUri: String,
    isMonitoringEnabled: Boolean,
    defaultUser: String,
    fileChanges: kotlinx.coroutines.flow.Flow<Unit>,
    onMonitoringToggled: (Boolean) -> Unit,
    onWorkspaceSelected: (Uri) -> Unit,
    onSettingsClick: () -> Unit
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()

    // The detail pane's content key is "<uri>\n<name>"; the list pane only needs the uri so it
    // can mark the open conversation as selected when both panes are visible.
    val selectedChannelUri = navigator.currentDestination?.contentKey?.substringBefore("\n")

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                ChannelListScreen(
                    workspaceUri = workspaceUri,
                    isMonitoringEnabled = isMonitoringEnabled,
                    fileChanges = fileChanges,
                    selectedChannelUri = selectedChannelUri,
                    onMonitoringToggled = onMonitoringToggled,
                    onWorkspaceSelected = onWorkspaceSelected,
                    onChannelClick = { channel ->
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                channel.uri + "\n" + channel.name
                            )
                        }
                    },
                    onSettingsClick = onSettingsClick
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val contentKey = navigator.currentDestination?.contentKey
                if (contentKey != null) {
                    val parts = contentKey.split("\n", limit = 2)
                    val uri = parts[0]
                    val name = parts.getOrElse(1) { "" }
                    ChatScreen(
                        channelName = name,
                        channelUri = uri,
                        defaultUser = defaultUser,
                        fileChanges = fileChanges,
                        onBack = {
                            scope.launch {
                                navigator.navigateBack()
                            }
                        }
                    )
                } else {
                    EmptyDetailPane()
                }
            }
        }
    )
}

/**
 * Shown in the detail pane on tablets and unfolded devices before a conversation is picked.
 * The pane is large and permanently visible there, so it gets the same expressive treatment
 * as the empty states rather than a bare line of text.
 */
@Composable
private fun EmptyDetailPane() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MaterialTheme.spacing.section),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MorphingHero(
            icon = Icons.Rounded.Forum,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))
        Text(
            text = stringResource(R.string.select_conversation_placeholder),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.small))
        Text(
            text = stringResource(R.string.select_conversation_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
