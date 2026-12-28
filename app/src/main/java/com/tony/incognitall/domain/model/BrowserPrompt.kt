package com.tony.incognitall.domain.model

/**
 * A question the current page asks the user, waiting for exactly one [BrowserPromptResponse].
 *
 * Prompt text comes from the page and is browsing data: it must stay in memory and must never be
 * logged or persisted.
 */
sealed interface BrowserPrompt {

    /** Identifies this prompt while it is waiting for an answer. */
    val id: Long

    /**
     * A message with nothing to decide (`alert()`).
     *
     * @property title Heading supplied by the engine, if any.
     * @property message Text supplied by the page.
     */
    data class Alert(
        override val id: Long,
        val title: String,
        val message: String,
    ) : BrowserPrompt

    /**
     * A yes-or-no question (`confirm()`).
     *
     * @property title Heading supplied by the engine, if any.
     * @property message Text supplied by the page.
     */
    data class Confirm(
        override val id: Long,
        val title: String,
        val message: String,
    ) : BrowserPrompt

    /**
     * A request for a line of text (`prompt()`).
     *
     * @property title Heading supplied by the engine, if any.
     * @property message Text supplied by the page.
     * @property defaultValue Initial content of the text field.
     */
    data class Text(
        override val id: Long,
        val title: String,
        val message: String,
        val defaultValue: String,
    ) : BrowserPrompt

    /**
     * An HTTP authentication request.
     *
     * @property host Server asking for the credentials, shown so the user can judge the request.
     * @property username User name already known to the engine, or empty.
     * @property isPasswordOnly `true` when no user name is needed.
     * @property isRetry `true` when the server rejected the previous credentials.
     */
    data class Credentials(
        override val id: Long,
        val host: String,
        val username: String,
        val isPasswordOnly: Boolean,
        val isRetry: Boolean,
    ) : BrowserPrompt

    /**
     * A selection menu (`<select>`).
     *
     * @property title Heading supplied by the engine, if any.
     * @property choices Rows in display order, with option groups flattened.
     * @property isMultiple Whether several rows may be selected together.
     */
    data class Choice(
        override val id: Long,
        val title: String,
        val choices: List<PromptChoice>,
        val isMultiple: Boolean,
    ) : BrowserPrompt

    /**
     * A date or time input.
     *
     * @property type Kind of value the page expects.
     * @property value Current value in HTML format, or empty.
     * @property minValue Earliest allowed value in HTML format, or empty.
     * @property maxValue Latest allowed value in HTML format, or empty.
     */
    data class DateTime(
        override val id: Long,
        val type: DateTimePromptType,
        val value: String,
        val minValue: String,
        val maxValue: String,
    ) : BrowserPrompt

    /** Asks whether to leave a page that may hold unsaved input (`beforeunload`). */
    data class LeavePage(override val id: Long) : BrowserPrompt
}
