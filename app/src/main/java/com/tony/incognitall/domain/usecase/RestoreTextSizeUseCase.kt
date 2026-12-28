package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.PageTools
import com.tony.incognitall.domain.repository.TextSizeRepository
import javax.inject.Inject

/**
 * Gives pages the text size the user chose in an earlier session.
 *
 * @property textSizeRepository Holds the size.
 * @property pageTools Applies it.
 */
class RestoreTextSizeUseCase @Inject constructor(
    private val textSizeRepository: TextSizeRepository,
    private val pageTools: PageTools,
) {
    /** Must run on the main thread, once the session is active and before the first page. */
    suspend operator fun invoke() {
        textSizeRepository.load()
        pageTools.setTextSize(textSizeRepository.textSize.value)
    }
}
