package com.example.mymangadexreader.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mymangadexreader.data.NetworkMonitor
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager

data class TabItem(
    val title: String,
    val icon: ImageVector
)

@Composable
fun MainScreen(
    onMangaClick: (String) -> Unit,
    onChapterClick: (chapterId: String, chapterTitle: String) -> Unit,
    onAuthorClick: (authorId: String, authorName: String) -> Unit = { _, _ -> },
    onGroupClick: (groupId: String, groupName: String) -> Unit = { _, _ -> },
    onUpdatesClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
    onBookmarksClick: () -> Unit = {},
    onOpenPublicList: (String) -> Unit = {},
    onLoginClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val isOnline by NetworkMonitor.isOnlineFlow.collectAsStateWithLifecycle()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (TokenManager.isLoggedIn()) {
            UpdateNotificationManager.checkForUpdates(context)
        }
    }

    val tabs = listOf(
        TabItem("Tất cả truyện", Icons.Default.CollectionsBookmark),
        TabItem("MDLists", Icons.AutoMirrored.Filled.FormatListBulleted),
        TabItem("Thư viện", Icons.Default.LocalLibrary),
        TabItem("Đọc gần đây", Icons.Default.History),
        TabItem("Cá nhân", Icons.Default.Person)
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = {
                            Text(
                                tab.title,
                                fontWeight = if (selectedTab == index) FontWeight.SemiBold
                                else FontWeight.Normal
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
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onDownloadsClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                "Truyện đã tải",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> AllMangaTab(
                        onMangaClick = onMangaClick,
                        onAuthorClick = onAuthorClick,
                        onGroupClick = onGroupClick,
                        onUpdatesClick = onUpdatesClick
                    )
                    1 -> MdListTab(
                        onMangaClick = onMangaClick,
                        onOpenPublicList = onOpenPublicList,
                        onLoginClick = onLoginClick
                    )
                    2 -> LibraryTab(
                        onMangaClick = onMangaClick,
                        onLoginClick = onLoginClick
                    )
                    3 -> RecentlyReadTab(
                        onChapterClick = onChapterClick,
                        onMangaClick = onMangaClick
                    )
                    4 -> ProfileTab(
                        onSettingsClick = onSettingsClick,
                        onStatsClick = onStatsClick,
                        onBookmarksClick = onBookmarksClick,
                        onGroupClick = onGroupClick,
                        onLoginClick = onLoginClick
                    )
                }
            }
        }
    }
}
