package com.example.mymangadexreader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class CoverGridStyle(val minSize: Dp, val padding: Dp, val spacing: Dp) {
    Compact(150.dp, 8.dp, 8.dp),
    Comfortable(160.dp, 12.dp, 10.dp)
}

@Composable
fun CoverGrid(
    style: CoverGridStyle,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    content: LazyGridScope.() -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = style.minSize),
        state = state,
        modifier = modifier,
        contentPadding = PaddingValues(style.padding),
        horizontalArrangement = Arrangement.spacedBy(style.spacing),
        verticalArrangement = Arrangement.spacedBy(style.spacing),
        content = content
    )
}

@Composable
fun LoadMoreEffect(
    state: LazyGridState,
    shouldLoad: (lastVisible: Int, totalInLayout: Int) -> Boolean,
    onLoadMore: () -> Unit
) {
    val currentShouldLoad by rememberUpdatedState(shouldLoad)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val trigger by remember(state) {
        derivedStateOf {
            val layoutInfo = state.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            currentShouldLoad(lastVisible, layoutInfo.totalItemsCount)
        }
    }
    LaunchedEffect(trigger) {
        if (trigger) currentOnLoadMore()
    }
}
