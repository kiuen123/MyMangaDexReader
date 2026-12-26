package com.example.mymangadexreader

import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.ChapterNavigationManager.ChapterInfo
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.secret.InMemorySharedPreferences
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.worker.downloadPageFile
import com.example.mymangadexreader.data.worker.downloadTempDir
import com.example.mymangadexreader.navigation.Routes
import java.io.File
import java.io.IOException
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element

class PriorityBugRegressionTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Before
    fun resetNavigation() {
        ChapterNavigationManager.setChapterList(emptyList(), "", mangaId = null, mangaTitle = "")
    }

    // ───── Route arguments: Navigation percent-decodes each path argument exactly once ─────

    private val trickyNames = listOf("100% Love", "50%25", "A+B", "a/b?c#d", "Chương 1: Mở đầu")

    /** Strict percent-decoding that, like Navigation, does not turn '+' into a space. */
    private fun lastArgument(route: String): String =
        URI("x:/" + route.substringAfterLast('/')).path.removePrefix("/")

    @Test
    fun `names in routes survive a single decode`() {
        trickyNames.forEach { name ->
            assertEquals(name, lastArgument(Routes.reader("id", name)))
            assertEquals(name, lastArgument(Routes.authorManga("id", name)))
            assertEquals(name, lastArgument(Routes.groupDetail("id", name)))
            assertEquals(name, lastArgument(Routes.secretTagged(1L, name)))
        }
    }

    // ───── Page download ─────

    @Test
    fun `interrupted page download leaves no file that looks complete`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setBody(Buffer().write(ByteArray(512 * 1024) { 1 }))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        val complete = ByteArray(64 * 1024) { 2 }
        server.enqueue(MockResponse().setBody(Buffer().write(complete)))
        server.start()
        try {
            val out = File(temp.root, "page_0000.img")
            val url = server.url("/p.jpg").toString()
            assertThrows(IOException::class.java) { downloadPageFile(OkHttpClient(), url, out) }
            assertFalse("partial page must not be taken for a finished one", out.exists())

            downloadPageFile(OkHttpClient(), url, out)
            assertArrayEquals(complete, out.readBytes())
            assertEquals(listOf(out.name), temp.root.list()!!.toList())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `pages left behind by older versions are not reused`() {
        // Versions up to 0.1.2 could leave truncated pages in dl_tmp_<id>.
        assertFalse(downloadTempDir(temp.root, "c1").name == "dl_tmp_c1")
    }

    // ───── Reader manga context ─────

    private fun openMangaA() = ChapterNavigationManager.setChapterList(
        list = listOf(ChapterInfo("a1", "A1"), ChapterInfo("a2", "A2")),
        clickedChapterId = "a1",
        mangaId = "A",
        mangaTitle = "Manga A",
        mangaTags = listOf("Action")
    )

    @Test
    fun `opening an unknown chapter drops the previous manga context`() {
        openMangaA()
        ChapterNavigationManager.setCurrentChapter("b1")

        assertNull(ChapterNavigationManager.currentMangaId)
        assertNull(ChapterNavigationManager.currentMangaTitle)
        assertTrue(ChapterNavigationManager.currentMangaTags.isEmpty())
        assertNull(ChapterNavigationManager.nextChapter)
        assertNull(ChapterNavigationManager.prevChapter)
    }

    @Test
    fun `downloaded chapter of another manga brings its own context`() {
        openMangaA()
        ChapterNavigationManager.setCurrentChapter(
            "b1",
            DownloadedChapterInfo("b1", mangaId = "B", mangaTitle = "Manga B", chapterTitle = "B1", pageCount = 1, totalBytes = 1L)
        )

        assertEquals("B", ChapterNavigationManager.currentMangaId)
        assertEquals("Manga B", ChapterNavigationManager.currentMangaTitle)
        assertTrue(ChapterNavigationManager.currentMangaTags.isEmpty())
        assertNull(ChapterNavigationManager.nextChapter)
    }

    @Test
    fun `moving within the list keeps the manga context`() {
        openMangaA()
        ChapterNavigationManager.setCurrentChapter("a2")

        assertEquals("A", ChapterNavigationManager.currentMangaId)
        assertEquals("a1", ChapterNavigationManager.prevChapter?.id)
        assertNull(ChapterNavigationManager.nextChapter)
    }

    @Test
    fun `clicked chapter missing from the list keeps its own manga`() {
        openMangaA()
        // Reading history can point at a chapter in another language than the loaded list.
        ChapterNavigationManager.setChapterList(
            listOf(ChapterInfo("b-vi", "B")), clickedChapterId = "b-en", mangaId = "B", mangaTitle = "Manga B"
        )
        ChapterNavigationManager.setCurrentChapter("b-en")

        assertEquals("B", ChapterNavigationManager.currentMangaId)
        assertEquals("Manga B", ChapterNavigationManager.currentMangaTitle)
    }

    @Test
    fun `tags of the previous manga are not reused for another manga`() {
        openMangaA()
        ChapterNavigationManager.setChapterList(listOf(ChapterInfo("b1", "B1")), "b1", mangaId = "B")

        assertTrue(ChapterNavigationManager.currentMangaTags.isEmpty())
        assertNull(ChapterNavigationManager.currentMangaTitle)
    }

    // ───── Secret vault ─────

    @Test
    fun `without encryption secrets are never written to the plaintext store`() {
        val plaintext = InMemorySharedPreferences()
        val vault = SecretAuthManager.openVault(encrypted = null, legacyPlaintext = plaintext)
        vault.edit().putString("nh_access_token", "test-token").apply()

        assertEquals("test-token", vault.getString("nh_access_token", null))
        assertTrue(plaintext.all.isEmpty())
    }

    @Test
    fun `old plaintext secrets move into the encrypted store once`() {
        val plaintext = InMemorySharedPreferences()
        plaintext.edit().putString("history", "old").putString("pwd_hash", "stale")
            .putInt("i", 1).putLong("l", 2L).putFloat("f", 3f).putBoolean("b", true).commit()
        val encrypted = InMemorySharedPreferences()
        encrypted.edit().putString("pwd_hash", "current").commit()

        val vault = SecretAuthManager.openVault(encrypted, plaintext)

        assertEquals("old", vault.getString("history", null))
        assertEquals("current", vault.getString("pwd_hash", null))
        assertEquals(1, vault.getInt("i", 0))
        assertEquals(2L, vault.getLong("l", 0L))
        assertEquals(3f, vault.getFloat("f", 0f))
        assertTrue(vault.getBoolean("b", false))
        assertTrue(plaintext.all.isEmpty())
    }

    @Test
    fun `without encryption old data stays readable but login tokens leave the disk`() {
        val plaintext = InMemorySharedPreferences()
        plaintext.edit().putString("favorites", "kept").putString("nh_access_token", "t")
            .putString("nh_refresh_token", "r").putString("cf_clearance", "c").commit()

        val vault = SecretAuthManager.openVault(encrypted = null, legacyPlaintext = plaintext)

        assertEquals("kept", vault.getString("favorites", null))
        assertEquals("t", vault.getString("nh_access_token", null))
        assertEquals(setOf("favorites"), plaintext.all.keys)
    }

    @Test
    fun `without encryption the password lock survives a restart`() {
        val disk = InMemorySharedPreferences()
        SecretAuthManager.openVault(encrypted = null, legacyPlaintext = disk).edit()
            .putString("pwd_salt", "salt").putString("pwd_hash", "hash")
            .putInt("pwd_failed_attempts", 4).putLong("pwd_lockout_until_ms", 9L)
            .putString("history", "private").apply()

        val restarted = SecretAuthManager.openVault(encrypted = null, legacyPlaintext = disk)

        assertEquals("salt", restarted.getString("pwd_salt", null))
        assertEquals("hash", restarted.getString("pwd_hash", null))
        assertEquals(4, restarted.getInt("pwd_failed_attempts", 0))
        assertEquals(9L, restarted.getLong("pwd_lockout_until_ms", 0L))
        assertFalse(restarted.contains("history"))
    }

    @Test
    fun `without encryption deleting old data also deletes it from disk`() {
        val disk = InMemorySharedPreferences()
        disk.edit().putString("history", "old").putString("favorites", "kept").commit()

        SecretAuthManager.openVault(encrypted = null, legacyPlaintext = disk).edit().remove("history").apply()

        assertEquals(setOf("favorites"), disk.all.keys)
    }

    // ───── Android backup ─────

    private val privateData = setOf(
        "sharedpref:auth_prefs.xml",
        "sharedpref:auth_prefs_encrypted.xml",
        "sharedpref:secret_vault_prefs_encrypted.xml",
        "sharedpref:secret_vault_prefs_encrypted_fallback.xml",
        "database:secret_catalog.db",
        "database:secret_catalog.db-wal",
        "database:secret_catalog.db-shm",
        "database:secret_catalog.db-journal",
        "file:secret_offline",
        "root:app_webview"
    )

    private fun excludedIn(file: String, section: String): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$file"))
        val parent = doc.getElementsByTagName(section).item(0) as Element? ?: return emptySet()
        val nodes = parent.getElementsByTagName("exclude")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .map { "${it.getAttribute("domain")}:${it.getAttribute("path")}" }.toSet()
    }

    @Test
    fun `private data is excluded from every Android backup path`() {
        listOf(
            "backup_rules.xml" to "full-backup-content",
            "data_extraction_rules.xml" to "cloud-backup",
            "data_extraction_rules.xml" to "device-transfer"
        ).forEach { (file, section) ->
            assertEquals("$file <$section>", emptySet<String>(), privateData - excludedIn(file, section))
        }
    }
}
