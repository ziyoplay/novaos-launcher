package com.novaos.launcher

import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.service.dreams.DreamService
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.novaos.launcher.ui.NovaColors
import com.novaos.launcher.ui.NovaTheme
import com.novaos.launcher.ui.ScreensaverContent

/** System screensaver (TV settings > Screensaver > NovaOS): the same clock + weather screen as the in-app one. */
class ScreensaverDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    // DreamService is not a LifecycleOwner, but ComposeView needs one (and a SavedStateRegistryOwner) in its view tree.
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false // any key wakes the TV
        isFullscreen = true
        val config = runCatching { loadHotelConfig(this).withSetup(SetupStore.load(this)) }.getOrNull()
        runCatching {
            window.decorView.setViewTreeLifecycleOwner(this)
            window.decorView.setViewTreeSavedStateRegistryOwner(this)
            setContentView(ComposeView(localizedContext()).apply {
                setContent {
                    NovaTheme {
                        if (config != null) ScreensaverContent(config) else Box(Modifier.fillMaxSize().background(NovaColors.Background))
                    }
                }
            })
        }
    }

    /** On Android 12 and below AppCompat applies the chosen language only to activities: apply it here too. */
    private fun localizedContext() = runCatching {
        // In a process started only for the dream, AppCompat has not loaded its stored language yet: use our copy.
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            .ifEmpty { if (Build.VERSION.SDK_INT < 33) SetupStore.language(this).orEmpty() else "" }
        if (tags.isEmpty()) this
        else createConfigurationContext(Configuration(resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tags)) })
    }.getOrDefault(this)

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
