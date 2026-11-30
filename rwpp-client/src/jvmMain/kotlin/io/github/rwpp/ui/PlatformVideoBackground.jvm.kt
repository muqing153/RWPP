/*
 * Copyright 2023-2026 RWPP contributors
 * 此源代码的使用受 RWPP-Team Shield 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the RWPP-Team Shield license that can be found through the following link.
 * https://github.com/RWPP-Team/RWPP/blob/main/LICENSE.md
 */

package io.github.rwpp.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import io.github.kdroidfilter.composemediaplayer.VideoPlayerSurface
import io.github.kdroidfilter.composemediaplayer.createVideoPlayerState
import io.github.rwpp.api.logging.logger
import java.io.File

/**
 * Desktop video wallpaper. The player renders native frames into a Compose canvas, so it works
 * inside RWPP's offscreen Compose scene. The image/GIF wallpaper stays behind as the poster.
 */
@Composable
internal actual fun PlatformVideoBackground(config: BackgroundVideoPresentation) {
    // Native video backends can be unavailable on an unsupported desktop runtime. Keep the
    // image wallpaper visible instead of taking down the whole settings screen.
    val player =
        remember {
            runCatching { createVideoPlayerState() }.getOrElse { failure ->
                logger().error("Could not initialize background video player", failure)
                null
            }
        }
        ?: return
    DisposableEffect(player) {
        // The native game loop can take over the window before Compose removes this layer. The
        // player serializes stop() internally, so it is safe to call from that thread.
        val unregister =
            BackgroundVideoPlayback.register { allowed ->
                if (!allowed) player.stop()
            }
        onDispose {
            unregister()
            player.dispose()
        }
    }

    val file = remember(config.path) { File(config.path).takeIf { it.isFile } }
    val playing = BackgroundVideoPlayback.allowed
    LaunchedEffect(player, file, playing) {
        player.loop = config.loop
        player.volume = config.effectiveVolume
        if (!playing || file == null) {
            if (file == null) logger().warn("Background video not found: ${config.path}")
            player.stop()
        } else {
            player.openUri(file.absolutePath)
        }
    }
    LaunchedEffect(player, config.loop) { player.loop = config.loop }
    LaunchedEffect(player, config.effectiveVolume) { player.volume = config.effectiveVolume }

    VideoPlayerSurface(
        playerState = player,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
    )
}
