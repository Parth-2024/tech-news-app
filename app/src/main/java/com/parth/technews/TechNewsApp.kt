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
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.parth.technews.account.Account
import com.parth.technews.account.AccountSync
import com.parth.technews.account.Cloud
import com.parth.technews.account.FirebaseAccount
import com.parth.technews.account.FirestoreCloud
import com.parth.technews.data.Downloads
import com.parth.technews.data.Help
import com.parth.technews.data.HttpDownloads
import com.parth.technews.data.HttpHelp
import com.parth.technews.data.NewsDao
import com.parth.technews.data.NewsDatabase
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.PhonePhotos
import com.parth.technews.data.Photos
import com.parth.technews.data.Settings
import com.parth.technews.data.minutes
import com.parth.technews.widget.updateWidgets
import com.parth.technews.work.DownloadWorker
import com.parth.technews.work.LateNews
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@HiltAndroidApp
class TechNewsApp : Application(), Configuration.Provider {
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var alarm: MorningAlarm
    @Inject lateinit var news: NewsRepository
    @Inject lateinit var settings: Settings
    @Inject lateinit var late: LateNews
    @Inject lateinit var account: AccountSync

    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()

    override fun onCreate() {
        super.onCreate()
        DownloadWorker.schedule(this)
        val scope = CoroutineScope(Dispatchers.Default)
        // Also when the time came from the reader's account.
        scope.launch { combine(settings.revealTime, late.wanted, ::Pair).distinctUntilChanged().collect { alarm.set() } }
        scope.launch { account.keepUp() }
        if (BuildConfig.FIREBASE_PROJECT.isNotEmpty()) scope.launch {
            settings.crashReports.collect { FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(it) }
        }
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

    @Provides fun account(firebase: FirebaseAccount): Account = firebase

    @Provides fun cloud(firestore: FirestoreCloud): Cloud = firestore

    @Provides fun help(http: HttpHelp): Help = http

    @Provides fun downloads(http: HttpDownloads): Downloads = http

    @Provides @Singleton
    fun settings(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}
