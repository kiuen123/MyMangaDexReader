package com.example.mymangadexreader

import com.example.mymangadexreader.ui.util.formatBytes
import com.example.mymangadexreader.ui.util.formatCompactCount
import com.example.mymangadexreader.ui.util.formatRelativeTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `formatBytes handles zero KB and MB`() {
        assertEquals("0 KB", formatBytes(0L))
        assertEquals("0 KB", formatBytes(-100L))
        assertEquals("1 KB", formatBytes(1024L))
        assertEquals("512 KB", formatBytes(512L * 1024L))
        assertEquals("1.00 MB", formatBytes(1024L * 1024L))
        assertEquals("2.50 MB", formatBytes((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `formatCompactCount formats under thousand thousand and million`() {
        assertEquals("999", formatCompactCount(999))
        assertEquals("1.0K", formatCompactCount(1_000))
        assertEquals("1.5K", formatCompactCount(1_500))
        assertEquals("1.0M", formatCompactCount(1_000_000))
        assertEquals("2.3M", formatCompactCount(2_300_000))
    }

    @Test
    fun `formatRelativeTime formats just now minutes hours and days`() {
        val now = System.currentTimeMillis()
        assertEquals("Vừa xong", formatRelativeTime(now - 30_000L))
        assertEquals("5 phút trước", formatRelativeTime(now - 5 * 60_000L - 5_000L))
        assertEquals("3 giờ trước", formatRelativeTime(now - 3 * 3_600_000L - 5_000L))
        assertEquals("2 ngày trước", formatRelativeTime(now - 2 * 86_400_000L - 5_000L))
    }
}
