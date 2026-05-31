package com.spatiumapps.exo.audiobooks.feature.player.di

import com.spatiumapps.exo.audiobooks.feature.player.player.Media3PlayerEngine
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayerModule {
    @Binds
    @Singleton
    abstract fun bindPlayerEngine(impl: Media3PlayerEngine): PlayerEngine
}
