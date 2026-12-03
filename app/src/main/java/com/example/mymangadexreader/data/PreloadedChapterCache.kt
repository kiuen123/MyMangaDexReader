package com.example.mymangadexreader.data

import com.example.mymangadexreader.data.model.AtHomeResponse
import java.util.concurrent.ConcurrentHashMap

object PreloadedChapterCache {
    private val cache = ConcurrentHashMap<String, AtHomeResponse>()

    fun put(chapterId: String, response: AtHomeResponse) {
        if (cache.size > 4) {
            cache.keys.firstOrNull()?.let { cache.remove(it) }
        }
        cache[chapterId] = response
    }

    fun get(chapterId: String): AtHomeResponse? = cache[chapterId]

    fun remove(chapterId: String) {
        cache.remove(chapterId)
    }
}
