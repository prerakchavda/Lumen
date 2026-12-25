package com.seerflix.tv.core.tv

import android.service.dreams.DreamService
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.LocalStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.ScreensaverSlide
import com.seerflix.tv.ui.components.ScreensaverOverlay
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lumen as the Android TV system screensaver (Settings → System → Ambient mode / Screen saver, on
 * devices that allow third-party screen savers): slow-fading backdrops from your Jellyfin library
 * with a drifting clock, the same as the in-app OLED screensaver.
 *
 * It follows the active profile's parental controls, and shows only the clock while a PIN-locked
 * profile is active, since its library must not appear without the PIN.
 */
class LumenDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DreamEntryPoint {
        fun authRepository(): AuthRepository
        fun catalogRepository(): UnifiedCatalogRepository
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val slides = mutableStateOf<List<ScreensaverSlide>>(emptyList())
    private val strings = mutableStateOf(UiStrings())
    private var loadJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        moveTo(Lifecycle.State.CREATED)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false // any key or touch wakes the TV
        isFullscreen = true
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@LumenDreamService)
            setViewTreeSavedStateRegistryOwner(this@LumenDreamService)
            setContent {
                CompositionLocalProvider(LocalStrings provides strings.value) {
                    ScreensaverOverlay(slides = slides.value, onDismiss = { finish() })
                }
            }
        }
        setContentView(view)
        moveTo(Lifecycle.State.STARTED)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        moveTo(Lifecycle.State.RESUMED)
        loadSlides()
    }

    override fun onDreamingStopped() {
        // Nobody is watching any more: stop the library calls and (below STARTED) the animation.
        loadJob?.cancel()
        loadJob = null
        moveTo(Lifecycle.State.CREATED)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        shutDown()
        super.onDetachedFromWindow()
    }

    // A dream that is torn down before its window was attached never gets onDetachedFromWindow.
    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        moveTo(Lifecycle.State.DESTROYED)
        scope.cancel()
    }

    /** The system may still deliver a callback after the window is gone; a destroyed lifecycle stays so. */
    private fun moveTo(state: Lifecycle.State) {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) lifecycleRegistry.currentState = state
    }

    private fun loadSlides() {
        if (slides.value.isNotEmpty() || loadJob?.isActive == true) return
        loadJob = scope.launch {
            val entryPoint = EntryPointAccessors.fromApplication(applicationContext, DreamEntryPoint::class.java)
            // Without slides (server away, saved sign-in unreadable) the clock is shown on its own.
            val loaded = runCatchingCancellable { loadSlides(entryPoint) }.getOrNull()
            if (!loaded.isNullOrEmpty()) slides.value = loaded
        }
    }

    private suspend fun loadSlides(entryPoint: DreamEntryPoint): List<ScreensaverSlide>? =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) {
            val auth = entryPoint.authRepository()
            // Cold process: load the saved servers and sign-in first.
            auth.warmup()
            val profile = auth.activeProfileFlow.first() ?: return@withTimeoutOrNull null
            strings.value = stringsForLanguage(profile.uiLanguage)
            if (profile.hasPin) return@withTimeoutOrNull null
            entryPoint.catalogRepository().loadScreensaverBackdrops(profile.jellyfinUserId, profile)
        }

    private companion object {
        const val LOAD_TIMEOUT_MS = 15_000L
    }
}
