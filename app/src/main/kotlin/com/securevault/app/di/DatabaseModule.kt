package com.securevault.app.di

import android.content.Context
import androidx.room.Room
import com.securevault.app.data.local.db.VaultDatabase
import com.securevault.app.data.local.db.dao.FolderDao
import com.securevault.app.data.local.db.dao.IntruderDao
import com.securevault.app.data.local.db.dao.MediaDao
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
    fun provideVaultDatabase(@ApplicationContext context: Context): VaultDatabase =
        Room.databaseBuilder(context, VaultDatabase::class.java, VaultDatabase.DATABASE_NAME)
            // No fallbackToDestructiveMigration in production — real migrations should be
            // added as the schema evolves. Left permissive here only for v1 pre-release iteration.
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()

    @Provides
    fun provideMediaDao(db: VaultDatabase): MediaDao = db.mediaDao()

    @Provides
    fun provideFolderDao(db: VaultDatabase): FolderDao = db.folderDao()

    @Provides
    fun provideIntruderDao(db: VaultDatabase): IntruderDao = db.intruderDao()
}
