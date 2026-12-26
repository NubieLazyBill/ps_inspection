package com.example.ps_inspection

import com.example.ps_inspection.data.services.UpdateManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun newerPatchMinorAndMajorAreDetected() {
        assertTrue(UpdateManager.isVersionNewer("2.6.8", "2.6.7"))
        assertTrue(UpdateManager.isVersionNewer("2.7.0", "2.6.9"))
        assertTrue(UpdateManager.isVersionNewer("v3.0", "2.9.9"))
    }

    @Test
    fun sameAndOlderVersionsAreNotUpdates() {
        assertFalse(UpdateManager.isVersionNewer("2.6.7", "2.6.7"))
        assertFalse(UpdateManager.isVersionNewer("2.6.6", "2.6.7"))
        assertFalse(UpdateManager.isVersionNewer("2.6", "2.6.0"))
    }

    @Test
    fun invalidRemoteVersionIsNotOffered() {
        assertFalse(UpdateManager.isVersionNewer("latest", "2.6.7"))
        assertFalse(UpdateManager.isVersionNewer("", "2.6.7"))
    }
}
