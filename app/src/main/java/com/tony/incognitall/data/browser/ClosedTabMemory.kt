package com.tony.incognitall.data.browser

/**
 * Addresses of the tabs the user closed last, so that one closed by mistake can be opened again.
 *
 * They are kept in the memory of the process only and are never written or logged. Nothing but the
 * address is kept: no title, picture, history or form content. Not thread-safe; [TabManagerImpl]
 * guards it with its lock.
 */
internal class ClosedTabMemory {
    private val addresses = ArrayDeque<String>()

    val isEmpty: Boolean get() = addresses.isEmpty()

    /**
     * Off until a protection level allows it. Switching it off also forgets what there is.
     */
    var isEnabled: Boolean = false
        set(value) {
            field = value
            if (!value) clear()
        }

    /**
     * Remembers [address], and forgets the oldest one beyond [CAPACITY]. Only web addresses are
     * kept: opening any other again would load what a page supplied with the app's own privileges.
     */
    fun remember(address: String) {
        val isWebAddress = address.startsWith("https://") || address.startsWith("http://")
        if (!isEnabled || !isWebAddress) return
        if (addresses.size == CAPACITY) addresses.removeFirst()
        addresses.addLast(address)
    }

    /** Returns the address closed last and forgets it, or `null` when there is none. */
    fun takeLast(): String? = addresses.removeLastOrNull()

    fun clear() = addresses.clear()

    companion object {
        /** Enough to undo a few mistakes without becoming a history. */
        const val CAPACITY = 10
    }
}
