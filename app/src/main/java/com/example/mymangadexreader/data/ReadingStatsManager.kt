package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.ReadingStatsSessionEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ReadingStatsSummary(
    val totalSeconds: Long = 0L,
    val totalSessions: Int = 0,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val topGenres: List<Pair<String, Int>> = emptyList(),
    val last7DaysMinutes: List<Pair<String, Int>> = emptyList()
)

/** Backup row ids belong to another database: they are dropped so rows are added instead of replacing local ones. */
internal fun sessionsToRestore(
    existing: List<ReadingStatsSessionEntity>,
    backup: List<ReadingStatsSessionEntity>
): List<ReadingStatsSessionEntity> {
    val known = existing.mapTo(HashSet()) { Triple(it.mangaId, it.chapterId, it.recordedAt) }
    return backup.filter { known.add(Triple(it.mangaId, it.chapterId, it.recordedAt)) }.map { it.copy(id = 0) }
}

/** Sessions started from history or downloads carry no genres: they are taken from the cached manga when known. */
internal suspend fun ReadingStatsSessionEntity.withCachedTags(
    tags: List<String>,
    cachedTags: suspend (mangaId: String) -> List<String>
): ReadingStatsSessionEntity {
    if (tags.isNotEmpty() || mangaId.isBlank()) return this
    return copy(tagsJson = Gson().toJson(cachedTags(mangaId).distinct()))
}

object ReadingStatsManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var db: AppDatabase? = null
    private val gson = Gson()
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val _sessions = MutableStateFlow<List<ReadingStatsSessionEntity>>(emptyList())
    val sessionsFlow: StateFlow<List<ReadingStatsSessionEntity>> = _sessions.asStateFlow()

    fun init(context: Context) {
        if (db != null) return
        val database = AppDatabase.getInstance(context)
        db = database

        runBlocking(Dispatchers.IO) {
            _sessions.value = database.readingStatsDao().getAll()
        }

        database.readingStatsDao().observeAll()
            .onEach { list -> _sessions.value = list }
            .launchIn(scope)
    }

    fun recordSession(
        mangaId: String,
        mangaTitle: String,
        chapterId: String,
        durationSeconds: Long,
        tags: List<String> = emptyList()
    ) {
        if (durationSeconds < 5L) return
        val today = LocalDate.now().format(dateFormatter)
        val entity = ReadingStatsSessionEntity(
            mangaId = mangaId,
            mangaTitle = mangaTitle,
            chapterId = chapterId,
            durationSeconds = durationSeconds,
            dateKey = today,
            tagsJson = gson.toJson(tags.distinct())
        )
        _sessions.value = listOf(entity) + _sessions.value
        db?.let { database ->
            scope.launch {
                val tagged = entity.withCachedTags(tags) { id ->
                    OfflineCacheManager.getCachedMangaDetail(id)?.data?.genreNames().orEmpty()
                }
                database.readingStatsDao().insert(tagged)
            }
        }
    }

    fun computeSummary(
        sessions: List<ReadingStatsSessionEntity>,
        today: LocalDate = LocalDate.now()
    ): ReadingStatsSummary {
        if (sessions.isEmpty()) {
            val empty7Days = (6 downTo 0).map { offset ->
                val d = today.minusDays(offset.toLong())
                d.format(DateTimeFormatter.ofPattern("dd/MM")) to 0
            }
            return ReadingStatsSummary(last7DaysMinutes = empty7Days)
        }

        val totalSeconds = sessions.sumOf { it.durationSeconds }
        val activeDates = sessions.mapNotNull {
            runCatching { LocalDate.parse(it.dateKey, dateFormatter) }.getOrNull()
        }.distinct().sorted()

        var longestStreak = 0
        var run = 0
        var prevDate: LocalDate? = null
        activeDates.forEach { d ->
            run = if (prevDate != null && prevDate!!.plusDays(1) == d) run + 1 else 1
            if (run > longestStreak) longestStreak = run
            prevDate = d
        }

        val dateSet = activeDates.toSet()
        var currentStreak = 0
        var checkDate = if (today in dateSet) today else today.minusDays(1)
        while (checkDate in dateSet) {
            currentStreak++
            checkDate = checkDate.minusDays(1)
        }

        val genreCounts = mutableMapOf<String, Int>()
        val listType = object : TypeToken<List<String>>() {}.type
        sessions.forEach { s ->
            val tags: List<String> = try {
                gson.fromJson<List<String>>(s.tagsJson, listType) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            tags.forEach { tag ->
                if (tag.isNotBlank()) {
                    genreCounts[tag] = (genreCounts[tag] ?: 0) + 1
                }
            }
        }
        val topGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        val minutesByDate = sessions.groupBy { it.dateKey }
            .mapValues { (_, list) -> (list.sumOf { it.durationSeconds } / 60L).toInt() }
        val last7Days = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val key = d.format(dateFormatter)
            val label = d.format(DateTimeFormatter.ofPattern("dd/MM"))
            label to (minutesByDate[key] ?: 0)
        }

        return ReadingStatsSummary(
            totalSeconds = totalSeconds,
            totalSessions = sessions.size,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            topGenres = topGenres,
            last7DaysMinutes = last7Days
        )
    }
}
