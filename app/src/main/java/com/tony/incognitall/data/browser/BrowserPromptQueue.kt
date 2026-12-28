package com.tony.incognitall.data.browser

import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.domain.repository.BrowserPromptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the active page's unanswered prompts in memory and completes each one exactly once.
 *
 * An entry leaves the queue before its callback runs, so a late tap, an engine dismissal, and a
 * session wipe can never complete the same prompt twice. Main thread only.
 *
 * @property nowMillis Monotonic clock used to detect dialog floods.
 */
@Singleton
class BrowserPromptQueue internal constructor(
    private val nowMillis: () -> Long,
) : BrowserPromptRepository {

    @Inject
    constructor() : this({ TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) })

    private class Entry(val prompt: BrowserPrompt, val onResponse: (BrowserPromptResponse) -> Unit)

    private val entries = LinkedHashMap<Long, Entry>()
    private val _activePrompt = MutableStateFlow<BrowserPrompt?>(null)
    private var nextId = 0L
    private var lastScriptDialogAt: Long? = null
    private var rapidScriptDialogs = 0

    override val activePrompt: StateFlow<BrowserPrompt?> = _activePrompt.asStateFlow()

    /**
     * Adds a prompt behind those already waiting.
     *
     * A page that keeps reopening script dialogs would trap the user. When several in a row are
     * closed within a second of appearing, the next ones are dismissed until the page pauses.
     *
     * @param create Builds the prompt with its assigned identifier.
     * @param onResponse Receives the single answer.
     * @return The identifier assigned to the prompt.
     */
    fun enqueue(
        create: (Long) -> BrowserPrompt,
        onResponse: (BrowserPromptResponse) -> Unit,
    ): Long {
        val id = nextId++
        val prompt = create(id)
        if (prompt.isScriptDialog() && isFlooding()) {
            onResponse(BrowserPromptResponse.Dismissed)
            return id
        }
        entries[id] = Entry(prompt, onResponse)
        publish()
        return id
    }

    /**
     * Replaces the content of a waiting prompt, for example when a page changes its menu options.
     *
     * @param prompt New content carrying the identifier of the prompt to replace.
     */
    fun update(prompt: BrowserPrompt) {
        val entry = entries[prompt.id] ?: return
        entries[prompt.id] = Entry(prompt, entry.onResponse)
        publish()
    }

    override fun respond(id: Long, response: BrowserPromptResponse) {
        val entry = entries.remove(id) ?: return
        publish()
        entry.onResponse(response)
    }

    /** Dismisses every waiting prompt because its page is no longer in front of the user. */
    fun dismissAll() {
        entries.keys.toList().forEach { id -> respond(id, BrowserPromptResponse.Dismissed) }
        lastScriptDialogAt = null
        rapidScriptDialogs = 0
    }

    private fun isFlooding(): Boolean {
        val now = nowMillis()
        val isRapid = lastScriptDialogAt?.let { now - it < RAPID_DIALOG_MILLIS } ?: false
        lastScriptDialogAt = now
        rapidScriptDialogs = if (isRapid) rapidScriptDialogs + 1 else 0
        return rapidScriptDialogs >= MAX_RAPID_DIALOGS
    }

    private fun publish() {
        _activePrompt.value = entries.values.firstOrNull()?.prompt
    }

    private fun BrowserPrompt.isScriptDialog(): Boolean =
        this is BrowserPrompt.Alert || this is BrowserPrompt.Confirm || this is BrowserPrompt.Text

    private companion object {
        const val RAPID_DIALOG_MILLIS = 1_000L
        const val MAX_RAPID_DIALOGS = 5
    }
}
