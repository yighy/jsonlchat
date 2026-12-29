package com.yighy.jsonlchat.model

import kotlinx.serialization.Serializable

/** The Termux commands tied to one conversation. A blank command is switched off. */
@Serializable
data class ScriptConfig(
    /** Run once after the user has written, to get an answer. */
    val replyCommand: String = "",
    /** Run now and then, so that the script may speak first. */
    val checkCommand: String = ""
) {
    val isEmpty: Boolean get() = replyCommand.isBlank() && checkCommand.isBlank()
}

/** How the runs of a check command went, as nothing else shows when they fail. */
@Serializable
data class CheckHistory(
    val lastAt: Long,
    /** Null when the last run went well. */
    val lastFailure: ScriptFailure? = null,
    val failedAt: Long? = null,
    /** The latest failure, kept while later runs go well: a script may only fail when it has something to say. */
    val failure: ScriptFailure? = null
)

enum class ScriptKind { REPLY, CHECK, TEST }

/** Why a script gave nothing, kept until the next attempt so the chat can show it. */
@Serializable
data class ScriptFailure(val reason: Reason, val detail: String = "") {
    enum class Reason {
        TERMUX_MISSING,
        PERMISSION_DENIED,
        EXTERNAL_APPS_BLOCKED,
        COULD_NOT_START,
        SCRIPT_FAILED,
        NO_ANSWER,
        TIMED_OUT
    }
}
