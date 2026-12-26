package com.example.mymangadexreader.ui.reader

import android.app.Activity
import android.view.View
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

internal data class ReaderWindowSettings(val brightness: Float = SYSTEM_BRIGHTNESS, val keepScreenOn: Boolean = false) {
    companion object {
        const val SYSTEM_BRIGHTNESS = -1f
    }
}

/**
 * While the next chapter fades in, the old and the new reader are both on screen. The newest one decides, and the
 * system defaults only come back once every reader is gone.
 */
internal class ReaderWindowOwners {
    private val owners = LinkedHashMap<Any, ReaderWindowSettings>()

    val effective: ReaderWindowSettings get() = owners.values.lastOrNull() ?: ReaderWindowSettings()

    fun update(owner: Any, settings: ReaderWindowSettings) {
        owners[owner] = settings
    }

    fun remove(owner: Any) {
        owners.remove(owner)
    }
}

private val readerWindowOwners = ReaderWindowOwners()

/** Applies the reader's own brightness and keep-screen-on setting for as long as a reader is shown. */
@Composable
fun ReaderWindowEffect(brightness: Float, keepScreenOn: Boolean) {
    val view = LocalView.current
    val activity = LocalActivity.current
    val owner = remember { Any() }

    DisposableEffect(owner, view, activity) {
        onDispose {
            readerWindowOwners.remove(owner)
            applyReaderWindow(activity, view)
        }
    }
    DisposableEffect(owner, view, activity, brightness, keepScreenOn) {
        readerWindowOwners.update(owner, ReaderWindowSettings(brightness, keepScreenOn))
        applyReaderWindow(activity, view)
        onDispose { }
    }
}

private fun applyReaderWindow(activity: Activity?, view: View) {
    val settings = readerWindowOwners.effective
    view.keepScreenOn = settings.keepScreenOn
    val window = activity?.window ?: return
    val attributes = window.attributes
    attributes.screenBrightness = settings.brightness
    window.attributes = attributes
}
