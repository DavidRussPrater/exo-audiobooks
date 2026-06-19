package com.spatiumapps.exo.audiobooks.feature.player.di

import android.content.Context
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.spatiumapps.exo.audiobooks.feature.player.player.Media3PlayerEngine
import com.spatiumapps.exo.audiobooks.feature.player.player.MediaSessionPlaybackController
import com.spatiumapps.exo.audiobooks.feature.player.player.PlaybackController
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayerModule {
    @Binds
    @Singleton
    abstract fun bindPlayerEngine(impl: Media3PlayerEngine): PlayerEngine

    @Binds
    @Singleton
    abstract fun bindPlaybackController(impl: MediaSessionPlaybackController): PlaybackController

    companion object {
        @Provides
        @Singleton
        fun provideExoPlayer(
            @ApplicationContext context: Context,
        ): ExoPlayer =
            ExoPlayer
                .Builder(context)
                .setAudioAttributes(
                    androidx.media3.common.AudioAttributes
                        .Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH) // Optimized for voice
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    true, // Handle audio focus automatically
                ).setHandleAudioBecomingNoisy(true) // Pause automatically when headphones are unplugged
                .build()
    }
}
