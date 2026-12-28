package com.tony.incognitall.testing

import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.domain.repository.PageTools

/** Records what the ViewModel asks of the page, in order. */
class FakePageTools : PageTools {
    val calls = mutableListOf<String>()

    /** Answer to every search; an exception is thrown instead when [failure] is set. */
    var result: FindInPageResult? = FindInPageResult(1, 3)
    var failure: Exception? = null

    override suspend fun findInPage(query: String, backwards: Boolean): FindInPageResult? {
        calls += if (backwards) "previous $query" else "next $query"
        failure?.let { throw it }
        return result
    }

    override fun setDesktopSite(enabled: Boolean) {
        calls += "desktop $enabled"
    }

    override fun setTextSize(percent: Int) {
        calls += "text $percent"
    }

    override fun clearFindInPage() {
        calls += "clear"
    }
}
