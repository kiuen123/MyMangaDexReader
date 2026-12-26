package com.example.mymangadexreader.data.model

import com.google.gson.TypeAdapter
import com.google.gson.annotations.JsonAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

// ───── Manga list response ─────
data class MangaListResponse(
    val result: String,
    val data: List<MangaData>,
    val limit: Int,
    val offset: Int,
    val total: Int
)

data class MangaData(
    val id: String,
    val type: String,
    val attributes: MangaAttributes,
    val relationships: List<Relationship>
)

data class MangaAttributes(
    val title: Map<String, String>,
    val description: Map<String, String>?,
    val status: String?,
    val contentRating: String?,
    val tags: List<Tag>?,
    val year: Int?,
    val state: String?,
    val lastChapter: String?,
    val availableTranslatedLanguages: List<String?>?,
    val updatedAt: String? = null,
    val latestUploadedChapter: String? = null
) {
    fun getTitle(): String =
        title["en"] ?: title.values.firstOrNull() ?: "Unknown Title"

    fun getDescription(): String =
        description?.get("en") ?: description?.values?.firstOrNull() ?: "No description."
}

data class TagListResponse(
    val result: String,
    val data: List<Tag>
)

data class Tag(
    val id: String,
    val attributes: TagAttributes?
)

data class TagAttributes(
    val name: Map<String, String>,
    val group: String? = null
) {
    fun getName(): String = name["en"] ?: name.values.firstOrNull() ?: ""
}

// ───── Relationships ─────
data class Relationship(
    val id: String,
    val type: String,
    val related: String? = null,
    val attributes: RelationshipAttributes?
)

data class RelationshipAttributes(
    // cover_art
    val fileName: String?,
    // author / artist / scanlation_group
    val name: String?,
    // user
    val username: String?,
    // manga (in chapter relationships)
    val title: Map<String, String>? = null
) {
    fun getMangaTitle(): String? = title?.get("en") ?: title?.values?.firstOrNull()
}

// ───── Chapter feed ─────
data class ChapterListResponse(
    val result: String,
    val data: List<ChapterData>,
    val limit: Int,
    val offset: Int,
    val total: Int
)

data class ChapterData(
    val id: String,
    val attributes: ChapterAttributes,
    val relationships: List<Relationship> = emptyList()
) {
    /** Tên nhóm dịch đầu tiên (nếu có) */
    fun getScanlationGroup(): String? =
        relationships.firstOrNull { it.type == "scanlation_group" }?.attributes?.name

    /** Username người đăng (nếu không có nhóm dịch) */
    fun getUploaderName(): String? =
        relationships.firstOrNull { it.type == "user" }?.attributes?.username

    /** Hiển thị nhóm dịch hoặc người đăng */
    fun getUploaderDisplay(): String? = getScanlationGroup() ?: getUploaderName()
}

data class ChapterAttributes(
    val title: String?,
    val chapter: String?,
    val volume: String?,
    val translatedLanguage: String?,
    val pages: Int,
    val publishAt: String?,
    val externalUrl: String? = null
) {
    fun getDisplayTitle(): String {
        val chNum = chapter?.let { "Ch.$it" } ?: ""
        val vol = volume?.let { " Vol.$it" } ?: ""
        val ttl = if (!title.isNullOrBlank()) " – $title" else ""
        return "$chNum$vol$ttl".ifBlank { "Oneshot" }
    }
}

// ───── At-home (page URLs) ─────
data class AtHomeResponse(
    val result: String,
    val baseUrl: String,
    val chapter: AtHomeChapter
)

data class AtHomeChapter(
    val hash: String,
    val data: List<String>,
    val dataSaver: List<String>
)

// Helper to build cover URL
fun buildCoverUrl(mangaId: String, fileName: String, size: Int = 256): String =
    "https://uploads.mangadex.org/covers/$mangaId/$fileName.$size.jpg"

// ───── Manga reading status ─────
data class MangaStatusResponse(
    val result: String,
    val statuses: Map<String, String>   // mangaId -> status code
)

data class SetStatusRequest(
    @field:JsonAdapter(ExplicitNullStringAdapter::class, nullSafe = false) val status: String?
)

/** Writes `null` where Gson would leave the field out: MangaDex removes a status only for `{"status":null}`. */
class ExplicitNullStringAdapter : TypeAdapter<String?>() {
    override fun write(writer: JsonWriter, value: String?) {
        val serializeNulls = writer.serializeNulls
        writer.serializeNulls = true
        writer.value(value)
        writer.serializeNulls = serializeNulls
    }

    override fun read(reader: JsonReader): String? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        return reader.nextString()
    }
}

data class SimpleResponse(val result: String)

// ───── Manga Statistics ─────
data class MangaStatisticsResponse(
    val result: String,
    val statistics: Map<String, MangaStatisticsData> = emptyMap()
)

data class MangaStatisticsData(
    val rating: MangaRatingStats? = null,
    val follows: Int = 0,
    val comments: MangaCommentsStats? = null
)

data class MangaCommentsStats(
    val threadId: Int? = null,
    val repliesCount: Int = 0
)

data class MangaRatingStats(
    val average: Double? = null,
    val bayesian: Double? = null
)

// ───── User Manga Rating ─────
data class RatingRequest(val rating: Int)

data class UserRatingResponse(
    val result: String,
    val ratings: Map<String, UserRatingEntry> = emptyMap()
)

data class UserRatingEntry(
    val rating: Int,
    val createdAt: String? = null
)

// ───── Two-way Read Markers ─────
data class MangaReadMarkersResponse(
    val result: String,
    val data: List<String> = emptyList()
)

