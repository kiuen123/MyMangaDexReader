package com.example.mymangadexreader.data.secret

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

enum class NhentaiSortOption(val apiValue: String, val displayName: String) {
    NEWEST("date", "Mới nhất"),
    POPULAR("popular", "Phổ biến"),
    POPULAR_WEEK("popular-week", "Hot tuần"),
    POPULAR_TODAY("popular-today", "Hot hôm nay")
}

data class NhentaiGalleryListResponse(
    val result: List<NhentaiGalleryDto> = emptyList(),
    @SerializedName("num_pages") val numPages: Int = 1,
    @SerializedName("per_page") val perPage: Int = 25,
    val total: Int = 0
)

data class NhentaiGalleryDto(
    val id: Long = 0L,
    @SerializedName("media_id") val mediaId: String? = null,
    // v1 / nested title
    val title: NhentaiTitleDto? = null,
    // v2 top-level titles
    @SerializedName("english_title") val englishTitle: String? = null,
    @SerializedName("japanese_title") val japaneseTitle: String? = null,
    @SerializedName("pretty_title") val prettyTitle: String? = null,
    // v2 top-level thumbnail / cover (may be string path or object)
    val thumbnail: JsonElement? = null,
    val cover: JsonElement? = null,
    // v2 top-level pages array or v1 nested images
    val pages: List<NhentaiImageDto>? = null,
    val images: NhentaiImagesDto? = null,
    val scanlator: String? = null,
    @SerializedName("upload_date") val uploadDate: Long? = null,
    val tags: List<NhentaiTagDto> = emptyList(),
    @SerializedName("tag_ids") val tagIds: List<Long> = emptyList(),
    val blacklisted: Boolean? = null,
    @SerializedName("num_pages") val numPages: Int? = null,
    @SerializedName("num_favorites") val numFavorites: Int? = null,
    @SerializedName("is_favorited") val isFavorited: Boolean? = null,
    val comments: List<NhentaiCommentDto>? = null
) {
    fun displayTitle(): String =
        prettyTitle?.takeIf { it.isNotBlank() }
            ?: title?.pretty?.takeIf { it.isNotBlank() }
            ?: englishTitle?.takeIf { it.isNotBlank() }
            ?: title?.english?.takeIf { it.isNotBlank() }
            ?: japaneseTitle?.takeIf { it.isNotBlank() }
            ?: title?.japanese?.takeIf { it.isNotBlank() }
            ?: "#$id"

    fun fullTitle(): String =
        englishTitle?.takeIf { it.isNotBlank() }
            ?: title?.english?.takeIf { it.isNotBlank() }
            ?: japaneseTitle?.takeIf { it.isNotBlank() }
            ?: title?.japanese?.takeIf { it.isNotBlank() }
            ?: displayTitle()

    fun effectiveNumPages(): Int =
        numPages?.takeIf { it > 0 } ?: pages?.size ?: images?.pages?.size ?: 0

    fun coverUrl(): String {
        resolveImageElement(cover, mediaId, "cover", isThumb = true)?.let { return it }
        resolveImageElement(thumbnail, mediaId, "thumb", isThumb = true)?.let { return it }

        val nestedCover = images?.cover ?: images?.thumbnail
        if (nestedCover != null) {
            val resolved = NhentaiImageUrlResolver.resolveThumbnailUrl(nestedCover, mediaId, "cover")
            if (resolved.isNotBlank()) return resolved
        }

        val firstPage = pages?.firstOrNull() ?: images?.pages?.firstOrNull()
        if (firstPage != null) {
            return NhentaiImageUrlResolver.resolvePageUrl(firstPage, mediaId, 1)
        }
        return ""
    }

    fun pageUrls(): List<String> {
        val list = pages?.takeIf { it.isNotEmpty() } ?: images?.pages ?: return emptyList()
        return list.mapIndexed { index, img ->
            val pageNum = img.number?.takeIf { it > 0 } ?: (index + 1)
            NhentaiImageUrlResolver.resolvePageUrl(img, mediaId, pageNum)
        }.filter { it.isNotBlank() }
    }

    fun thumbnailUrls(): List<String> {
        val list = pages?.takeIf { it.isNotEmpty() } ?: images?.pages ?: return emptyList()
        return list.mapIndexed { index, img ->
            val thumbPath = img.thumbnail
            val imgPath = img.path
            when {
                !thumbPath.isNullOrBlank() -> NhentaiImageUrlResolver.normalizeThumbPath(thumbPath)
                !imgPath.isNullOrBlank() -> {
                    val derived = imgPath.replace(Regex("""(\.[^./]+)$"""), "t$1")
                    NhentaiImageUrlResolver.normalizeThumbPath(derived)
                }
                else -> {
                    val pageNum = img.number?.takeIf { it > 0 } ?: (index + 1)
                    NhentaiImageUrlResolver.resolveThumbnailUrl(img, mediaId, "${pageNum}t")
                }
            }
        }.filter { it.isNotBlank() }
    }

    fun primaryLanguage(): String? =
        tags.firstOrNull {
            it.type.equals("language", ignoreCase = true) && !it.name.equals("translated", ignoreCase = true)
        }?.name

    fun toSummary(): SecretGallerySummary = SecretGallerySummary(
        id = id,
        title = displayTitle(),
        coverUrl = coverUrl(),
        numPages = effectiveNumPages(),
        numFavorites = numFavorites ?: 0,
        language = primaryLanguage()
    )

    companion object {
        private val gson = Gson()

        private fun resolveImageElement(
            elem: JsonElement?,
            mediaId: String?,
            fallbackBaseName: String,
            isThumb: Boolean
        ): String? {
            if (elem == null || elem.isJsonNull) return null
            if (elem.isJsonPrimitive && elem.asJsonPrimitive.isString) {
                val str = elem.asString.trim()
                if (str.isBlank()) return null
                return if (isThumb) NhentaiImageUrlResolver.normalizeThumbPath(str)
                else NhentaiImageUrlResolver.normalizeImagePath(str)
            }
            if (elem.isJsonObject) {
                val dto = runCatching { gson.fromJson(elem, NhentaiImageDto::class.java) }.getOrNull()
                    ?: return null
                val resolved = if (isThumb) {
                    NhentaiImageUrlResolver.resolveThumbnailUrl(dto, mediaId, fallbackBaseName)
                } else {
                    NhentaiImageUrlResolver.resolvePageUrl(dto, mediaId, 1)
                }
                return resolved.takeIf { it.isNotBlank() }
            }
            return null
        }
    }
}

