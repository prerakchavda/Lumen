package com.seerflix.tv.core.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.seerflix.tv.BuildConfig
import com.seerflix.tv.core.model.ServerScopedId
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class JellyfinClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SeerrClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeneralClient

/**
 * Plain client (no base-URL rewriting, no auth headers) that honours the user's
 * "trust self-signed certificates" toggle. Use it for absolute media URLs that may point at
 * the user's own server (Jellyfin images, streams, external subtitle files).
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MediaClient

/**
 * Dedicated client for ExoPlayer video/HLS streaming: shares the Jellyfin/Media connection pool
 * and TLS socket factory, but has its own [Dispatcher] so Coil artwork/trickplay bursts never
 * starve media segment fetches.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PlayerClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        // Request bodies must carry values even when they equal the Kotlin default
        // (e.g. PlaybackPositionTicks = 0 to clear resume, the DeviceProfile's DirectPlay /
        // Transcoding profiles), otherwise kotlinx drops them and the server sees `{}`.
        encodeDefaults = true
        // ...but omit nulls rather than sending `"serverId": null` style fields.
        explicitNulls = false
    }

    /**
     * OkHttp's default allows only 5 concurrent calls per host, and every API call is queued
     * under its placeholder host (seerr.local / jellyfin.local) before the URL is rewritten. A
     * cold Home load fans out dozens of Seerr calls, so the default serialized them in fives.
     */
    private fun apiDispatcher(): Dispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }

    private fun loggingInterceptor(): HttpLoggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader(JELLYFIN_USER_TOKEN_HEADER)
        redactHeader("X-Api-Key")
        redactHeader("Cookie")
        redactHeader("Set-Cookie")
    }

    @Provides
    @Singleton
    @JellyfinClient
    fun provideJellyfinOkHttp(prefs: SessionPreferences): OkHttpClient {
        val logging = loggingInterceptor()
        return OkHttpClient.Builder()
            .dispatcher(apiDispatcher())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .applyDynamicSelfSignedTrust(prefs)
            .addInterceptor(
                FailoverBaseUrlInterceptor(
                    resolveServerFromHost = true,
                    candidatesProvider = { serverId -> prefs.urlCandidatesFor(serverId) },
                    onResolvedUrl = { serverId, url -> prefs.onResolvedServerUrl(serverId, url) }
                )
            )
            .addInterceptor(JellyfinAuthInterceptor(prefs))
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    @SeerrClient
    fun provideSeerrOkHttp(prefs: SessionPreferences): OkHttpClient {
        val logging = loggingInterceptor()
        return OkHttpClient.Builder()
            .dispatcher(apiDispatcher())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .applyDynamicSelfSignedTrust(prefs)
            .cookieJar(SeerrSessionCookieJar(prefs))
            .addInterceptor(
                FailoverBaseUrlInterceptor(
                    candidatesProvider = { prefs.seerrUrlCandidates },
                    onResolvedUrl = { _, url -> prefs.cachedResolvedSeerrUrl = url }
                )
            )
            .addInterceptor(logging)
            .addNetworkInterceptor(SeerrAuthInterceptor(prefs))
            .build()
    }

    @Provides
    @Singleton
    @GeneralClient
    fun provideGeneralOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    @MediaClient
    fun provideMediaOkHttp(
        @JellyfinClient jellyfin: OkHttpClient
    ): OkHttpClient = jellyfin.newBuilder()
        // Derived from the Jellyfin API client so streams, subtitles and artwork reuse its
        // connection pool *and* its TLS socket factory: OkHttp only reuses a pooled connection
        // when the SSL config is the same instance, so a separately-built client paid a fresh
        // TCP+TLS handshake before the first video bytes. No URL rewriting / auth headers here.
        .apply {
            interceptors().clear()
            networkInterceptors().clear()
        }
        // Own dispatcher: artwork / subtitle fetches don't compete with API calls for slots.
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 8 })
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    @PlayerClient
    fun providePlayerOkHttp(
        @MediaClient media: OkHttpClient
    ): OkHttpClient = media.newBuilder()
        // Dedicated dispatcher so Coil artwork / trickplay bursts never starve ExoPlayer segments,
        // while still sharing the ConnectionPool and SSLSocketFactory with Jellyfin/Media clients.
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 8 })
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideJellyfinApi(
        @JellyfinClient okHttpClient: OkHttpClient,
        json: Json
    ): JellyfinApi = buildJellyfinApi(okHttpClient, json, ServerScopedId.HOME)

    @Provides
    @Singleton
    fun provideSeerrApi(
        @SeerrClient okHttpClient: OkHttpClient,
        json: Json
    ): SeerrApi = Retrofit.Builder()
        .baseUrl("http://seerr.local/")
        .client(okHttpClient)
        .addConverterFactory(UnitConverterFactory)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SeerrApi::class.java)

    /**
     * Public Trakt charts. Only the app's Trakt client id is sent (no user account); when the
     * build has no id, [com.seerflix.tv.core.data.TraktCharts] never calls this.
     */
    @Provides
    @Singleton
    fun provideTraktApi(
        @GeneralClient general: OkHttpClient,
        json: Json
    ): TraktApi = Retrofit.Builder()
        .baseUrl("https://api.trakt.tv/")
        .client(
            general.newBuilder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("Content-Type", "application/json")
                            .header("trakt-api-version", "2")
                            .header("trakt-api-key", BuildConfig.TRAKT_CLIENT_ID)
                            .header("User-Agent", "Lumen/${BuildConfig.VERSION_NAME}")
                            .build()
                    )
                }
                .build()
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TraktApi::class.java)
}
