package com.yighy.jsonlchat.script

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Who is writing in which conversation, as announced by scripts the app did not launch itself.
 *
 * An announcement is only ever shown, and soon forgotten: it may come from any app, and the
 * message it promises may never come. Confined to the thread of [scope].
 */
class TypingMonitor(private val scope: CoroutineScope) {
    private val _typing = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Names of those writing, by conversation name in lowercase. */
    val typing = _typing.asStateFlow()

    private val expiries = mutableMapOf<String, Job>()

    /** Without a [user], nobody is writing there any more. */
    fun announce(conversation: String?, user: String?) {
        val key = keyOf(conversation?.trim().orEmpty())
        val name = user.orEmpty().filterNot { it.isISOControl() }.trim().take(MAX_NAME)
        if (key.isEmpty() || key.length > MAX_NAME) return
        expiries.remove(key)?.cancel()
        if (name.isEmpty()) {
            _typing.update { it - key }
            return
        }
        if (key !in _typing.value && _typing.value.size >= MAX_CONVERSATIONS) return
        _typing.update { it + (key to name) }
        expiries[key] = scope.launch {
            delay(EXPIRY_MS)
            expiries.remove(key)
            _typing.update { it - key }
        }
    }

    /** What was promised has been written, or nobody is looking any more. */
    fun clear() {
        expiries.values.forEach { it.cancel() }
        expiries.clear()
        _typing.value = emptyMap()
    }

    companion object {
        const val EXPIRY_MS = 45_000L
        const val MAX_NAME = 60
        const val MAX_CONVERSATIONS = 20

        fun keyOf(conversation: String) = conversation.lowercase()
    }
}
