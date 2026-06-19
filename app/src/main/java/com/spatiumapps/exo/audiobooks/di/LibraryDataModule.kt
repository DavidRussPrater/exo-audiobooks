package com.spatiumapps.exo.audiobooks.di

import com.spatiumapps.exo.audiobooks.core.database.ExoAudiobooksDatabase
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookDao
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookPlaybackPreferencesDao
import com.spatiumapps.exo.audiobooks.core.database.dao.ChapterDao
import com.spatiumapps.exo.audiobooks.core.database.dao.LibraryRootDao
import com.spatiumapps.exo.audiobooks.core.database.dao.PlaybackProgressDao
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.library.data.repository.impl.LibraryRepositoryImpl
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LibraryDataModule {
    @Provides
    @Singleton
    fun provideLibraryRepository(
        database: ExoAudiobooksDatabase,
        audiobookDao: AudiobookDao,
        audiobookPlaybackPreferencesDao: AudiobookPlaybackPreferencesDao,
        chapterDao: ChapterDao,
        playbackProgressDao: PlaybackProgressDao,
        libraryRootDao: LibraryRootDao,
        libraryScanner: LibraryScanner,
    ): LibraryRepository =
        LibraryRepositoryImpl(
            database = database,
            audiobookDao = audiobookDao,
            audiobookPlaybackPreferencesDao = audiobookPlaybackPreferencesDao,
            chapterDao = chapterDao,
            playbackProgressDao = playbackProgressDao,
            libraryRootDao = libraryRootDao,
            libraryScanner = libraryScanner,
        )
}
