package ug.bweranyangi.shared

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.DesktopAppRelease

class ReleaseTest {
    @Test
    fun newerVersionsAreOffered() {
        assertTrue(DesktopAppRelease("1.2.0").isNewerThan("1.1.0"))
        assertTrue(DesktopAppRelease("1.10.0").isNewerThan("1.9.3"))
        assertTrue(DesktopAppRelease("2.0").isNewerThan("1.9.9"))
    }

    @Test
    fun sameOrOlderOrUnknownIsNotOffered() {
        assertFalse(DesktopAppRelease("1.1.0").isNewerThan("1.1.0"))
        assertFalse(DesktopAppRelease("1.0.9").isNewerThan("1.1.0"))
        assertFalse(DesktopAppRelease(null).isNewerThan("1.1.0"))
        // A development copy (no version) is never nagged
        assertFalse(DesktopAppRelease("9.9.9").isNewerThan(null))
    }
}
