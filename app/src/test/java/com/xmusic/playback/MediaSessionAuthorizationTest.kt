package com.xmusic.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAuthorizationTest {

    @Test
    fun `own app and system media controllers are allowed`() {
        assertTrue(isControllerAllowed("com.xmusic", "com.xmusic", false, false, false))
        assertTrue(isControllerAllowed("com.android.systemui", "com.xmusic", false, false, false))
        assertTrue(isControllerAllowed("com.google.android.projection.gearhead", "com.xmusic", false, false, false))
    }

    @Test
    fun `automotive and trusted controllers keep working`() {
        assertTrue(isControllerAllowed("vendor.car", "com.xmusic", false, true, false))
        assertTrue(isControllerAllowed("vendor.companion", "com.xmusic", false, false, true))
        assertTrue(isControllerAllowed("vendor.trusted", "com.xmusic", true, false, false))
    }

    @Test
    fun `an app granted media control by the user is allowed`() {
        // Dynamic Island / game-booster apps with notification access, which
        // Media3 reports as untrusted under package visibility.
        assertTrue(isControllerAllowed("app.island", "com.xmusic", false, false, false, mediaControlGranted = true))
    }

    @Test
    fun `an unknown third-party app is rejected`() {
        assertFalse(isControllerAllowed("com.example.malware", "com.xmusic", false, false, false))
    }
}
