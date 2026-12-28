package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import kotlinx.coroutines.flow.StateFlow

/** Lets the UI show the questions a page asks and return the user's answers. */
interface BrowserPromptRepository {

    /** The prompt to show now, or `null` when the page is not waiting for the user. */
    val activePrompt: StateFlow<BrowserPrompt?>

    /**
     * Completes the prompt identified by [id]. Does nothing if it was already completed.
     *
     * Must be called on the main thread.
     *
     * @param id Identifier of the prompt being answered.
     * @param response The user's answer.
     */
    fun respond(id: Long, response: BrowserPromptResponse)
}
