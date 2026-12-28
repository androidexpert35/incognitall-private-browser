package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.repository.BlocklistRepository
import javax.inject.Inject

/**
 * Determines whether startup can use the persisted blocklists immediately or must refresh them.
 *
 * @property blocklistRepository Source of truth for persisted list availability and freshness.
 */
class GetBlocklistStartupRequirementUseCase @Inject constructor(
    private val blocklistRepository: BlocklistRepository,
) {

    /**
     * @return The refresh requirement that should drive the startup UX.
     */
    suspend operator fun invoke(): BlocklistStartupRequirement =
        blocklistRepository.getStartupRefreshRequirement()
}
