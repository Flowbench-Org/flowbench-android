package com.flowbench.companion

import com.flowbench.companion.data.AppUpdater
import com.flowbench.companion.data.GITEE_RELEASES_URL
import com.flowbench.companion.data.GitHubAssetDto
import com.flowbench.companion.data.NoPublishedReleaseException
import com.flowbench.companion.data.UpdateDownloadProgress
import com.flowbench.companion.data.UpdateRateLimitException
import com.flowbench.companion.data.UpdateVerificationException
import com.flowbench.companion.data.cleanupOldUpdates
import com.flowbench.companion.data.computeFileSha256
import com.flowbench.companion.data.extractSha256Digest
import com.flowbench.companion.data.extractTagFromLatestUrl
import com.flowbench.companion.data.isNewerVersion
import com.flowbench.companion.data.isTrustedDownloadUrl
import com.flowbench.companion.data.parseSha256SumsText
import com.flowbench.companion.data.pickApkAsset
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class AppUpdaterTest {
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("flowbench-updater-test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun versionComparison_handlesSemverPrefixesAndPrereleases() {
        assertTrue(isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("1.10.0", "1.2.9"))
        assertTrue(isNewerVersion("2.0.0", "1.99.99"))
        assertTrue(isNewerVersion("1.0.0", "1.0.0-rc1"))
        assertFalse(isNewerVersion("1.0.0-rc1", "1.0.0"))
        assertFalse(isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("0.9.9", "1.0.0"))
        assertFalse(isNewerVersion("", "1.0.0"))
    }

    @Test
    fun assetPicking_prefersStandardReleaseApkAndRejectsUntrustedUrls() {
        val hash = "a".repeat(64)
        val assets = listOf(
            GitHubAssetDto(
                name = "FlowBench-Android-v1.0.1-debug.apk",
                browserDownloadUrl = "https://github.com/Flowbench-Org/flowbench-android/releases/download/v1.0.1/FlowBench-Android-v1.0.1-debug.apk",
                size = 2000L,
            ),
            GitHubAssetDto(
                name = "FlowBench-Android-v1.0.1.apk",
                browserDownloadUrl = "https://evil.example.com/FlowBench-Android-v1.0.1.apk",
                size = 1000L,
            ),
            GitHubAssetDto(
                name = "FlowBench-Android-v1.0.1.apk",
                browserDownloadUrl = "https://github.com/Flowbench-Org/flowbench-android/releases/download/v1.0.1/FlowBench-Android-v1.0.1.apk",
                size = 123456L,
                digest = "sha256:$hash",
            ),
            GitHubAssetDto(
                name = "SHA256SUMS.txt",
                browserDownloadUrl = "https://github.com/Flowbench-Org/flowbench-android/releases/download/v1.0.1/SHA256SUMS.txt",
                size = 95L,
            ),
        )

        val picked = pickApkAsset("v1.0.1", assets)
        assertNotNull(picked)
        assertEquals("FlowBench-Android-v1.0.1.apk", picked!!.name)
        assertEquals(123456L, picked.sizeBytes)
        assertEquals(hash, picked.sha256)
        assertTrue(isTrustedDownloadUrl(picked.downloadUrl))
        assertFalse(isTrustedDownloadUrl("http://github.com/foo.apk"))
        assertFalse(isTrustedDownloadUrl("https://evil.example.com/foo.apk"))
        assertEquals(hash, extractSha256Digest("SHA256:$hash"))
        assertEquals("", extractSha256Digest("md5:1234"))
        assertEquals(
            "v1.0.1",
            extractTagFromLatestUrl("https://github.com/Flowbench-Org/flowbench-android/releases/tag/v1.0.1"),
        )
        assertNull(extractTagFromLatestUrl("https://github.com/Flowbench-Org/flowbench-android/releases"))
    }

    @Test
    fun checkAndDownloadApk_verifiesSha256AndReusesCachedFile() = runTest {
        val apkBytes = "FAKE-APK-PAYLOAD-FOR-UNIT-TEST-v1.0.2".repeat(500).toByteArray()
        val expectedHash = sha256Hex(apkBytes)
        var downloadHits = 0

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/latest" -> {
                        val dlUrl = server.url("/releases/download/v1.0.2/FlowBench-Android-v1.0.2.apk").toString()
                        MockResponse().setBody(
                            """{
                                "tag_name":"v1.0.2",
                                "name":"FlowBench Android v1.0.2",
                                "body":"Bug fixes and improvements",
                                "html_url":"https://github.com/Flowbench-Org/flowbench-android/releases/tag/v1.0.2",
                                "published_at":"2026-12-16T08:00:00Z",
                                "draft":false,
                                "prerelease":false,
                                "assets":[
                                    {"name":"FlowBench-Android-v1.0.2.apk","browser_download_url":"$dlUrl","size":${apkBytes.size},"digest":"sha256:$expectedHash"}
                                ]
                            }"""
                        )
                    }

                    "/releases/download/v1.0.2/FlowBench-Android-v1.0.2.apk" -> {
                        downloadHits++
                        MockResponse().setBody(Buffer().write(apkBytes))
                    }

                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val updater = AppUpdater(
            apiUrl = server.url("/api/latest").toString(),
            latestPageUrl = server.url("/releases/latest").toString(),
            allowHttpForTests = true,
        )

        val info = updater.checkLatestRelease()
        assertEquals("v1.0.2", info.tagName)
        assertEquals("1.0.2", info.version)
        assertEquals("Bug fixes and improvements", info.notes)
        assertNotNull(info.asset)
        assertEquals(expectedHash, info.asset!!.sha256)

        val progressEvents = mutableListOf<UpdateDownloadProgress>()
        val file1 = updater.downloadApk(info, tempDir) { progressEvents.add(it) }
        assertTrue(file1.isFile)
        assertEquals(apkBytes.size.toLong(), file1.length())
        assertEquals(expectedHash, computeFileSha256(file1))
        assertEquals(1, downloadHits)
        assertTrue(progressEvents.isNotEmpty())
        assertEquals(apkBytes.size.toLong(), progressEvents.last().downloadedBytes)

        // Second call should reuse the verified cached APK without hitting the server again
        val file2 = updater.downloadApk(info, tempDir)
        assertEquals(file1.absolutePath, file2.absolutePath)
        assertEquals(1, downloadHits)
    }

    @Test
    fun checkLatestRelease_fallsBackToRedirectWhenApiRateLimited() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/latest" -> MockResponse().setResponseCode(403).setBody("""{"message":"API rate limit exceeded"}""")
                    "/Flowbench-Org/flowbench-android/releases/latest" -> MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", "/Flowbench-Org/flowbench-android/releases/tag/v1.2.0")
                    "/Flowbench-Org/flowbench-android/releases/tag/v1.2.0" -> MockResponse().setResponseCode(200)
                    "/Flowbench-Org/flowbench-android/releases/download/v1.2.0/FlowBench-Android-v1.2.0.apk" ->
                        MockResponse().setResponseCode(200).addHeader("Content-Length", "14000000")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val updater = AppUpdater(
            apiUrl = server.url("/api/latest").toString(),
            latestPageUrl = server.url("/Flowbench-Org/flowbench-android/releases/latest").toString(),
            allowHttpForTests = true,
        )

        val info = updater.checkLatestRelease()
        assertEquals("v1.2.0", info.tagName)
        assertEquals("1.2.0", info.version)
        assertNotNull(info.asset)
        assertEquals("FlowBench-Android-v1.2.0.apk", info.asset!!.name)
        assertEquals(14000000L, info.asset!!.sizeBytes)
    }

    @Test
    fun downloadApk_rejectsCorruptSha256AndCleansPartFile() = runTest {
        val apkBytes = "CORRUPT-DATA".toByteArray()
        val wrongHash = "0".repeat(64)
        val dlUrl = server.url("/bad.apk").toString()

        server.enqueue(
            MockResponse().setBody(
                """{
                    "tag_name":"v1.0.3",
                    "name":"FlowBench Android v1.0.3",
                    "body":"",
                    "html_url":"https://github.com/Flowbench-Org/flowbench-android/releases/tag/v1.0.3",
                    "assets":[
                        {"name":"FlowBench-Android-v1.0.3.apk","browser_download_url":"$dlUrl","size":${apkBytes.size},"digest":"sha256:$wrongHash"}
                    ]
                }"""
            )
        )
        server.enqueue(MockResponse().setBody(Buffer().write(apkBytes)))

        val updater = AppUpdater(
            apiUrl = server.url("/api/latest").toString(),
            latestPageUrl = server.url("/releases/latest").toString(),
            allowHttpForTests = true,
        )
        val info = updater.checkLatestRelease()

        var caught: UpdateVerificationException? = null
        try {
            updater.downloadApk(info, tempDir)
        } catch (exc: UpdateVerificationException) {
            caught = exc
        }
        assertNotNull(caught)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun cleanupOldUpdates_removesPartAndOutdatedApksOnly() {
        val oldApk = File(tempDir, "FlowBench-Android-1.0.0.apk").apply { writeText("old") }
        val sameApk = File(tempDir, "FlowBench-Android-1.0.1.apk").apply { writeText("same") }
        val partFile = File(tempDir, "FlowBench-Android-1.0.2.apk.deadbeef.part").apply { writeText("part") }
        val newerApk = File(tempDir, "FlowBench-Android-1.0.2.apk").apply { writeText("new") }

        cleanupOldUpdates(tempDir, "1.0.1")

        assertFalse(oldApk.exists())
        assertFalse(sameApk.exists())
        assertFalse(partFile.exists())
        assertTrue(newerApk.exists())
    }

    @Test
    fun giteeMirror_checksPublishedReleaseAndValidatesGiteeUrls() = runTest {
        assertTrue(
            isTrustedDownloadUrl(
                "https://gitee.com/flowbench-org/flowbench-android/releases/download/v1.0.4/FlowBench-Android-v1.0.4.apk",
                allowGitee = true,
            )
        )
        assertFalse(
            isTrustedDownloadUrl(
                "https://gitee.com/flowbench-org/flowbench-android/releases/download/v1.0.4/FlowBench-Android-v1.0.4.apk",
                allowGitee = false,
            )
        )
        assertFalse(
            isTrustedDownloadUrl(
                "https://gitee.com/someone-else/flowbench-android/releases/download/v1.0.4/FlowBench-Android-v1.0.4.apk",
                allowGitee = true,
            )
        )
        assertFalse(
            isTrustedDownloadUrl(
                "http://gitee.com/flowbench-org/flowbench-android/releases/download/v1.0.4/FlowBench-Android-v1.0.4.apk",
                allowGitee = true,
            )
        )

        val apkBytes = "FAKE-GITEE-APK-v1.0.5".repeat(200).toByteArray()
        val expectedHash = sha256Hex(apkBytes)
        val dlUrl = server.url("/gitee/download/FlowBench-Android-v1.0.5.apk").toString()
        var githubHits = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/github/latest" -> {
                        githubHits++
                        MockResponse().setResponseCode(500)
                    }
                    "/gitee/latest" -> MockResponse().setBody(
                        """{
                            "tag_name":"v1.0.5",
                            "name":"FlowBench Android v1.0.5",
                            "body":"Mirror release notes",
                            "assets":[
                                {"name":"FlowBench-Android-v1.0.5.apk","browser_download_url":"$dlUrl","size":${apkBytes.size},"digest":"sha256:$expectedHash"}
                            ]
                        }"""
                    )
                    "/gitee/download/FlowBench-Android-v1.0.5.apk" -> MockResponse().setBody(Buffer().write(apkBytes))
                    "/gitee/missing" -> MockResponse().setResponseCode(404).setBody("""{"message":"404 Not Found"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val updater = AppUpdater(
            apiUrl = server.url("/github/latest").toString(),
            latestPageUrl = server.url("/github/page").toString(),
            giteeApiUrl = server.url("/gitee/latest").toString(),
            allowHttpForTests = true,
        )
        val info = updater.checkLatestRelease(useChinaMirror = true)
        assertEquals(0, githubHits)
        assertTrue(info.fromChinaMirror)
        assertEquals("v1.0.5", info.tagName)
        assertEquals("$GITEE_RELEASES_URL/tag/v1.0.5", info.htmlUrl)
        assertNotNull(info.asset)
        val downloaded = updater.downloadApk(info, tempDir)
        assertEquals(expectedHash, computeFileSha256(downloaded))

        // 404 on Gitee releases/latest must fail with NoPublishedReleaseException (no Git tag fallback)
        val missingUpdater = AppUpdater(
            apiUrl = server.url("/github/latest").toString(),
            latestPageUrl = server.url("/github/page").toString(),
            giteeApiUrl = server.url("/gitee/missing").toString(),
            allowHttpForTests = true,
        )
        var noReleaseErr: NoPublishedReleaseException? = null
        try {
            missingUpdater.checkLatestRelease(useChinaMirror = true)
        } catch (exc: NoPublishedReleaseException) {
            noReleaseErr = exc
        }
        assertNotNull(noReleaseErr)
        assertEquals(0, githubHits)
    }

    @Test
    fun giteeMirror_fallsBackToWebJsonAndSha256SumsWhenApiRateLimited() = runTest {
        val apkBytes = "FAKE-GITEE-WEB-APK-v1.0.6".repeat(200).toByteArray()
        val expectedHash = sha256Hex(apkBytes)
        val apkDlUrl = server.url("/flowbench-org/flowbench-android/releases/download/v1.0.6/FlowBench-Android-v1.0.6.apk").toString()
        val sumsDlUrl = server.url("/flowbench-org/flowbench-android/releases/download/v1.0.6/SHA256SUMS.txt").toString()
        var webAcceptHeader: String? = null
        var webXhrHeader: String? = null

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/gitee/api/latest" -> MockResponse()
                        .setResponseCode(403)
                        .setBody("403 Forbidden (Rate Limit Exceeded)")
                    "/flowbench-org/flowbench-android/releases/latest" -> {
                        webAcceptHeader = request.getHeader("Accept")
                        webXhrHeader = request.getHeader("X-Requested-With")
                        MockResponse()
                            .setResponseCode(200)
                            .setHeader("Content-Type", "application/json; charset=utf-8")
                            .setBody(
                                """{
                                    "release": {
                                        "tag": {"name": "v1.0.6"},
                                        "release": {
                                            "title": "FlowBench Android v1.0.6",
                                            "path": "/flowbench-org/flowbench-android/releases/tag/v1.0.6",
                                            "is_prerelease": false,
                                            "created_at": "2026-12-28T08:00:00+08:00",
                                            "description": "## 更新内容\n- Gitee 网页回退支持",
                                            "attach_files": [
                                                {"name": "FlowBench-Android-v1.0.6.apk", "cli_download_url": "$apkDlUrl"},
                                                {"name": "SHA256SUMS.txt", "cli_download_url": "$sumsDlUrl"}
                                            ]
                                        }
                                    }
                                }"""
                            )
                    }
                    "/flowbench-org/flowbench-android/releases/download/v1.0.6/SHA256SUMS.txt" ->
                        MockResponse().setBody("$expectedHash  FlowBench-Android-v1.0.6.apk\n")
                    "/flowbench-org/flowbench-android/releases/download/v1.0.6/FlowBench-Android-v1.0.6.apk" ->
                        MockResponse().setBody(Buffer().write(apkBytes))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val updater = AppUpdater(
            apiUrl = server.url("/github/latest").toString(),
            latestPageUrl = server.url("/github/page").toString(),
            giteeApiUrl = server.url("/gitee/api/latest").toString(),
            giteeLatestPageUrl = server.url("/flowbench-org/flowbench-android/releases/latest").toString(),
            allowHttpForTests = true,
        )

        val info = updater.checkLatestRelease(useChinaMirror = true)
        assertEquals("application/json", webAcceptHeader)
        assertEquals("XMLHttpRequest", webXhrHeader)
        assertTrue(info.fromChinaMirror)
        assertEquals("v1.0.6", info.tagName)
        assertEquals("1.0.6", info.version)
        assertEquals("FlowBench Android v1.0.6", info.title)
        assertEquals("$GITEE_RELEASES_URL/tag/v1.0.6", info.htmlUrl)
        assertTrue(info.notes.contains("Gitee 网页回退支持"))
        assertNotNull(info.asset)
        assertEquals("FlowBench-Android-v1.0.6.apk", info.asset!!.name)
        assertEquals(expectedHash, info.asset!!.sha256)

        val downloaded = updater.downloadApk(info, tempDir)
        assertEquals(expectedHash, computeFileSha256(downloaded))
    }

    @Test
    fun giteeMirror_throwsRateLimitExceptionWhenBothApiAndWebFailAfter403() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/gitee/api/latest" -> MockResponse()
                        .setResponseCode(403)
                        .setBody("403 Forbidden (Rate Limit Exceeded)")
                    "/gitee/web/latest" -> MockResponse().setResponseCode(503)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val updater = AppUpdater(
            apiUrl = server.url("/github/latest").toString(),
            latestPageUrl = server.url("/github/page").toString(),
            giteeApiUrl = server.url("/gitee/api/latest").toString(),
            giteeLatestPageUrl = server.url("/gitee/web/latest").toString(),
            allowHttpForTests = true,
        )

        var caught: UpdateRateLimitException? = null
        try {
            updater.checkLatestRelease(useChinaMirror = true)
        } catch (exc: UpdateRateLimitException) {
            caught = exc
        }
        assertNotNull(caught)
    }

    @Test
    fun parseSha256SumsText_extractsMatchingDigest() {
        val h1 = "a".repeat(64)
        val h2 = "b".repeat(64)
        val sums = """
            $h1  FlowBench-Android-v1.0.4.apk
            $h2 *dist/FlowBench-Android-v1.0.5.apk
        """.trimIndent()
        assertEquals(h1, parseSha256SumsText(sums, "FlowBench-Android-v1.0.4.apk"))
        assertEquals(h2, parseSha256SumsText(sums, "FlowBench-Android-v1.0.5.apk"))
        assertEquals("", parseSha256SumsText(sums, "missing.apk"))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
