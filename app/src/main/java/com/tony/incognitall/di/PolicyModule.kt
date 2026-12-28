package com.tony.incognitall.di

import com.tony.incognitall.data.policy.ProtectionPolicyProviderImpl
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Wires the process-scoped protection-level policy holder. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PolicyModule {

    /** @return The only process-scoped [ProtectionPolicyProvider] implementation. */
    @Binds
    @Singleton
    abstract fun bindProtectionPolicyProvider(
        impl: ProtectionPolicyProviderImpl,
    ): ProtectionPolicyProvider
}
