/*
 * Copyright 2023-2026 RWPP contributors
 * 此源代码的使用受 RWPP-Team Shield 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the RWPP-Team Shield license that can be found through the following link.
 * https://github.com/RWPP-Team/RWPP/blob/main/LICENSE.md
 */

package io.github.rwpp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import io.github.rwpp.config.Settings

/** Mutually exclusive menu backdrops. Campaign keeps the native menu/campaign background. */
internal enum class BackgroundStyle(val storageKey: String, val labelKey: String) {
    CAMPAIGN("campaign", "rwpp.settings.backgroundStyleCampaign"),
    IMAGE("image", "rwpp.settings.backgroundStyleImage"),
    VIDEO("video", "rwpp.settings.backgroundStyleVideo"),
    ;

    companion object {
        fun from(value: String?): BackgroundStyle? =
            entries.firstOrNull { it.storageKey.equals(value, ignoreCase = true) }
    }
}

/**
 * Migrates a config written before the style selector existed. A previously enabled video wins,
 * otherwise a configured image wins; with no custom backdrop the native campaign background shows.
 */
internal fun resolveBackgroundStyle(settings: Settings): BackgroundStyle =
    BackgroundStyle.from(settings.backgroundStyle) ?: when {
        !settings.backgroundVideoPath.isNullOrBlank() && settings.backgroundVideoEnabled -> BackgroundStyle.VIDEO
        !settings.backgroundImagePath.isNullOrBlank() -> BackgroundStyle.IMAGE
        else -> BackgroundStyle.CAMPAIGN
    }

/**
 * Resolved values for the optional video backdrop. The platform player only needs plain values so
 * it can be recreated from a single state object.
 */
internal data class BackgroundVideoPresentation(
    val path: String,
    val loop: Boolean,
    val volume: Float,
    val muted: Boolean,
) {
    val active: Boolean get() = path.isNotBlank()

    /** Final media volume; muting silences the video's own sound. */
    val effectiveVolume: Float
        get() = if (muted) 0f else volume.coerceIn(0f, 1f)
}

/**
 * Single source of truth for whether a menu video may play or emit audio.
 *
 * Hiding the composable is not enough: Android's launcher composition and the desktop offscreen
 * scene can be retained briefly after gameplay starts. Gameplay ownership changes this state
 * synchronously, and platform players register a listener that stops immediately.
 */
internal object BackgroundVideoPlayback {
    private val allowedState = mutableStateOf(true)
    private val listeners = mutableListOf<(Boolean) -> Unit>()

    /** Compose reads this so a surviving player node also observes gameplay transitions. */
    val allowed: Boolean get() = allowedState.value

    fun update(allowed: Boolean) {
        if (allowedState.value == allowed) return
        allowedState.value = allowed
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { listener -> runCatching { listener(allowed) } }
    }

    /** Recomputes the gate from the same ownership signals used to hide backdrop layers. */
    fun sync() {
        val gameplayScreen = UI.liveNavigator?.backStack?.any { it is GameScreen } ?: false
        update(!UI.nativeWorldOwnsSurface && !gameplayScreen)
    }

    /**
     * Registers a player callback. The callback is invoked once with the current value so a
     * player created while gameplay is active never starts audio before its first frame.
     */
    fun register(listener: (Boolean) -> Unit): () -> Unit {
        synchronized(listeners) { listeners.add(listener) }
        runCatching { listener(allowedState.value) }
        return { synchronized(listeners) { listeners.remove(listener) } }
    }
}

/** Platform video renderer. The native campaign background stays visible in campaign mode. */
@Composable
internal expect fun PlatformVideoBackground(config: BackgroundVideoPresentation)
