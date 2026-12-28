package com.tony.incognitall.di

import com.tony.incognitall.data.session.SessionCoordinatorImpl
import com.tony.incognitall.domain.session.SessionCoordinator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Wires the process-scoped reliable session state machine.
 *
 * The background-wipe timing is no longer a build-time constant: it is owned by the active
 * protection level and read from [com.tony.incognitall.domain.policy.ProtectionPolicyProvider].
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SessionModule {

    /** @return The only process-scoped [SessionCoordinator] implementation. */
    @Binds
    @Singleton
    abstract fun bindSessionCoordinator(
        impl: SessionCoordinatorImpl,
    ): SessionCoordinator
}
