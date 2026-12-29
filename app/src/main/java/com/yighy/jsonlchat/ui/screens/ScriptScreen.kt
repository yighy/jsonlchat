package com.yighy.jsonlchat.ui.screens

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.CheckHistory
import com.yighy.jsonlchat.model.ScriptConfig
import com.yighy.jsonlchat.script.ScriptRunner
import com.yighy.jsonlchat.script.TermuxLauncher
import com.yighy.jsonlchat.script.pastFailure
import com.yighy.jsonlchat.ui.components.GroupGap
import com.yighy.jsonlchat.ui.components.GroupTitle
import com.yighy.jsonlchat.ui.components.GroupedSurface
import com.yighy.jsonlchat.ui.components.describe
import com.yighy.jsonlchat.ui.components.groupedBackground
import com.yighy.jsonlchat.ui.components.groupedTopBarColors
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Appended rather than edited in: Termux keeps the last value of a repeated setting. */
private const val ALLOW_COMMAND =
    "mkdir -p ~/.termux && printf '\\nallow-external-apps=true\\n' >> ~/.termux/termux.properties"

/** Where a conversation is tied to a script, with what Termux needs for it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScriptScreen(channelName: String, channelUri: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as MainApplication
    val runner = app.scriptRunner
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()

    var saved by remember { mutableStateOf<ScriptConfig?>(null) }
    var reply by rememberSaveable { mutableStateOf<String?>(null) }
    var check by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(channelUri) {
        val config = app.settingsRepository.scriptFor(channelUri)
        saved = config
        if (reply == null) reply = config.replyCommand
        if (check == null) check = config.checkCommand
    }

    val histories by app.settingsRepository.checkHistories.collectAsState(initial = emptyMap())

    // Read again on return, as all of them may have been changed in the system settings
    var installed by remember { mutableStateOf(true) }
    var permitted by remember { mutableStateOf(true) }
    var unrestricted by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        // On resume: Android asks in a dialog, which only pauses the app
        unrestricted = context.isBatteryUnrestricted()
        onPauseOrDispose { }
    }
    LifecycleStartEffect(Unit) {
        installed = runner.launcher.isInstalled()
        permitted = runner.launcher.hasPermission()
        onStopOrDispose { }
    }
    DisposableEffect(Unit) {
        runner.clearTest()
        onDispose { }
    }
    val testResult by runner.testResult.collectAsState()
    var testing by remember { mutableStateOf(false) }
    LaunchedEffect(testResult) { if (testResult != null) testing = false }
    LaunchedEffect(testing) {
        // Termux may never answer; the button must come back
        delay(15_000)
        testing = false
    }

    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permitted = granted
        // Once refused for good, Android no longer asks: only its settings are left
        if (!granted && activity?.shouldShowRequestPermissionRationale(TermuxLauncher.PERMISSION) == false) {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        }
    }

    fun leave() {
        val config = ScriptConfig(reply.orEmpty().trim(), check.orEmpty().trim())
        if (saved != null && config != saved) {
            scope.launch {
                app.settingsRepository.setScript(channelUri, config)
                app.settingsRepository.setScriptFailure(channelUri, null)
                onBack()
            }
        } else {
            onBack()
        }
    }
    BackHandler(onBack = ::leave)

    Scaffold(
        containerColor = groupedBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.script_title),
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                },
                subtitle = { Text(channelName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = groupedTopBarColors(),
                navigationIcon = {
                    IconButton(onClick = ::leave, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_button)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(MaterialTheme.spacing.large)
        ) {
            Text(
                stringResource(R.string.script_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.large)
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))

            val history = histories[channelUri]
            val isChecked = !saved?.checkCommand.isNullOrBlank() && !check.isNullOrBlank()
            val rows = if (isChecked) 3 else 2
            GroupedSurface(0, rows) {
                CommandField(
                    value = reply.orEmpty(),
                    onValueChange = { reply = it },
                    label = stringResource(R.string.script_reply_label),
                    hint = stringResource(R.string.script_reply_hint),
                    example = "cd ~/bot && python bot.py reply"
                )
            }
            Spacer(modifier = Modifier.height(GroupGap))
            GroupedSurface(1, rows) {
                CommandField(
                    value = check.orEmpty(),
                    onValueChange = { check = it },
                    label = stringResource(R.string.script_check_label),
                    hint = stringResource(R.string.script_check_hint),
                    example = "cd ~/bot && python bot.py check"
                )
            }
            if (isChecked) {
                Spacer(modifier = Modifier.height(GroupGap))
                GroupedSurface(2, rows) { LastRun(history) }
            }
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))

            AnimatedVisibility(visible = !unrestricted && !check.isNullOrBlank()) {
                Column {
                    GroupTitle(stringResource(R.string.battery_title))
                    GroupedSurface(0, 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.large),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                        ) {
                            Text(
                                stringResource(R.string.battery_needed),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(
                                onClick = { context.askBatteryUnrestricted() },
                                shapes = ButtonDefaults.shapes()
                            ) {
                                Text(stringResource(R.string.battery_allow))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.extraLarge))
                }
            }

            GroupTitle(stringResource(R.string.termux_title))
            val step = when {
                !installed -> TermuxStep.INSTALL
                !permitted -> TermuxStep.PERMIT
                else -> TermuxStep.TEST
            }
            GroupedSurface(0, 1) {
                AnimatedContent(targetState = step, label = "termux") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                            .padding(MaterialTheme.spacing.large),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                    ) {
                        when (it) {
                            TermuxStep.INSTALL -> Text(
                                stringResource(R.string.failure_termux_missing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )

                            TermuxStep.PERMIT -> {
                                Text(
                                    stringResource(R.string.termux_permission_needed),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = { askPermission.launch(TermuxLauncher.PERMISSION) },
                                    shapes = ButtonDefaults.shapes()
                                ) {
                                    Text(stringResource(R.string.termux_allow))
                                }
                            }

                            TermuxStep.TEST -> TermuxTest(
                                testing = testing,
                                // The former outcome says nothing of the test under way
                                outcome = testResult.takeIf { !testing },
                                onCopy = {
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("Termux", ALLOW_COMMAND))
                                },
                                onTest = {
                                    testing = true
                                    runner.test(channelUri, channelName)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Context.isBatteryUnrestricted() =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

/**
 * Android allows an app that is seldom opened only a few background runs a day while the phone
 * is not charging, so the scripts would stay silent for hours.
 */
