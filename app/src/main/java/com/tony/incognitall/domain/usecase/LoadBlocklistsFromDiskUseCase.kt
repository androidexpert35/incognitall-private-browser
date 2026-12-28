package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.BlocklistRepository
import javax.inject.Inject

/**
 * Loads persisted blocklists into the in-memory protection engines without downloading updates.
 *
 * @property blocklistRepository Source of the encrypted on-disk blocklists.
 */
class LoadBlocklistsFromDiskUseCase @Inject constructor(
    private val blocklistRepository: BlocklistRepository,
) {

    /**
     * @return The merged rule lines loaded into memory for diagnostic purposes.
     */
    suspend operator fun invoke(): List<String> = blocklistRepository.loadFromDisk()
}
