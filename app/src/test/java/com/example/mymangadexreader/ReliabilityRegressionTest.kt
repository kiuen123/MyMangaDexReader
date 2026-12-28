package com.example.mymangadexreader

import com.example.mymangadexreader.data.worker.shouldRetryUpdateCheck
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityRegressionTest {

    @Test
    fun `failed update check is retried only when a login is possible`() {
        assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 0))
        assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 1))
        assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 2))
        assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = false, attempt = 0))
        assertFalse(shouldRetryUpdateCheck(failed = false, canLogIn = true, attempt = 0))
    }
}
