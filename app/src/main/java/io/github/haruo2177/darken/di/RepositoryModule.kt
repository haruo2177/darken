package io.github.haruo2177.darken.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.haruo2177.darken.data.repository.DataStoreDimRepository
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindDimRepository(impl: DataStoreDimRepository): DimRepository
}
