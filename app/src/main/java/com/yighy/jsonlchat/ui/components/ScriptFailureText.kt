package com.yighy.jsonlchat.ui.components

import android.content.Context
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.ScriptFailure.Reason

/** The failure in the user's words, followed by what the script or Termux said, if anything. */
fun ScriptFailure.describe(context: Context): String {
    val text = context.getString(
        when (reason) {
            Reason.TERMUX_MISSING -> R.string.failure_termux_missing
            Reason.PERMISSION_DENIED -> R.string.failure_permission
            Reason.EXTERNAL_APPS_BLOCKED -> R.string.failure_external_apps
            Reason.COULD_NOT_START -> R.string.failure_could_not_start
            Reason.SCRIPT_FAILED -> R.string.failure_script
            Reason.NO_ANSWER -> R.string.failure_no_answer
            Reason.TIMED_OUT -> R.string.failure_timed_out
        }
    )
    return if (detail.isBlank()) text else "$text\n$detail"
}

/** Whether it is solved in the script screen, rather than by trying again. */
val ScriptFailure.isSetupProblem: Boolean
    get() = reason in setOf(Reason.TERMUX_MISSING, Reason.PERMISSION_DENIED, Reason.EXTERNAL_APPS_BLOCKED)
