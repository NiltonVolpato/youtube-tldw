package to.volpa.youtubetldw.updater

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppUpdateClientTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateClient.isNewerVersion("1.1.0", "1.0.0"))
        assertTrue(AppUpdateClient.isNewerVersion("1.10.0", "1.2.0"))
        assertTrue(AppUpdateClient.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdateClient.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(AppUpdateClient.isNewerVersion("0.9.9", "1.0.0"))
        assertFalse(AppUpdateClient.isNewerVersion("invalid", "1.0.0"))
    }

    @Test
    fun ignoresCobaltAndDraftReleasesAndFindsNewerAppRelease() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {"tag_name":"cobalt-v2.0.9","draft":false,"prerelease":false,"assets":[{"name":"cobalt-arm.apk","browser_download_url":"https://example.com/cobalt.apk"}]},
                      {"tag_name":"v1.3.0","draft":true,"prerelease":false,"assets":[{"name":"youtube-tldw-v1.3.0.apk","browser_download_url":"https://example.com/draft.apk"}]},
                      {"tag_name":"v1.2.0","draft":false,"prerelease":false,"body":"Faster UI","assets":[{"name":"youtube-tldw-v1.2.0.apk","browser_download_url":"https://example.com/app.apk"}]}
                    ]
                    """.trimIndent(),
                ),
        )

        val client = AppUpdateClient(releasesUrl = server.url("/releases").toString())
        val release = client.checkForUpdate(currentVersion = "1.0.0")

        assertNotNull(release)
        assertEquals("v1.2.0", release!!.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals("https://example.com/app.apk", release.apkUrl)
        assertEquals("Faster UI", release.releaseNotes)
    }

    @Test
    fun returnsNullWhenAlreadyOnLatestVersion() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"tag_name":"v1.0.0","draft":false,"prerelease":false,"assets":[{"name":"youtube-tldw-v1.0.0.apk","browser_download_url":"https://example.com/app.apk"}]}]""",
                ),
        )

        val client = AppUpdateClient(releasesUrl = server.url("/releases").toString())
        assertNull(client.checkForUpdate(currentVersion = "1.0.0"))
    }

    @Test
    fun downloadsApkAtomicallyAndSurfacesHttpErrors() = runTest {
        val apkBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x11, 0x22)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(apkBytes)))
        server.enqueue(MockResponse().setResponseCode(500))

        val client = AppUpdateClient(releasesUrl = server.url("/releases").toString())
        val dest = File(tempFolder.root, "updates/youtube-tldw.apk")
        val saved = client.downloadApk(server.url("/app.apk").toString(), dest)

        assertTrue(saved.exists())
        assertArrayEquals(apkBytes, saved.readBytes())

        var failed = false
        try {
            client.checkForUpdate("1.0.0")
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
    }
}
