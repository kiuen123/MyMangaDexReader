package com.example.mymangadexreader.data

/** Lưu danh sách chương của manga hiện tại để hỗ trợ chuyển chương khi đọc */
object ChapterNavigationManager {
    /** [number] và [groupIds] giúp chọn đúng chương kế khi nhiều nhóm dịch cùng đăng một chương. */
    data class ChapterInfo(
        val id: String,
        val title: String,
        val number: String? = null,
        val groupIds: List<String> = emptyList()
    )

    /** Danh sách chương và truyện của một lần đọc; trình đọc giữ lại để khôi phục khi quay về từ truyện khác. */
    class Snapshot internal constructor(
        internal val chapters: List<ChapterInfo> = emptyList(),
        internal val currentIndex: Int = -1,
        internal val openedChapterId: String? = null,
        val mangaId: String? = null,
        val mangaTitle: String? = null,
        val mangaTags: List<String> = emptyList()
    ) {
        /** Null khi chương đang đọc không nằm trong danh sách, ví dụ chương thuộc ngôn ngữ khác. */
        val nextChapter: ChapterInfo? get() = neighbour(step = 1)
        val prevChapter: ChapterInfo? get() = neighbour(step = -1)

        /** Chương gần nhất có số khác chương đang đọc; nếu nhiều nhóm cùng đăng thì ưu tiên nhóm đang đọc. */
        private fun neighbour(step: Int): ChapterInfo? {
            val here = chapters.getOrNull(currentIndex) ?: return null
            val ahead = generateSequence(currentIndex + step) { it + step }
                .takeWhile { it in chapters.indices }
                .map { chapters[it] }
                .dropWhile { it.isSameChapterAs(here) }
                .toList()
            val nearest = ahead.firstOrNull() ?: return null
            return ahead.takeWhile { it.id == nearest.id || it.isSameChapterAs(nearest) }
                .firstOrNull { other -> other.groupIds.any { it in here.groupIds } }
                ?: nearest
        }

        private fun ChapterInfo.isSameChapterAs(other: ChapterInfo): Boolean =
            id == other.id || (number != null && number == other.number)
    }

    private var current = Snapshot()

    val currentMangaId: String? get() = current.mangaId
    val currentMangaTitle: String? get() = current.mangaTitle
    val currentMangaTags: List<String> get() = current.mangaTags

    fun snapshot(): Snapshot = current

    fun restore(snapshot: Snapshot) {
        current = snapshot
    }

    /** Gọi từ MangaDetailScreen khi click vào chương */
    fun setChapterList(
        list: List<ChapterInfo>,
        clickedChapterId: String,
        mangaId: String? = null,
        mangaTitle: String? = null,
        mangaTags: List<String> = emptyList()
    ) {
        val sameManga = mangaId != null && mangaId == currentMangaId
        current = Snapshot(
            chapters = list,
            currentIndex = list.indexOfFirst { it.id == clickedChapterId },
            openedChapterId = clickedChapterId,
            mangaId = mangaId,
            mangaTitle = mangaTitle ?: currentMangaTitle.takeIf { sameManga },
            mangaTags = mangaTags.ifEmpty { if (sameManga) currentMangaTags else emptyList() }
        )
    }

    /**
     * Cập nhật index khi ReaderScreen tải một chương (để sync khi navigate).
     * Chương không thuộc danh sách hiện tại sẽ lấy thông tin truyện từ [downloaded], hoặc bỏ thông tin truyện cũ.
     */
    fun setCurrentChapter(chapterId: String, downloaded: DownloadedChapterInfo? = null) {
        val idx = current.chapters.indexOfFirst { it.id == chapterId }
        if (idx >= 0) {
            current = Snapshot(
                current.chapters, idx, chapterId, currentMangaId, currentMangaTitle, currentMangaTags
            )
        } else if (chapterId != current.openedChapterId) {
            setChapterList(
                list = listOfNotNull(downloaded?.let { ChapterInfo(it.chapterId, it.chapterTitle) }),
                clickedChapterId = chapterId,
                mangaId = downloaded?.mangaId?.takeIf { it.isNotBlank() },
                mangaTitle = downloaded?.mangaTitle
            )
        }
    }

    val nextChapter: ChapterInfo? get() = current.nextChapter
    val prevChapter: ChapterInfo? get() = current.prevChapter
}
