package com.example.mymangadexreader.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.worker.ChapterUpdateWorker
import com.example.mymangadexreader.ui.screens.AuthorMangaScreen
import com.example.mymangadexreader.ui.screens.BookmarksScreen
import com.example.mymangadexreader.ui.screens.DownloadsScreen
import com.example.mymangadexreader.ui.screens.GroupDetailScreen
import com.example.mymangadexreader.ui.screens.toHistoryEntry
import com.example.mymangadexreader.ui.screens.LoginScreen
import com.example.mymangadexreader.ui.screens.MainScreen
import com.example.mymangadexreader.ui.screens.MangaDetailScreen
import com.example.mymangadexreader.ui.screens.PublicMdListScreen
import com.example.mymangadexreader.ui.screens.ReaderScreen
import com.example.mymangadexreader.ui.screens.SettingsScreen
import com.example.mymangadexreader.ui.screens.StatsScreen
import com.example.mymangadexreader.ui.screens.UpdatesScreen
import com.example.mymangadexreader.ui.screens.secret.SecretDetailScreen
import com.example.mymangadexreader.ui.screens.secret.SecretMainScreen
import com.example.mymangadexreader.ui.screens.secret.SecretReaderScreen
import com.example.mymangadexreader.ui.screens.secret.SecretTaggedScreen
import com.example.mymangadexreader.ui.viewmodel.RecentlyReadViewModel
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object Routes {
    const val LOGIN = "login"
    const val MAIN = "main"
    const val UPDATES = "updates"
    const val SETTINGS = "settings"
    const val DOWNLOADS = "downloads"
    const val STATS = "stats"
    const val BOOKMARKS = "bookmarks"
    const val MANGA_DETAIL = "manga/{mangaId}"
    const val AUTHOR_MANGA = "author/{authorId}/{authorName}"
    const val GROUP_DETAIL = "group/{groupId}/{groupName}"
    const val PUBLIC_MDLIST = "public_list/{listId}"
    const val READER = "reader/{chapterId}/{chapterTitle}"

    // Isolated Secret Mode sub-graph
    const val SECRET_GRAPH = "secret_graph"
    const val SECRET_MAIN = "secret/main"
    const val SECRET_DETAIL = "secret/detail/{galleryId}"
    const val SECRET_TAGGED = "secret/tagged/{tagId}/{tagName}"
    const val SECRET_READER = "secret/reader/{galleryId}/{initialPage}"

    /** Navigation percent-decodes path arguments itself, so destinations must not decode them again. */
    private fun encodeArg(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString()).replace("+", "%20")

    fun mangaDetail(mangaId: String) = "manga/$mangaId"
    fun authorManga(authorId: String, authorName: String): String {
        val encoded = encodeArg(authorName)
        return "author/$authorId/$encoded"
    }
    fun groupDetail(groupId: String, groupName: String): String {
        val encoded = encodeArg(groupName)
        return "group/$groupId/$encoded"
    }
    fun publicMdList(listId: String) = "public_list/$listId"
    fun reader(chapterId: String, chapterTitle: String): String {
        val encoded = encodeArg(chapterTitle)
        return "reader/$chapterId/$encoded"
    }

    fun secretDetail(galleryId: Long) = "secret/detail/$galleryId"
    fun secretTagged(tagId: Long, tagName: String): String {
        val encoded = encodeArg(tagName)
        return "secret/tagged/$tagId/$encoded"
    }
    fun secretReader(galleryId: Long, initialPage: Int = -1) = "secret/reader/$galleryId/$initialPage"
}