data class NhentaiTitleDto(
    val english: String? = null,
    val japanese: String? = null,
    val pretty: String? = null
)

data class NhentaiImagesDto(
    val pages: List<NhentaiImageDto> = emptyList(),
    val cover: NhentaiImageDto? = null,
    val thumbnail: NhentaiImageDto? = null
)

data class NhentaiImageDto(
    val t: String? = null,
    val w: Int? = null,
    val h: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val number: Int? = null,
    val path: String? = null,
    val url: String? = null,
    val thumbnail: String? = null
)

data class NhentaiTagDto(
    val id: Long = 0L,
    val type: String? = null,
    val name: String = "",
    val slug: String? = null,
    val url: String? = null,
    val count: Int = 0
)

data class NhentaiTagPaginatedResponse(
    val result: List<NhentaiTagDto> = emptyList(),
    @SerializedName("num_pages") val numPages: Int = 1,
    @SerializedName("per_page") val perPage: Int = 100,
    val total: Int? = null
)

data class NhentaiUserDto(
    val id: Long? = null,
    val username: String? = null,
    val slug: String? = null,
    @SerializedName("avatar_url") val avatarUrl: String? = null
)

data class NhentaiCommentDto(
    val id: Long = 0L,
    @SerializedName("gallery_id") val galleryId: Long? = null,
    val poster: NhentaiUserDto? = null,
    @SerializedName("post_date") val postDate: Long? = null,
    val body: String = ""
)

data class NhentaiCommentRequest(
    val body: String
)

data class NhentaiFavoriteResponse(
    val favorited: Boolean? = null,
    @SerializedName("is_favorited") val isFavorited: Boolean? = null,
    @SerializedName("num_favorites") val numFavorites: Int? = null
)

data class NhentaiRelatedResponse(
    val result: List<NhentaiGalleryDto> = emptyList()
)

data class NhentaiBlacklistRequest(
    @SerializedName("tag_id") val tagId: Long
)

data class NhentaiRefreshRequest(
    @SerializedName("refresh_token") val refreshToken: String
)

data class NhentaiAuthResponse(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    val token: String? = null
)

object NhentaiImageUrlResolver {
    private const val IMAGE_CDN = "https://i.nhentai.net"
    private const val THUMB_CDN = "https://t.nhentai.net"

    fun extensionForType(typeCode: String?): String = when (typeCode?.lowercase()) {
        "p", "png" -> "png"
        "g", "gif" -> "gif"
        "w", "webp" -> "webp"
        else -> "jpg"
    }

    fun normalizeImagePath(path: String): String =
        if (path.startsWith("http://") || path.startsWith("https://")) path
        else "$IMAGE_CDN/${path.trimStart('/')}"

    fun normalizeThumbPath(path: String): String =
        if (path.startsWith("http://") || path.startsWith("https://")) path
        else "$THUMB_CDN/${path.trimStart('/')}"

    fun resolvePageUrl(image: NhentaiImageDto, mediaId: String?, pageNumber: Int): String {
        image.url?.takeIf { it.startsWith("http") }?.let { return it }
        image.path?.takeIf { it.isNotBlank() }?.let { return normalizeImagePath(it) }
        val cleanMediaId = mediaId?.takeIf { it.isNotBlank() } ?: return ""
        val ext = extensionForType(image.t)
        return "$IMAGE_CDN/galleries/$cleanMediaId/$pageNumber.$ext"
    }

    fun resolveThumbnailUrl(image: NhentaiImageDto, mediaId: String?, fileBaseName: String): String {
        image.url?.takeIf { it.startsWith("http") }?.let { return it }
        image.path?.takeIf { it.isNotBlank() }?.let { return normalizeThumbPath(it) }
        val cleanMediaId = mediaId?.takeIf { it.isNotBlank() } ?: return ""
        val ext = extensionForType(image.t)
        return "$THUMB_CDN/galleries/$cleanMediaId/$fileBaseName.$ext"
    }
}
