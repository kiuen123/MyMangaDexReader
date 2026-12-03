package com.example.mymangadexreader.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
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
import com.example.mymangadexreader.data.local.AppDatabase

class ContinueReadingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val latest = runCatching {
            AppDatabase.getInstance(context).readingHistoryDao().getAll().firstOrNull()
        }.getOrNull()

        provideContent {
            GlanceTheme {
                ContinueReadingWidgetContent(
                    mangaTitle = latest?.mangaTitle,
                    chapterTitle = latest?.chapterTitle,
                    progressText = latest?.let {
                        if (it.totalPages > 0) "Trang ${it.currentPage + 1}/${it.totalPages}" else null
                    }
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingWidgetContent(
    mangaTitle: String?,
    chapterTitle: String?,
    progressText: String?
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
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
