/*
 * Copyright 2023-2026 RWPP contributors
 * 此源代码的使用受 RWPP-Team Shield 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the RWPP-Team Shield license that can be found through the following link.
 * https://github.com/RWPP-Team/RWPP/blob/main/LICENSE.md
 */

package io.github.rwpp.ui

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.github.rwpp.api.logging.logger

/** Android video backdrop. It replaces the image wallpaper while video mode is selected. */
@Composable
internal actual fun PlatformVideoBackground(config: BackgroundVideoPresentation) {
    if (!config.active) return
    val context = LocalContext.current
    val player = remember(context) { AndroidVideoBackdrop() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(player) {
        // Gameplay ownership can change on a native thread before the next Compose frame. Stop on
        // the main looper so the video's own audio track cannot continue under the battle surface.
        val unregister = BackgroundVideoPlayback.register { allowed ->
            if (!allowed) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    player.stopForGameplay()
                } else {
                    mainHandler.post { player.stopForGameplay() }
                }
            }
        }
        onDispose {
            unregister()
            player.release()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) = player.attachSurface(Surface(surface))

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        player.detachSurface()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        update = { player.configure(config, BackgroundVideoPlayback.allowed) },
    )
}

/** Owns the media player and surface; all calls happen on the UI thread. */
private class AndroidVideoBackdrop {
    private var video: MediaPlayer? = null
    private var surface: Surface? = null
    private var config: BackgroundVideoPresentation? = null
    private var playbackAllowed = false

    fun configure(
        next: BackgroundVideoPresentation,
        allowed: Boolean,
    ) {
        val changed = config != next || playbackAllowed != allowed
        config = next
        playbackAllowed = allowed
        if (changed) applyPlayback()
    }

    /** Called from the global gate, potentially before Compose can remove this layer. */
    fun stopForGameplay() {
        if (!playbackAllowed) return
        playbackAllowed = false
        releasePlayer()
    }

    fun attachSurface(next: Surface) {
        detachSurface()
        surface = next
        applyPlayback()
    }

    fun detachSurface() {
        releasePlayer()
        surface?.release()
        surface = null
    }

    fun release() {
        config = null
        playbackAllowed = false
        detachSurface()
    }

    private fun applyPlayback() {
        if (!playbackAllowed || config?.active != true || surface == null) {
            releasePlayer()
            return
        }
        rebuild()
    }

    private fun rebuild() {
        releasePlayer()
        val cfg = config?.takeIf { it.active } ?: return
        val target = surface ?: return
        video =
            runCatching {
                MediaPlayer().apply {
                    setDataSource(cfg.path)
                    isLooping = cfg.loop
                    setVolume(cfg.effectiveVolume, cfg.effectiveVolume)
                    setSurface(target)
                    setOnPreparedListener { it.start() }
                    setOnErrorListener { _, _, _ -> true }
                    prepareAsync()
                }
            }.getOrElse { failure ->
                logger().error("Could not open background video ${cfg.path}", failure)
                null
            }
    }

    private fun releasePlayer() {
        video?.runCatching {
            setOnPreparedListener(null)
            setOnErrorListener(null)
            setSurface(null)
            release()
        }
        video = null
    }
}