// ───── Cover Art Gallery ─────
data class CoverListResponse(
    val result: String,
    val data: List<CoverData> = emptyList(),
    val limit: Int = 100,
    val offset: Int = 0,
    val total: Int = 0
)

data class CoverData(
    val id: String,
    val type: String,
    val attributes: CoverAttributes
)

data class CoverAttributes(
    val volume: String? = null,
    val fileName: String,
    val description: String? = null,
    val locale: String? = null
)

// ───── Scanlation Group ─────
data class ScanlationGroupResponse(
    val result: String,
    val data: ScanlationGroupData
)

data class ScanlationGroupData(
    val id: String,
    val type: String,
    val attributes: ScanlationGroupAttributes
)

data class ScanlationGroupAttributes(
    val name: String,
    val website: String? = null,
    val discord: String? = null,
    val twitter: String? = null,
    val description: String? = null,
    val official: Boolean = false,
    val verified: Boolean = false
)

// ───── Aggregate (Missing chapters detection) ─────
data class AggregateResponse(
    val result: String,
    val volumes: com.google.gson.JsonElement? = null
)

object AggregateGapDetector {
    /**
     * Parses MangaDex /manga/{id}/aggregate `volumes` JSON safely (can be Object or empty Array [])
     * and returns sorted missing integer chapter numbers between min (at least 1) and max chapter.
     */
    fun findMissingChapterNumbers(volumesElement: com.google.gson.JsonElement?): List<Int> {
        if (volumesElement == null || !volumesElement.isJsonObject) return emptyList()
        val presentInts = mutableSetOf<Int>()
        val volumesObj = volumesElement.asJsonObject
        for ((_, volValue) in volumesObj.entrySet()) {
            if (!volValue.isJsonObject) continue
            val chaptersEl = volValue.asJsonObject.get("chapters") ?: continue
            if (!chaptersEl.isJsonObject) continue
            for ((chKey, _) in chaptersEl.asJsonObject.entrySet()) {
                val asDouble = chKey.toDoubleOrNull() ?: continue
                val intVal = asDouble.toInt()
                if (intVal >= 1 && asDouble == intVal.toDouble() && intVal <= 5000) {
                    presentInts.add(intVal)
                }
            }
        }
        if (presentInts.size < 2) return emptyList()
        val minCh = presentInts.minOrNull()?.coerceAtMost(1) ?: 1
        val maxCh = presentInts.maxOrNull() ?: return emptyList()
        if (maxCh - minCh > 2500) return emptyList()
        val missing = mutableListOf<Int>()
        for (n in minCh..maxCh) {
            if (n >= 1 && n !in presentInts) {
                missing.add(n)
            }
        }
        return missing
    }
}

// ───── Batch Read Markers (GET /manga/read) ─────
data class BatchReadMarkersResponse(
    val result: String,
    val data: com.google.gson.JsonElement? = null
)

object BatchReadMarkersParser {
    fun parseGrouped(dataEl: com.google.gson.JsonElement?): Map<String, List<String>> {
        if (dataEl == null || !dataEl.isJsonObject) return emptyMap()
        val result = linkedMapOf<String, List<String>>()
        for ((mangaId, arrEl) in dataEl.asJsonObject.entrySet()) {
            if (!arrEl.isJsonArray) continue
            result[mangaId] = arrEl.asJsonArray.mapNotNull {
                if (it.isJsonPrimitive) it.asString else null
            }
        }
        return result
    }
}

// ───── Scanlation Group List ─────
data class ScanlationGroupListResponse(
    val result: String,
    val data: List<ScanlationGroupData> = emptyList(),
    val limit: Int = 20,
    val offset: Int = 0,
    val total: Int = 0
)

// ───── Author / Artist ─────
data class AuthorListResponse(
    val result: String,
    val data: List<AuthorData> = emptyList(),
    val limit: Int = 20,
    val offset: Int = 0,
    val total: Int = 0
)

data class AuthorSingleResponse(
    val result: String,
    val data: AuthorData
)

data class AuthorData(
    val id: String,
    val type: String,
    val attributes: AuthorAttributes
)

data class AuthorAttributes(
    val name: String,
    val biography: com.google.gson.JsonElement? = null,
    val twitter: String? = null,
    val pixiv: String? = null,
    val website: String? = null,
    val youtube: String? = null
) {
    fun getBiographyText(): String? {
        val bio = biography ?: return null
        if (!bio.isJsonObject) return null
        val obj = bio.asJsonObject
        val preferred = obj.get("en") ?: obj.entrySet().firstOrNull()?.value
        return preferred?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
    }
}

// ───── Report Reasons & Submission ─────
data class ReportReasonListResponse(
    val result: String,
    val data: List<ReportReasonData> = emptyList()
)

data class ReportReasonData(
    val id: String,
    val type: String,
    val attributes: ReportReasonAttributes
)

data class ReportReasonAttributes(
    val reason: com.google.gson.JsonElement? = null,
    val detailsRequired: Boolean = false
) {
    fun getReasonText(): String {
        val r = reason ?: return "Lý do khác"
        if (r.isJsonPrimitive) return r.asString
        if (r.isJsonObject) {
            val obj = r.asJsonObject
            val text = obj.get("en") ?: obj.entrySet().firstOrNull()?.value
            if (text != null && text.isJsonPrimitive) return text.asString
        }
        return "Lý do khác"
    }
}

data class CreateReportRequest(
    val category: String,
    val reason: String,
    val objectId: String,
    val details: String = ""
)
