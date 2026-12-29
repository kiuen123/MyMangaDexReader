package com.example.mymangadexreader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.ui.theme.MyMangaDexReaderTheme
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentParityTest {
    @get:Rule
    val rule = createComposeRule()

    private fun assertSamePixels(
        old: @Composable () -> Unit,
        new: @Composable () -> Unit
    ) {
        rule.setContent {
            MyMangaDexReaderTheme {
                val bg = MaterialTheme.colorScheme.background
                Column(Modifier.background(bg)) {
                    Box(Modifier.testTag("old").width(320.dp).background(bg)) { old() }
                    Box(Modifier.testTag("new").width(320.dp).background(bg)) { new() }
                }
            }
        }
        val a = rule.onNodeWithTag("old").captureToImage().asAndroidBitmap()
        val b = rule.onNodeWithTag("new").captureToImage().asAndroidBitmap()
        assertTrue("Giao diện khác bản cũ", a.sameAs(b))
    }

    @Test
    fun sameTextHasIdenticalPixels() {
        assertSamePixels(
            old = { Text("Xin chào MangaDex") },
            new = { Text("Xin chào MangaDex") }
        )
    }

    @Test
    fun extraOneDpPaddingIsDetectedAsDifferent() {
        assertThrows(AssertionError::class.java) {
            assertSamePixels(
                old = { Text("Xin chào MangaDex") },
                new = { Text("Xin chào MangaDex", Modifier.padding(1.dp)) }
            )
        }
    }
}
