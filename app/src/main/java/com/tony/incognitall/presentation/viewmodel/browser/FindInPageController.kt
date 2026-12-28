package com.tony.incognitall.presentation.viewmodel.browser

import com.tony.incognitall.domain.repository.PageTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs the searches of the find bar for [BrowserViewModel].
 *
 * @property scope Scope of the ViewModel.
 * @property pageTools Searches the visible page.
 * @property state Reads the state of the bar; `null` while it is closed.
 * @property onStateChanged Publishes a new state of the bar.
 */
internal class FindInPageController(
    private val scope: CoroutineScope,
    private val pageTools: PageTools,
    private val state: () -> FindInPageUiState?,
    private val onStateChanged: (FindInPageUiState?) -> Unit,
) {
    private var search: Job? = null

    /** Shows an empty bar. */
    fun open() {
        if (state() == null) onStateChanged(FindInPageUiState())
    }

    /** Removes the bar and what it left on the page. Does nothing while the bar is closed. */
    fun close() {
        if (state() == null) return
        search?.cancel()
        onStateChanged(null)
        pageTools.clearFindInPage()
    }

    /** Looks for [query] from the current match on, once the user pauses typing. */
    fun changeQuery(query: String) {
        val current = state() ?: return
        if (query == current.query) return
        search?.cancel()
        if (query.isBlank()) {
            onStateChanged(FindInPageUiState(query = query))
            pageTools.clearFindInPage()
            return
        }
        onStateChanged(current.copy(query = query))
        launchSearch(query, backwards = false, delayMillis = TYPING_PAUSE_MILLIS)
    }

    /** Moves to the next match, or to the previous one when [backwards] is `true`. */
    fun move(backwards: Boolean) {
        val query = state()?.query?.takeIf { it.isNotBlank() } ?: return
        search?.cancel()
        launchSearch(query, backwards, delayMillis = 0)
    }

    private fun launchSearch(query: String, backwards: Boolean, delayMillis: Long) {
        search = scope.launch {
            delay(delayMillis)
            val result = try {
                pageTools.findInPage(query, backwards)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // The page went away or cannot be searched, so there is no count to show.
                null
            }
            state()?.takeIf { it.query == query }?.let { onStateChanged(it.copy(result = result)) }
        }
    }

    private companion object {
        const val TYPING_PAUSE_MILLIS = 150L
    }
}
