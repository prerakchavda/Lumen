package com.seerflix.tv.core.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CatalogScope

/** Shared index work survives individual screen closures and isolates failures between servers. */
@Module
@InstallIn(SingletonComponent::class)
object CatalogScopeModule {
    @Provides
    @Singleton
    @CatalogScope
    fun provideScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
