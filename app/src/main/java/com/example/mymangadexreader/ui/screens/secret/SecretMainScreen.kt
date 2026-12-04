package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.NetworkMonitor
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.ui.screens.TabItem
import com.example.mymangadexreader.ui.viewmodel.secret.SecretHomeViewModel

@Composable
fun SecretMainScreen(
    onGalleryClick: (Long) -> Unit,
    onOpenTag: (tagId: Long, tagName: String) -> Unit = { _, _ -> },
    onOpenReader: (galleryId: Long, initialPage: Int) -> Unit,
    onLockExit: () -> Unit
) {
    val context = LocalContext.current
    val isOnline by NetworkMonitor.isOnlineFlow.collectAsStateWithLifecycle()
    val homeViewModel: SecretHomeViewModel = viewModel()
    val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    var showAuthDialog by remember { mutableStateOf(false) }
    var showCloudflareDialog by remember { mutableStateOf(false) }

    val tabs = listOf(
        TabItem("Khám phá", Icons.Default.CollectionsBookmark),
        TabItem("Bộ lọc", Icons.Default.FilterList),
        TabItem("Bộ sưu tập", Icons.AutoMirrored.Filled.FormatListBulleted),
        TabItem("Yêu thích", Icons.Default.LocalLibrary),
        TabItem("Đọc gần đây", Icons.Default.History),
        TabItem("Cá nhân", Icons.Default.Person)
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val lockAndExit: () -> Unit = {
        SecretModeManager.lock(context)
        onLockExit()
    }

    if (showAuthDialog) {
        NhentaiAuthDialog(
            onDismiss = { showAuthDialog = false },
            onAuthenticated = { showAuthDialog = false },
            onOpenCloudflareWebView = {
                showAuthDialog = false
                showCloudflareDialog = true
            }
        )
    }

    if (showCloudflareDialog) {
        NhentaiCloudflareWebViewDialog(
            onDismiss = { showCloudflareDialog = false },
            onCompleted = { showCloudflareDialog = false }
        )
    }

    SecretAmoledTheme {
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            if (index == 1 && homeUiState.activeFilterCount > 0) {
                                BadgedBox(
                                    badge = { Badge { Text("${homeUiState.activeFilterCount}") } }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.title)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.title)
                            }
                        },
                        label = {
                            Text(
                                tab.title,
                                fontWeight = if (selectedTab == index) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            AnimatedVisibility(visible = !isOnline) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Không có kết nối mạng",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> SecretHomeTab(
                        onGalleryClick = onGalleryClick,
                        onLockClick = lockAndExit,
                        onOpenCloudflare = { showCloudflareDialog = true },
                        onOpenFilterTab = { selectedTab = 1 },
                        viewModel = homeViewModel
                    )
                    1 -> SecretFilterTab(
                        viewModel = homeViewModel,
                        onOpenResults = { selectedTab = 0 }
                    )
                    2 -> SecretCollectionsTab(
                        onGalleryClick = onGalleryClick,
                        onOpenAuthDialog = { showAuthDialog = true }
                    )
                    3 -> SecretFavoritesTab(
                        onGalleryClick = onGalleryClick,
                        onOpenTag = onOpenTag,
                        onOpenAuthDialog = { showAuthDialog = true },
                        onOpenCloudflare = { showCloudflareDialog = true }
                    )
                    4 -> SecretHistoryTab(
                        onOpenReader = onOpenReader,
                        onOpenDetail = onGalleryClick
                    )
                    5 -> SecretProfileTab(
                        onOpenAuthDialog = { showAuthDialog = true },
                        onOpenCloudflare = { showCloudflareDialog = true },
                        onLockClick = lockAndExit
                    )
                }
            }
        }
    }
    }
}