@SuppressLint("BatteryLife")
private fun Context.askBatteryUnrestricted() {
    try {
        startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.fromParts("package", packageName, null)
            )
        )
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

/** What is left to do for Termux to run the commands. */
private enum class TermuxStep { INSTALL, PERMIT, TEST }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TermuxTest(
    testing: Boolean,
    outcome: ScriptRunner.TestResult?,
    onCopy: () -> Unit,
    onTest: () -> Unit
) {
    Text(stringResource(R.string.termux_external_apps), style = MaterialTheme.typography.bodyMedium)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        SelectionContainer {
            Text(
                ALLOW_COMMAND,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(MaterialTheme.spacing.medium)
            )
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        FilledTonalButton(onClick = onCopy, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.copy_command))
        }
        Button(onClick = onTest, shapes = ButtonDefaults.shapes(), enabled = !testing) {
            Text(stringResource(R.string.termux_test))
        }
        if (testing) LoadingIndicator(modifier = Modifier.size(40.dp))
    }
    outcome?.let {
        Text(
            it.failure?.describe(LocalContext.current) ?: stringResource(R.string.termux_test_ok),
            style = MaterialTheme.typography.bodyMediumEmphasized,
            color = if (it.failure == null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error
        )
    }
}

/** When the command to speak first was last run, and how it went: it is silent otherwise. */
@Composable
private fun LastRun(history: CheckHistory?) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(history) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    Column(
        modifier = Modifier.padding(MaterialTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
    ) {
        when {
            history == null -> RunNote(
                stringResource(R.string.last_run_title), stringResource(R.string.last_run_none)
            )

            history.lastFailure != null -> RunNote(
                stringResource(R.string.last_run_failed_title),
                timeAgo(history.lastAt, now) + "\n" + history.lastFailure.describe(LocalContext.current),
                isError = true
            )

            else -> {
                RunNote(
                    stringResource(R.string.last_run_title),
                    stringResource(R.string.last_run_ok, timeAgo(history.lastAt, now))
                )
                pastFailure(history, now)?.let {
                    RunNote(
                        stringResource(R.string.past_failure_title),
                        timeAgo(history.failedAt ?: 0, now) + "\n" + it.describe(LocalContext.current)
                    )
                }
            }
        }
    }
}

@Composable
private fun RunNote(title: String, text: String, isError: Boolean = false) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun timeAgo(at: Long, now: Long): String =
    if (now - at < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.just_now)
    else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()

@Composable
private fun CommandField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
    example: String
) {
    val mono = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(example, style = mono) },
        supportingText = { Text(hint) },
        textStyle = mono,
        // A keyboard that corrects or capitalises would break the command
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(MaterialTheme.spacing.large)
    )
}
