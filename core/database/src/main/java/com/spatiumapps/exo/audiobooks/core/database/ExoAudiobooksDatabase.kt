package com.spatiumapps.exo.audiobooks.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookDao
import com.spatiumapps.exo.audiobooks.core.database.dao.AudiobookPlaybackPreferencesDao
import com.spatiumapps.exo.audiobooks.core.database.dao.ChapterDao
import com.spatiumapps.exo.audiobooks.core.database.dao.LibraryRootDao
import com.spatiumapps.exo.audiobooks.core.database.dao.PlaybackProgressDao
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.AudiobookPlaybackPreferencesEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.ChapterEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.LibraryRootEntity
import com.spatiumapps.exo.audiobooks.core.database.entity.PlaybackProgressEntity

@Database(
    entities = [
        AudiobookEntity::class,
        AudiobookPlaybackPreferencesEntity::class,
        ChapterEntity::class,
        PlaybackProgressEntity::class,
        LibraryRootEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class ExoAudiobooksDatabase : RoomDatabase() {
    abstract fun audiobookDao(): AudiobookDao

    abstract fun audiobookPlaybackPreferencesDao(): AudiobookPlaybackPreferencesDao

    abstract fun chapterDao(): ChapterDao

    abstract fun playbackProgressDao(): PlaybackProgressDao

    abstract fun libraryRootDao(): LibraryRootDao
}
