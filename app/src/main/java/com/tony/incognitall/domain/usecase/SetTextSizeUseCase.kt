package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.domain.repository.PageTools
import com.tony.incognitall.domain.repository.TextSizeRepository
import javax.inject.Inject

/**
 * Changes the text size of all pages and keeps it for the next sessions.
 *
 * @property textSizeRepository Holds the size.
 * @property pageTools Applies it.
 */
class SetTextSizeUseCase @Inject constructor(
    private val textSizeRepository: TextSizeRepository,
    private val pageTools: PageTools,
) {
    /**
     * Must run on the main thread.
     *
     * @param percent Wanted size; the nearest one that [TextSize] allows is used.
     */
    suspend operator fun invoke(percent: Int) {
        val size = TextSize.nearest(percent)
        pageTools.setTextSize(size)
        textSizeRepository.save(size)
    }
}
