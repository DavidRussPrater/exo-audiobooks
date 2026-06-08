package com.spatiumapps.exo.audiobooks.di

import android.content.Context
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spatiumapps.exo.audiobooks.core.database.ExoAudiobooksDatabase
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookDao
import com.spatiumapps.exo.audiobooks.core.database.dao.ChapterDao
import com.spatiumapps.exo.audiobooks.core.database.dao.LibraryRootDao
import com.spatiumapps.exo.audiobooks.core.database.dao.PlaybackProgressDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): ExoAudiobooksDatabase =
        Room
            .databaseBuilder(
                context,
                ExoAudiobooksDatabase::class.java,
                "exo_audiobooks.db",
            ).addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun provideAudiobookDao(database: ExoAudiobooksDatabase): AudiobookDao = database.audiobookDao()

    @Provides
    fun provideChapterDao(database: ExoAudiobooksDatabase): ChapterDao = database.chapterDao()

    @Provides
    fun providePlaybackProgressDao(database: ExoAudiobooksDatabase): PlaybackProgressDao = database.playbackProgressDao()

    @Provides
    fun provideLibraryRootDao(database: ExoAudiobooksDatabase): LibraryRootDao = database.libraryRootDao()
}

private val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE chapters ADD COLUMN startPositionMs INTEGER NOT NULL DEFAULT 0",
            )
        }
    }
