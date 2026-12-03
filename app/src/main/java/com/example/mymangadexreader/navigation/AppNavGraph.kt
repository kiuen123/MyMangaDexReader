package com.example.mymangadexreader.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.mymangadexreader.data.worker.ChapterUpdateWorker
import com.example.mymangadexreader.ui.screens.AuthorMangaScreen
import com.example.mymangadexreader.ui.screens.DownloadsScreen
import com.example.mymangadexreader.ui.screens.GroupDetailScreen
import com.example.mymangadexreader.ui.screens.LoginScreen
import com.example.mymangadexreader.ui.screens.MainScreen
import com.example.mymangadexreader.ui.screens.MangaDetailScreen
import com.example.mymangadexreader.ui.screens.PublicMdListScreen
import com.example.mymangadexreader.ui.screens.ReaderScreen
import com.example.mymangadexreader.ui.screens.SettingsScreen
import com.example.mymangadexreader.ui.screens.StatsScreen
import com.example.mymangadexreader.ui.screens.UpdatesScreen
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object Routes {
    const val LOGIN = "login"
    const val MAIN = "main"
    const val UPDATES = "updates"
    const val SETTINGS = "settings"
    const val DOWNLOADS = "downloads"
    const val STATS = "stats"
    const val MANGA_DETAIL = "manga/{mangaId}"
    const val AUTHOR_MANGA = "author/{authorId}/{authorName}"
    const val GROUP_DETAIL = "group/{groupId}/{groupName}"
    const val PUBLIC_MDLIST = "public_list/{listId}"
    const val READER = "reader/{chapterId}/{chapterTitle}"

    fun mangaDetail(mangaId: String) = "manga/$mangaId"
    fun authorManga(authorId: String, authorName: String): String {
        val encoded = URLEncoder.encode(authorName, StandardCharsets.UTF_8.toString())
        return "author/$authorId/$encoded"
    }
    fun groupDetail(groupId: String, groupName: String): String {
        val encoded = URLEncoder.encode(groupName, StandardCharsets.UTF_8.toString())
        return "group/$groupId/$encoded"
    }
    fun publicMdList(listId: String) = "public_list/$listId"
    fun reader(chapterId: String, chapterTitle: String): String {
        val encoded = URLEncoder.encode(chapterTitle, StandardCharsets.UTF_8.toString())
        return "reader/$chapterId/$encoded"
    }
}

@Composable
fun AppNavGraph(
    pendingListId: String? = null,
    onConsumePendingListId: () -> Unit = {}
) {
    val navController = rememberNavController()

    LaunchedEffect(pendingListId) {
        if (!pendingListId.isNullOrBlank()) {
            navController.navigate(Routes.publicMdList(pendingListId))
            onConsumePendingListId()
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
            val encodedName = backStackEntry.arguments?.getString("groupName") ?: ""
            val groupName = URLDecoder.decode(encodedName, StandardCharsets.UTF_8.toString())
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
            val encodedName = backStackEntry.arguments?.getString("authorName") ?: ""
            val authorName = URLDecoder.decode(encodedName, StandardCharsets.UTF_8.toString())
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
            val chapterTitleEncoded = backStackEntry.arguments?.getString("chapterTitle") ?: ""
            val chapterTitle = URLDecoder.decode(chapterTitleEncoded, StandardCharsets.UTF_8.toString())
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
    }
}
