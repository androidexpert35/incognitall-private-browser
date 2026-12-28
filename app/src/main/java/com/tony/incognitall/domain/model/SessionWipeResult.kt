package com.tony.incognitall.domain.model

/**
 * Summarises terminal cleanup without retaining exception messages, paths, URLs, or content.
 *
 * @property failedSteps Mandatory operations that could not be completed.
 */
data class SessionWipeResult(
    val failedSteps: Set<SessionWipeStep> = emptySet(),
) {
    /** `true` only when every mandatory cleanup step completed successfully. */
    val completedCleanly: Boolean
        get() = failedSteps.isEmpty()
}
