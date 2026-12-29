package com.parth.technews

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.hilt.work.HiltWorkerFactory
import androidx.room.Room
import androidx.work.Configuration
import com.parth.technews.data.Downloads
import com.parth.technews.data.HttpDownloads
import com.parth.technews.data.NewsDao
import com.parth.technews.data.NewsDatabase
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.PhonePhotos
import com.parth.technews.data.Photos
import com.parth.technews.data.minutes
import com.parth.technews.widget.updateWidgets
import com.parth.technews.work.DownloadWorker
import com.parth.technews.work.MorningAlarm
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@HiltAndroidApp
class TechNewsApp : Application(), Configuration.Provider {
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var alarm: MorningAlarm
    @Inject lateinit var news: NewsRepository

    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()

    override fun onCreate() {
        super.onCreate()
        DownloadWorker.schedule(this)
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { alarm.set() }
        // Keeps the widget the same as the News tab, for example after picking a favourite topic.
        scope.launch { news.headlines(minutes()).collect { updateWidgets(this@TechNewsApp) } }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): NewsDatabase =
        Room.databaseBuilder(context, NewsDatabase::class.java, "news.db").build()

    @Provides fun dao(database: NewsDatabase): NewsDao = database.dao()

    @Provides fun photos(phone: PhonePhotos): Photos = phone

    @Provides fun downloads(http: HttpDownloads): Downloads = http

    @Provides @Singleton
    fun settings(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}
