package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.repository.BlocklistRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Refreshes startup blocklists while emitting progress updates suitable for the startup overlay.
 *
 * @property blocklistRepository Source of truth for startup blocklist refreshes.
 */
class RefreshBlocklistsForStartupUseCase @Inject constructor(
    private val blocklistRepository: BlocklistRepository,
) {

    /**
     * @return A cancellable progress stream for the active startup refresh sequence.
     */
    operator fun invoke(): Flow<BlocklistRefreshState> = blocklistRepository.refreshForStartup()
}
