package com.example.mymangadexreader.data

import android.content.Context
import android.content.SharedPreferences
import androidx.work.ExistingWorkPolicy
import com.example.mymangadexreader.data.worker.ReadSyncWorker
import java.util.concurrent.atomic.AtomicLong

/** [stamp] tells two taps on the same chapter apart, so an old answer never settles a newer tap. */
internal data class PendingRead(val mangaId: String, val read: Boolean, val stamp: Long)

/** Network errors ([httpCode] null), rate limits and server errors pass; other answers are final. */
internal fun shouldRetryReadMarkers(httpCode: Int?): Boolean =
    httpCode == null || httpCode == 429 || httpCode >= 500

/**
 * Read/unread marks the MangaDex account does not have yet, one per chapter: the newest wins.
 * A mark is stored before it is sent and removed once the server has answered.
 */
object PendingReadSync {
    private const val PREFS_NAME = "pending_read_sync"

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private val pending = mutableMapOf<String, PendingRead>()
    private val lastStamp = AtomicLong(System.currentTimeMillis())

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        loadState(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        scheduleIfPending(ExistingWorkPolicy.KEEP)
    }

    @Synchronized
    internal fun loadState(storage: SharedPreferences) {
        prefs = storage
        pending.clear()
        storage.all.forEach { (chapterId, value) ->
            decode(value as? String)?.let { pending[chapterId] = it }
        }
    }

    @Synchronized
    internal fun record(mangaId: String, readIds: List<String>, unreadIds: List<String>): Map<String, PendingRead> {
        val stamp = lastStamp.incrementAndGet()
        val marks = readIds.associateWith { PendingRead(mangaId, true, stamp) } +
            unreadIds.associateWith { PendingRead(mangaId, false, stamp) }
        pending.putAll(marks)
        prefs?.edit()?.apply {
            marks.forEach { (chapterId, mark) -> putString(chapterId, encode(mark)) }
        }?.apply()
        return marks
    }

    @Synchronized
    internal fun snapshot(): Map<String, PendingRead> = pending.toMap()

    /** The part of [marks] that is neither settled nor replaced by a newer tap. */
    @Synchronized
    internal fun stillPending(marks: Map<String, PendingRead>): Map<String, PendingRead> =
        marks.filter { (chapterId, mark) -> pending[chapterId] == mark }

    @Synchronized
    internal fun settle(marks: Map<String, PendingRead>) = forget(stillPending(marks).keys)

    @Synchronized
    internal fun forget(chapterIds: Collection<String>) {
        val known = chapterIds.filter { pending.remove(it) != null }
        if (known.isEmpty()) return
        prefs?.edit()?.apply { known.forEach { remove(it) } }?.apply()
    }

    /** The server still lists chapters as read whose unread mark has not reached it. */
    @Synchronized
    internal fun withoutPendingUnread(serverReadIds: List<String>): List<String> =
        serverReadIds.filterNot { pending[it]?.read == false }

    /** The marks belong to the account, so they go when the user logs out. */
    @Synchronized
    fun clear() {
        pending.clear()
        prefs?.edit()?.clear()?.apply()
        appContext?.let { ReadSyncWorker.cancel(it) }
    }

    internal fun scheduleIfPending(policy: ExistingWorkPolicy) {
        val context = appContext ?: return
        if (snapshot().isNotEmpty()) ReadSyncWorker.enqueue(context, policy)
    }

    private fun encode(mark: PendingRead) = "${mark.stamp}:${if (mark.read) "r" else "u"}:${mark.mangaId}"

    private fun decode(value: String?): PendingRead? {
        val parts = value?.split(":", limit = 3) ?: return null
        val stamp = parts[0].toLongOrNull() ?: return null
        if (parts.size != 3) return null
        return PendingRead(mangaId = parts[2], read = parts[1] == "r", stamp = stamp)
    }
}
