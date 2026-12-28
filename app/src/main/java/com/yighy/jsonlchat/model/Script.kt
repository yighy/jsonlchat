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