@Composable
fun AppNavGraph(
    pendingListId: String? = null,
    onConsumePendingListId: () -> Unit = {},
    pendingChapter: ReadingHistoryEntry? = null,
    onConsumePendingChapter: () -> Unit = {},
    recentlyRead: RecentlyReadViewModel = viewModel()
) {
    val navController = rememberNavController()
    val isSecretUnlocked by SecretModeManager.isUnlockedFlow.collectAsStateWithLifecycle()

    LaunchedEffect(isSecretUnlocked) {
        if (!isSecretUnlocked) {
            navController.popBackStack(Routes.SECRET_GRAPH, inclusive = true)
        }
    }

    LaunchedEffect(pendingListId) {
        if (!pendingListId.isNullOrBlank()) {
            navController.navigate(Routes.publicMdList(pendingListId))
            onConsumePendingListId()
        }
    }

    LaunchedEffect(pendingChapter) {
        if (pendingChapter != null) {
            val known = ReadingHistoryManager.entriesFlow.value.firstOrNull { it.mangaId == pendingChapter.mangaId }
            val entry = pendingChapter.copy(mangaTitle = known?.mangaTitle.orEmpty(), coverUrl = known?.coverUrl)
            recentlyRead.continueReading(entry) { chapterId, chapterTitle ->
                navController.navigate(Routes.reader(chapterId, chapterTitle)) {
                    popUpTo(Routes.READER) { inclusive = true }
                }
            }
            onConsumePendingChapter()
        }
    }

    NavHost(navController = navController, startDestination = Routes.MAIN) {

        composable(Routes.LOGIN) {
            LoginScreen(
                onLoginSuccess = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Routes.MAIN) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                },
                onContinueAsGuest = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        navController.navigate(Routes.MAIN) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Routes.MAIN) {
            MainScreen(
                onMangaClick = { mangaId ->
                    navController.navigate(Routes.mangaDetail(mangaId))
                },
                onChapterClick = { chapterId, chapterTitle ->
                    navController.navigate(Routes.reader(chapterId, chapterTitle))
                },
                onAuthorClick = { authorId, authorName ->
                    navController.navigate(Routes.authorManga(authorId, authorName))
                },
                onGroupClick = { groupId, groupName ->
                    navController.navigate(Routes.groupDetail(groupId, groupName))
                },
                onUpdatesClick = {
                    navController.navigate(Routes.UPDATES)
                },
                onSettingsClick = {
                    navController.navigate(Routes.SETTINGS)
                },
                onDownloadsClick = {
                    navController.navigate(Routes.DOWNLOADS)
                },
                onStatsClick = {
                    navController.navigate(Routes.STATS)
                },
                onBookmarksClick = {
                    navController.navigate(Routes.BOOKMARKS)
                },
                onOpenPublicList = { listId ->
                    navController.navigate(Routes.publicMdList(listId))
                },
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                }
            )
        }

        composable(Routes.UPDATES) {
            UpdatesScreen(
                onMangaClick = { mangaId ->
                    navController.navigate(Routes.mangaDetail(mangaId))
                },
                onGroupClick = { groupId, groupName ->
                    navController.navigate(Routes.groupDetail(groupId, groupName))
                },
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SETTINGS) {
            val context = LocalContext.current
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onDownloadsClick = { navController.navigate(Routes.DOWNLOADS) },
                onBackgroundSettingsChanged = { enabled, intervalHours ->
                    ChapterUpdateWorker.schedule(context, enabled, intervalHours)
                },
                onOpenSecretMode = {
                    if (SecretModeManager.isUnlocked) {
                        navController.navigate(Routes.SECRET_GRAPH) {
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(Routes.DOWNLOADS) {
            DownloadsScreen(
                onChapterClick = { chapterId, chapterTitle ->
                    navController.navigate(Routes.reader(chapterId, chapterTitle))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.STATS) {
            StatsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.BOOKMARKS) {
            BookmarksScreen(
                onOpen = { bookmark ->
                    recentlyRead.continueReading(bookmark.toHistoryEntry()) { chapterId, chapterTitle ->
                        ReadingHistoryManager.setSavedPage(chapterId, bookmark.pageIndex)
                        navController.navigate(Routes.reader(chapterId, chapterTitle))
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.MANGA_DETAIL,
            arguments = listOf(navArgument("mangaId") { type = NavType.StringType })
        ) { backStackEntry ->
            val mangaId = backStackEntry.arguments?.getString("mangaId") ?: return@composable
            MangaDetailScreen(
                mangaId = mangaId,
                onChapterClick = { chapterId, chapterTitle ->
                    navController.navigate(Routes.reader(chapterId, chapterTitle))
                },
                onMangaClick = { targetMangaId ->
                    navController.navigate(Routes.mangaDetail(targetMangaId))
                },
                onAuthorClick = { authorId, authorName ->
                    navController.navigate(Routes.authorManga(authorId, authorName))
                },
                onGroupClick = { groupId, groupName ->
                    navController.navigate(Routes.groupDetail(groupId, groupName))
                },
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.GROUP_DETAIL,
            arguments = listOf(
                navArgument("groupId") { type = NavType.StringType },
                navArgument("groupName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
            val groupName = backStackEntry.arguments?.getString("groupName") ?: ""
            GroupDetailScreen(
                groupId = groupId,
                groupName = groupName,
                onMangaClick = { mangaId ->
                    navController.navigate(Routes.mangaDetail(mangaId))
                },
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.PUBLIC_MDLIST,
            arguments = listOf(navArgument("listId") { type = NavType.StringType })
        ) { backStackEntry ->
            val listId = backStackEntry.arguments?.getString("listId") ?: return@composable
            PublicMdListScreen(
                listId = listId,
                onMangaClick = { mangaId ->
                    navController.navigate(Routes.mangaDetail(mangaId))
                },
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.AUTHOR_MANGA,
            arguments = listOf(
                navArgument("authorId") { type = NavType.StringType },
                navArgument("authorName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val authorId = backStackEntry.arguments?.getString("authorId") ?: return@composable
            val authorName = backStackEntry.arguments?.getString("authorName") ?: ""
            AuthorMangaScreen(
                authorId = authorId,
                authorName = authorName,
                onMangaClick = { mangaId ->
                    navController.navigate(Routes.mangaDetail(mangaId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument("chapterId") { type = NavType.StringType },
                navArgument("chapterTitle") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val chapterId = backStackEntry.arguments?.getString("chapterId") ?: return@composable
            val chapterTitle = backStackEntry.arguments?.getString("chapterTitle") ?: ""
            ReaderScreen(
                chapterId = chapterId,
                chapterTitle = chapterTitle,
                onLoginClick = {
                    navController.navigate(Routes.LOGIN)
                },
                onBack = { navController.popBackStack() },
                onNavigateToChapter = { newId, newTitle ->
                    navController.navigate(Routes.reader(newId, newTitle)) {
                        popUpTo(Routes.READER) { inclusive = true }
                    }
                }
            )
        }

        navigation(
            startDestination = Routes.SECRET_MAIN,
            route = Routes.SECRET_GRAPH
        ) {
            val exitSecretToMain: () -> Unit = {
                navController.popBackStack(Routes.SECRET_GRAPH, inclusive = true)
            }

            composable(Routes.SECRET_MAIN) {
                if (!SecretModeManager.isUnlocked) return@composable
                SecretMainScreen(
                    onGalleryClick = { galleryId ->
                        navController.navigate(Routes.secretDetail(galleryId))
                    },
                    onOpenTag = { tagId, tagName ->
                        navController.navigate(Routes.secretTagged(tagId, tagName))
                    },
                    onOpenReader = { galleryId, initialPage ->
                        navController.navigate(Routes.secretReader(galleryId, initialPage))
                    },
                    onLockExit = exitSecretToMain
                )
            }

            composable(
                route = Routes.SECRET_DETAIL,
                arguments = listOf(navArgument("galleryId") { type = NavType.LongType })
            ) { backStackEntry ->
                if (!SecretModeManager.isUnlocked) return@composable
                val galleryId = backStackEntry.arguments?.getLong("galleryId") ?: return@composable
                SecretDetailScreen(
                    galleryId = galleryId,
                    onBack = { navController.popBackStack() },
                    onOpenReader = { gid, initialPage ->
                        navController.navigate(Routes.secretReader(gid, initialPage))
                    },
                    onOpenGallery = { targetId ->
                        navController.navigate(Routes.secretDetail(targetId))
                    },
                    onOpenTag = { tagId, tagName ->
                        navController.navigate(Routes.secretTagged(tagId, tagName))
                    },
                    onLockExit = exitSecretToMain
                )
            }

            composable(
                route = Routes.SECRET_TAGGED,
                arguments = listOf(
                    navArgument("tagId") { type = NavType.LongType },
                    navArgument("tagName") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                if (!SecretModeManager.isUnlocked) return@composable
                val tagId = backStackEntry.arguments?.getLong("tagId") ?: return@composable
                val tagName = backStackEntry.arguments?.getString("tagName") ?: ""
                SecretTaggedScreen(
                    tagId = tagId,
                    tagName = tagName,
                    onBack = { navController.popBackStack() },
                    onGalleryClick = { galleryId ->
                        navController.navigate(Routes.secretDetail(galleryId))
                    }
                )
            }

            composable(
                route = Routes.SECRET_READER,
                arguments = listOf(
                    navArgument("galleryId") { type = NavType.LongType },
                    navArgument("initialPage") { type = NavType.IntType }
                )
            ) { backStackEntry ->
                if (!SecretModeManager.isUnlocked) return@composable
                val galleryId = backStackEntry.arguments?.getLong("galleryId") ?: return@composable
                val initialPage = backStackEntry.arguments?.getInt("initialPage") ?: -1
                SecretReaderScreen(
                    galleryId = galleryId,
                    initialPage = initialPage,
                    onBack = { navController.popBackStack() },
                    onLockExit = exitSecretToMain
                )
            }
        }
    }
}
