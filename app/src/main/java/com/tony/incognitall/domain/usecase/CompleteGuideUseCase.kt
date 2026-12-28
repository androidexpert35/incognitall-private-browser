package com.tony.incognitall.domain.usecase

import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.domain.resource.ResourceError
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import com.tony.incognitall.domain.session.SessionCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Applies the choices made in the introductory guide and remembers that it was completed.
 *
 * The guide can end while the private session is still starting. Session startup applies the
 * stored policy by itself, so the choices wait for it: otherwise the two could interleave and the
 * engine could end up with the old level.
 *
 * @property sessionCoordinator Tells when the session is running.
 * @property protectionPolicyProvider Tells the level in use.
 * @property setBackgroundWipeDelayUseCase Applies the choice about leaving the app.
 * @property setProtectionLevelUseCase Applies the level.
 * @property userPreferencesRepository Remembers that the guide was completed.
 */
class CompleteGuideUseCase @Inject constructor(
    private val sessionCoordinator: SessionCoordinator,
    private val protectionPolicyProvider: ProtectionPolicyProvider,
    private val setBackgroundWipeDelayUseCase: SetBackgroundWipeDelayUseCase,
    private val setProtectionLevelUseCase: SetProtectionLevelUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /**
     * @param level The chosen level. If it is already in use, the open session is left alone.
     * @param backgroundWipeDelay The chosen wipe after leaving the app, or `null` for the one
     *        recommended for [level].
     * @param onWaiting Called if the session is not running yet. The first start can wait for the
     *        blocklists as long as the network is missing, so the wait has no limit and the caller
     *        must let the user see the progress of the startup.
     * @return [Resource.Success] once everything is applied and stored, [Resource.Error] otherwise.
     */
    suspend operator fun invoke(
        level: ProtectionLevel,
        backgroundWipeDelay: BackgroundWipeDelay?,
        onWaiting: () -> Unit,
    ): Resource<Unit> = try {
        if (sessionCoordinator.state.value !is SessionState.Active) {
            onWaiting()
            sessionCoordinator.state.first { it is SessionState.Active }
        }
        apply(level, backgroundWipeDelay)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        failure()
    }

    /**
     * The level goes first, because changing it forgets the stored delay. The delay goes last, so
     * that after any failure the one in use is the recommended or the previous one.
     */
    private suspend fun apply(
        level: ProtectionLevel,
        backgroundWipeDelay: BackgroundWipeDelay?,
    ): Resource<Unit> {
        if (level != protectionPolicyProvider.policy.value.level) {
            val change = setProtectionLevelUseCase(level)
            if (change is Resource.Error) return change
        }
        userPreferencesRepository.markGuideCompleted()
        setBackgroundWipeDelayUseCase(level, backgroundWipeDelay)
        return Resource.Success(Unit)
    }

    private fun failure(): Resource<Unit> = Resource.Error(
        ResourceError.ServiceError(
            message = "Guide choices could not be applied",
            errorCode = "GUIDE_APPLY_FAILED",
        )
    )
}
