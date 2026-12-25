package com.seerflix.tv.core.tv

import android.app.Application
import android.content.Context
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.FakeRetrofitApi
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The app as a system-started component finds it: an Application whose Hilt component hands out the
 * real repositories, on top of fake servers and a fake launcher.
 */
internal class FakeTvApp(prefsFile: File) : Application(), GeneratedComponentManager<Any> {
    val jellyfin = FakeRetrofitApi("Jellyfin").apply {
        on("getLibraryItems") { JellyfinItemsResponse() }
        on("getPersons") { JellyfinItemsResponse() }
    }
    val seerr = FakeRetrofitApi("Seerr")
    val launcher = FakeLauncherProvider()
    val prefs = SessionPreferences(
        prefsFile,
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    )

    private val component = Component()

    override fun getApplicationContext(): Context = this
    override fun generatedComponent(): Any = component

    private inner class Component :
        GeneratedComponent,
        RequestReadyWorker.WorkerEntryPoint,
        SeerflixSearchProvider.SearchProviderEntryPoint {
        private val jellyfinApi = jellyfin.create<JellyfinApi>()
        private val seerrApi = seerr.create<SeerrApi>()
        private val catalog = UnifiedCatalogRepository(jellyfinApi, seerrApi, prefs)
        private val auth = AuthRepository(prefs, jellyfinApi, seerrApi)
        private val sync = TvChannelSyncManager(launcher)

        override fun preferences() = prefs
        override fun catalogRepository() = catalog
        override fun tvChannelSyncManager() = sync
        override fun authRepository() = auth
    }
}
