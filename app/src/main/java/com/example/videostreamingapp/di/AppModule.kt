package com.example.videostreamingapp.di

import com.example.videostreamingapp.data.repository.FirebaseAuthRepository
import com.example.videostreamingapp.data.repository.FirestoreAdminRepository
import com.example.videostreamingapp.data.repository.FirestoreVideoRepository
import com.example.videostreamingapp.data.repository.FirestoreWatchHistoryRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinApiService
import com.example.videostreamingapp.data.jellyfin.JellyfinConfig
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinSessionManager
import com.example.videostreamingapp.data.jellyfin.JellyfinVideoRepository
import com.example.videostreamingapp.domain.repository.AdminRepository
import com.example.videostreamingapp.domain.repository.AuthRepository
import com.example.videostreamingapp.domain.repository.VideoRepository
import com.example.videostreamingapp.domain.repository.WatchHistoryRepository
import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.videostreamingapp.data.local.VideoProgressRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response as OkResponse
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    // ---------- Firebase ----------

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides
    @Singleton
    fun provideAuthRepository(firebaseAuth: FirebaseAuth): AuthRepository {
        return FirebaseAuthRepository(firebaseAuth)
    }

    @Provides
    @Singleton
    fun provideVideoRepository(firebaseFirestore: FirebaseFirestore): VideoRepository {
        return FirestoreVideoRepository(firebaseFirestore)
    }

    @Provides
    @Singleton
    fun provideAdminRepository(firebaseFirestore: FirebaseFirestore): AdminRepository {
        return FirestoreAdminRepository(firebaseFirestore)
    }

    @Provides
    @Singleton
    fun provideDrivePlayerRepository(): com.example.videostreamingapp.data.drive.DrivePlayerRepository {
        return com.example.videostreamingapp.data.drive.DrivePlayerRepository()
    }

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("video_progress_prefs") }
    }

    @Provides
    @Singleton
    fun provideVideoProgressRepository(dataStore: DataStore<Preferences>): VideoProgressRepository {
        return VideoProgressRepository(dataStore)
    }

    @Provides
    @Singleton
    fun provideWatchHistoryRepository(firebaseFirestore: FirebaseFirestore): WatchHistoryRepository {
        return FirestoreWatchHistoryRepository(firebaseFirestore)
    }

    // ---------- Jellyfin networking ----------

    @Provides
    @Singleton
    fun provideJellyfinConfig(): JellyfinConfig = JellyfinConfig.fromBuildConfig()

    /**
     * Adds Jellyfin's required authorization header to every Retrofit call.
     * The token comes from the session manager (cached sign-in); the API
     * key is used as a fallback so the very first request can still hit
     * /Users/Public if the server allows it.
     */
    @Provides
    @Singleton
    fun provideJellyfinAuthInterceptor(
        sessionProvider: Provider<JellyfinSessionManager>,
        config: JellyfinConfig
    ): Interceptor = Interceptor { chain ->
        val original = chain.request()
        val token = sessionProvider.get().currentSession()?.token ?: config.apiKey
        val authorized = original.newBuilder()
            .header("Authorization", "MediaBrowser Token=\"$token\"")
            .header("X-Emby-Token", token)
            .header("Accept", "application/json")
            .header("X-Emby-Client", "StreamVault")
            .header("X-Emby-Device-Name", "Android")
            .header("X-Emby-Device-Id", "android-streamvault")
            .build()
        chain.proceed(authorized)
    }

    /**
     * Re-authenticates once if a downstream call returns HTTP 401, then
     * retries the original request with the new token. Uses [Provider] so
     * Hilt can lazily resolve the session manager and avoid a cycle.
     */
    @Provides
    @Singleton
    fun provideJellyfinAuthenticator(
        sessionProvider: Provider<JellyfinSessionManager>
    ): Authenticator =
        Authenticator { _: Route?, response: OkResponse ->
            if (response.priorResponse != null) return@Authenticator null
            val refreshed = runBlocking { runCatching { sessionProvider.get().refresh() }.getOrNull() }
                ?: return@Authenticator null
            val token = refreshed.token
            response.request.newBuilder()
                .header("Authorization", "MediaBrowser Token=\"$token\"")
                .header("X-Emby-Token", token)
                .build()
        }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        jellyfinAuthInterceptor: Interceptor,
        jellyfinAuthenticator: Authenticator
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .addInterceptor(jellyfinAuthInterceptor)
            .authenticator(jellyfinAuthenticator)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(config: JellyfinConfig, okHttpClient: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl("${config.normalizedBaseUrl}/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun provideJellyfinApiService(retrofit: Retrofit): JellyfinApiService =
        retrofit.create(JellyfinApiService::class.java)

    @Provides
    @Singleton
    fun provideJellyfinSessionManager(
        apiProvider: Provider<JellyfinApiService>,
        config: JellyfinConfig
    ): JellyfinSessionManager =
        JellyfinSessionManager(apiProvider = apiProvider, config = config)

    @Provides
    @Singleton
    fun provideJellyfinRepository(
        apiProvider: Provider<JellyfinApiService>,
        config: JellyfinConfig,
        sessionProvider: Provider<JellyfinSessionManager>
    ): JellyfinRepository = JellyfinRepository(
        apiProvider = apiProvider,
        config = config,
        sessionProvider = sessionProvider
    )

    @Provides
    @Singleton
    fun provideJellyfinVideoRepository(jellyfinRepository: JellyfinRepository): JellyfinVideoRepository =
        JellyfinVideoRepository(jellyfinRepository)
}