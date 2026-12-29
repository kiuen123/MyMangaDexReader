package com.example.mymangadexreader.ui.reader

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.ImageLoader
import coil.request.ImageRequest

@Composable
fun ImmersiveBarsEffect(showControls: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(showControls, view) {
        val window = (context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        if (insetsController != null) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (showControls) {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
fun VolumeKeyEffect(
    enabled: Boolean,
    onNext: () -> Unit,
    onPrev: () -> Unit
) {
    val view = LocalView.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrev by rememberUpdatedState(onPrev)
    DisposableEffect(enabled, view) {
        val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            if (!currentEnabled) return@OnUnhandledKeyEventListenerCompat false
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        currentOnNext()
                        true
                    }
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        currentOnPrev()
                        true
                    }
                    else -> false
                }
            } else if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
            ) {
                true
            } else {
                false
            }
        }
        ViewCompat.addOnUnhandledKeyEventListener(view, listener)
        onDispose {
            ViewCompat.removeOnUnhandledKeyEventListener(view, listener)
        }
    }
}

@Composable
fun PreloadPagesEffect(
    pages: List<String>,
    currentPage: Int,
    imageLoader: ImageLoader
) {
    val context = LocalContext.current
    LaunchedEffect(currentPage, pages) {
        if (pages.isEmpty()) return@LaunchedEffect
        val start = (currentPage + 1).coerceAtMost(pages.size)
        val end = (currentPage + 3).coerceAtMost(pages.size - 1)
        for (i in start..end) {
            val request = ImageRequest.Builder(context)
                .data(pages[i])
                .build()
            imageLoader.enqueue(request)
        }
    }
}
