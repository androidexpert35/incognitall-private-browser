package com.tony.incognitall.presentation.viewmodel.browser

import java.util.UUID

/**
 * Represents one-shot UI events emitted by the browser screen ViewModel.
 */
sealed interface BrowserEvent {

    /**
     * Requests a transient user-visible error message.
     *
     * @property message Localised message to display.
     */
    data class ShowError(val message: String) : BrowserEvent

    /**
     * Requests that the host Activity capture a PixelCopy snapshot of the GeckoView surface
     * and deliver the encoded bytes to [BrowserViewModel.onThumbnailCaptured].
     *
     * @property tabId ID of the tab whose thumbnail should be updated.
     */
    data class CaptureThumbnail(val tabId: UUID) : BrowserEvent
}
