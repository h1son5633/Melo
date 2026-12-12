package io.github.h1son5633.melo.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.h1son5633.melo.data.local.MeloDatabase
import io.github.h1son5633.melo.data.local.SessionStore
import io.github.h1son5633.melo.source.SourceRegistry
import io.github.h1son5633.melo.source.kugou.KugouSource
import io.github.h1son5633.melo.source.netease.NeteaseSource
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideSessionStore(@ApplicationContext context: Context): SessionStore = SessionStore(context)

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MeloDatabase =
        Room.databaseBuilder(context, MeloDatabase::class.java, "melo.db")
            .addMigrations(MeloDatabase.MIGRATION_1_2, MeloDatabase.MIGRATION_2_3)
            .build()

    @Provides @Singleton
    fun provideSourceRegistry(store: SessionStore): SourceRegistry =
        SourceRegistry(listOf(NeteaseSource(store), KugouSource(store)))
}
