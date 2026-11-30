/*
 * Copyright 2023-2026 RWPP contributors
 * 此源代码的使用受 RWPP-Team Shield 许可证的约束, 可以在以下链接找到该许可证.
 * Use of this source code is governed by the RWPP-Team Shield license that can be found through the following link.
 * https://github.com/RWPP-Team/RWPP/blob/main/LICENSE.md
 */

package io.github.rwpp.ui

import io.github.rwpp.config.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import net.peanuuutz.tomlkt.Toml

class BackgroundVideoTest {
    private fun config(
        path: String = "video/banner.mp4",
        volume: Float = 0.6f,
        muted: Boolean = false,
    ) = BackgroundVideoPresentation(
        path = path,
        loop = true,
        volume = volume,
        muted = muted,
    )

    @Test
    fun videoIsActiveOnlyWhenConfigured() {
        assertTrue(config().active)
        assertFalse(config(path = "  ").active)
    }

    @Test
    fun mutingSilencesTheVideoTrack() {
        assertEquals(0.6f, config().effectiveVolume)
        assertEquals(0f, config(muted = true).effectiveVolume)
        assertEquals(1f, config(volume = 5f).effectiveVolume)
        assertEquals(0f, config(volume = -2f).effectiveVolume)
    }

    @Test
    fun styleSelectorIsParsedCaseInsensitively() {
        assertEquals(BackgroundStyle.CAMPAIGN, BackgroundStyle.from("Campaign"))
        assertEquals(BackgroundStyle.IMAGE, BackgroundStyle.from("image"))
        assertEquals(BackgroundStyle.VIDEO, BackgroundStyle.from("VIDEO"))
        assertNull(BackgroundStyle.from("unknown"))
    }

    @Test
    fun legacySettingsMigrateToTheSingleBackgroundStyle() {
        assertEquals(
            BackgroundStyle.VIDEO,
            resolveBackgroundStyle(Settings(backgroundVideoPath = "video.mp4")),
        )
        assertEquals(
            BackgroundStyle.IMAGE,
            resolveBackgroundStyle(
                Settings(
                    backgroundImagePath = "poster.png",
                    backgroundVideoPath = "video.mp4",
                    backgroundVideoEnabled = false,
                )
            ),
        )
        assertEquals(BackgroundStyle.IMAGE, resolveBackgroundStyle(Settings(backgroundImagePath = "poster.png")))
        assertEquals(BackgroundStyle.CAMPAIGN, resolveBackgroundStyle(Settings()))
        assertEquals(
            BackgroundStyle.CAMPAIGN,
            resolveBackgroundStyle(Settings(backgroundStyle = "campaign", backgroundImagePath = "poster.png")),
        )
    }

    @Test
    fun tomlRoundTripPreservesBackgroundSettings() {
        val original = Settings(
            backgroundImagePath = "poster.png",
            backgroundStyle = "video",
            backgroundVideoPath = "video/banner.mp4",
            backgroundVideoEnabled = true,
            backgroundVideoLoop = false,
            backgroundVideoVolume = 0.35f,
            backgroundVideoMuted = true,
        )
        val restored = Toml.decodeFromString(Settings.serializer(), Toml.encodeToString(Settings.serializer(), original))

        assertEquals(original.backgroundImagePath, restored.backgroundImagePath)
        assertEquals(original.backgroundStyle, restored.backgroundStyle)
        assertEquals(original.backgroundVideoPath, restored.backgroundVideoPath)
        assertEquals(original.backgroundVideoEnabled, restored.backgroundVideoEnabled)
        assertEquals(original.backgroundVideoLoop, restored.backgroundVideoLoop)
        assertEquals(original.backgroundVideoVolume, restored.backgroundVideoVolume)
        assertEquals(original.backgroundVideoMuted, restored.backgroundVideoMuted)
    }

    @Test
    fun legacyTomlUsesBackgroundDefaults() {
        val legacy = Toml.decodeFromString(Settings.serializer(), "backgroundImagePath = \"poster.png\"")

        assertEquals("poster.png", legacy.backgroundImagePath)
        assertNull(legacy.backgroundStyle)
        assertNull(legacy.backgroundVideoPath)
        assertTrue(legacy.backgroundVideoEnabled)
        assertTrue(legacy.backgroundVideoLoop)
        assertEquals(1f, legacy.backgroundVideoVolume)
        assertFalse(legacy.backgroundVideoMuted)
    }
}
