package com.example.mymangadexreader.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.mymangadexreader.MainActivity
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.WIDGET_REFRESH_MILLIS
import com.example.mymangadexreader.data.throttleLatest
import kotlinx.coroutines.flow.first

/** Differs per chapter: intents that differ only in extras would share one PendingIntent. */
internal fun openChapterAction(entry: ReadingHistoryEntry): String =
    "com.example.mymangadexreader.OPEN_CHAPTER.${entry.chapterId}"

/** String extras read by [MainActivity]. */
internal fun openChapterExtras(entry: ReadingHistoryEntry): Map<String, String> = mapOf(
    "open_chapter_id" to entry.chapterId,
    "open_chapter_title" to entry.chapterTitle,
    "open_manga_id" to entry.mangaId
)

private fun openChapter(context: Context, entry: ReadingHistoryEntry): Action {
    val intent = Intent(context, MainActivity::class.java).setAction(openChapterAction(entry))
    openChapterExtras(entry).forEach { (key, value) -> intent.putExtra(key, value) }
    return actionStartActivity(intent, actionParametersOf())
}

/** Does nothing when the widget is not on the home screen. */
internal suspend fun refreshContinueReadingWidget(context: Context) {
    val placed = AppWidgetManager.getInstance(context)
        ?.getAppWidgetIds(ComponentName(context, ContinueReadingWidgetReceiver::class.java))
    if (placed == null || placed.isEmpty()) return
    ContinueReadingWidget().updateAll(context)
}

class ContinueReadingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        ReadingHistoryManager.init(context)
        val initial = ReadingHistoryManager.latestEntryFlow.first()
        // An update of a widget whose session is still running does not come back here: it has to observe changes.
        val updates = ReadingHistoryManager.latestEntryFlow.throttleLatest(WIDGET_REFRESH_MILLIS)

        provideContent {
            val latest by updates.collectAsState(initial = initial)
            GlanceTheme {
                ContinueReadingWidgetContent(
                    mangaTitle = latest?.mangaTitle,
                    chapterTitle = latest?.chapterTitle,
                    progressText = latest?.let {
                        if (it.totalPages > 0) "Trang ${it.currentPage + 1}/${it.totalPages}" else null
                    },
                    onClick = latest?.let { openChapter(context, it) } ?: actionStartActivity<MainActivity>()
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingWidgetContent(
    mangaTitle: String?,
    chapterTitle: String?,
    progressText: String?,
    onClick: Action
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .padding(14.dp)
            .clickable(onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Tiếp tục đọc",
            style = TextStyle(
                color = GlanceTheme.colors.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        if (mangaTitle != null) {
            Text(
                text = mangaTitle,
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            if (!chapterTitle.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = chapterTitle,
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                )
            }
            if (!progressText.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = progressText,
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 11.sp
                    )
                )
            }
        } else {
            Text(
                text = "Chưa có lịch sử đọc",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 13.sp
                )
            )
        }
    }
}

class ContinueReadingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ContinueReadingWidget()
}
