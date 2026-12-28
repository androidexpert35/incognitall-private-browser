package com.tony.incognitall.domain.model

/**
 * The user's answer to a [BrowserPrompt].
 *
 * Answers that carry user input are plain classes rather than data classes, so their content
 * cannot reach a log through a generated `toString()`.
 */
sealed interface BrowserPromptResponse {

    /** The prompt was closed without an answer. */
    data object Dismissed : BrowserPromptResponse

    /** The user accepted an alert, a confirmation, or leaving the page. */
    data object Accepted : BrowserPromptResponse

    /** The user explicitly declined a confirmation or leaving the page. */
    data object Declined : BrowserPromptResponse

    /**
     * Text or an HTML-formatted date or time.
     *
     * @property value The submitted value; empty clears a date or time input.
     */
    class Value(val value: String) : BrowserPromptResponse

    /**
     * HTTP authentication credentials.
     *
     * @property username Entered user name; ignored for password-only requests.
     * @property password Entered password.
     */
    class Credentials(val username: String, val password: String) : BrowserPromptResponse

    /**
     * Selected rows of a menu.
     *
     * @property ids Identifiers of the selected [PromptChoice] rows.
     */
    class Selection(val ids: List<String>) : BrowserPromptResponse
}
