package com.spatiumapps.exo.audiobooks.di

import android.content.Context
import com.spatiumapps.exo.audiobooks.core.storage.AndroidLibraryScanner
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    @Singleton
    fun provideLibraryScanner(@ApplicationContext context: Context): LibraryScanner {
        return AndroidLibraryScanner(context)
    }
}
