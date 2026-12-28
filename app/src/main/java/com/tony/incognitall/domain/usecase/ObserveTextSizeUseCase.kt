package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.TextSizeRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Follows the text size of pages.
 *
 * @property textSizeRepository Holds the size.
 */
class ObserveTextSizeUseCase @Inject constructor(
    private val textSizeRepository: TextSizeRepository,
) {
    /** @return The size in percent, starting with the current one. */
    operator fun invoke(): StateFlow<Int> = textSizeRepository.textSize
}
