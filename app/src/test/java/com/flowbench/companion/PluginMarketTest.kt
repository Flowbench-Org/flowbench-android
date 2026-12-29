package com.flowbench.companion

import com.flowbench.companion.data.CompanionJson
import com.flowbench.companion.plugins.GITEE_PLUGIN_MARKET_API_URL
import com.flowbench.companion.plugins.GITEE_PLUGIN_MARKET_RAW_BASE
import com.flowbench.companion.plugins.GITEE_PLUGIN_MARKET_RAW_URL
import com.flowbench.companion.plugins.MarketIndexDto
import com.flowbench.companion.plugins.MarketPluginEntry
import com.flowbench.companion.plugins.PluginIconSpec
import com.flowbench.companion.plugins.PluginManager
import com.flowbench.companion.plugins.PluginMarketClient
import com.flowbench.companion.plugins.PluginVerificationException
import com.flowbench.companion.plugins.computeBytesSha256
import com.flowbench.companion.plugins.isAllowedPluginDownloadUrl
import com.flowbench.companion.plugins.mergeMarketAndStarterPlugins
import com.flowbench.companion.plugins.parsePluginIconSpec
import com.flowbench.companion.ui.i18n.AppStrings
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64

class PluginMarketTest {
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("flowbench-market-test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun fetchIndexAndDownload_verifiesSha256AndCachesForOfflineUse() = runTest {
        val pluginPayload = """
            <!doctype html>
            <html><head>
            <script type="application/json" id="flowbench-manifest">
            {"id":"remote_demo","name":"Remote Demo","version":"1.1.0","permissions":["toast"]}
            </script></head><body>Hi</body></html>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val goodHash = computeBytesSha256(pluginPayload)

        val indexJson = """
            {
              "api": 1,
              "updated": "2026-12-21",
              "plugins": [
                {
                  "id": "remote_demo",
                  "type": "page",
                  "name": ["远程示例", "Remote Demo"],
                  "version": "1.1.0",
                  "author": "FlowBench",
                  "file": "remote_demo.html",
                  "sha256": "$goodHash"
                }
              ]
            }
        """.trimIndent()
        val b64 = Base64.getEncoder().encodeToString(indexJson.toByteArray(Charsets.UTF_8))

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/index" -> MockResponse().setBody("""{"encoding":"base64","content":"$b64"}""")
                    "/cdn/remote_demo.html" -> MockResponse().setBody(pluginPayload.toString(Charsets.UTF_8))
                    "/cdn/tampered.html" -> MockResponse().setBody("TAMPERED CONTENT")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val market = PluginMarketClient(
            indexSources = listOf(server.url("/api/index").toString() to "api"),
            cdnBaseUrl = server.url("/cdn/").toString(),
            rawBaseUrl = server.url("/raw/").toString(),
            allowHttpForTests = true,
        )
        val cacheFile = File(tempDir, "market_cache.json")

        val fetched = market.fetchIndex(cacheFile)
        assertFalse(fetched.fromCache)
        assertEquals(1, fetched.index.plugins.size)
        val entry = fetched.index.plugins.first()
        assertEquals("remote_demo", entry.id)

        val (fileName, bytes) = market.downloadVerifiedPluginBytes(entry)
        assertEquals("remote_demo.html", fileName)
        assertEquals(goodHash, computeBytesSha256(bytes))

        // Tampered file must fail SHA-256 verification
        val tamperedEntry = entry.copy(file = "tampered.html")
        try {
            market.downloadVerifiedPluginBytes(tamperedEntry)
            fail("Expected PluginVerificationException on SHA-256 mismatch")
        } catch (exc: PluginVerificationException) {
            assertTrue(exc.message.orEmpty().contains("SHA-256", ignoreCase = true))
        }

        // Offline fallback reads cached index cleanly
        server.shutdown()
        val offlineRes = market.fetchIndex(cacheFile)
        assertTrue(offlineRes.fromCache)
        assertEquals(1, offlineRes.index.plugins.size)
        assertEquals("remote_demo", offlineRes.index.plugins.first().id)
    }

    @Test
    fun mergeMarketAndStarterPlugins_prefersNewerRemoteVersionAndPreservesOfflineBundledFallback() {
        val starter = MarketPluginEntry(
            id = "quick_notes",
            version = "1.0.0",
            file = "quick_notes.html",
            bundledAssetPath = "starter_plugins/quick_notes.html",
        )
        val sameRemote = MarketPluginEntry(
            id = "quick_notes",
            version = "1.0.0",
            file = "quick_notes.html",
        )
        val newerRemote = MarketPluginEntry(
            id = "quick_notes",
            version = "1.2.0",
            file = "quick_notes.html",
        )

        val mergedSame = mergeMarketAndStarterPlugins(listOf(sameRemote), listOf(starter))
        assertEquals("starter_plugins/quick_notes.html", mergedSame.first().bundledAssetPath)

        val mergedNewer = mergeMarketAndStarterPlugins(listOf(newerRemote), listOf(starter))
        assertEquals("1.2.0", mergedNewer.first().version)
        assertEquals("", mergedNewer.first().bundledAssetPath)

        // Same version but mismatched SHA-256 must never pair remote checksum with local bundled asset
        val newerDateStarter = starter.copy(
            version = "1.1.0",
            date = "2026-12-29",
            icon = "data:image/png;base64,AAAA",
            sha256 = "a".repeat(64),
        )
        val staleRemoteSameVer = sameRemote.copy(
            version = "1.1.0",
            date = "2026-12-26",
            icon = "language",
            sha256 = "b".repeat(64),
        )
        val preferNewerStarter = mergeMarketAndStarterPlugins(listOf(staleRemoteSameVer), listOf(newerDateStarter))
        assertEquals("a".repeat(64), preferNewerStarter.first().sha256)
        assertEquals("starter_plugins/quick_notes.html", preferNewerStarter.first().bundledAssetPath)

        val newerRemoteSameVer = staleRemoteSameVer.copy(date = "2026-12-30")
        val downloadRemoteOnMismatch = mergeMarketAndStarterPlugins(listOf(newerRemoteSameVer), listOf(newerDateStarter))
        assertEquals("b".repeat(64), downloadRemoteOnMismatch.first().sha256)
        assertEquals("", downloadRemoteOnMismatch.first().bundledAssetPath)

        assertTrue(isAllowedPluginDownloadUrl("https://cdn.jsdelivr.net/gh/Flowbench-Org/flowbench-android@main/marketplace/a.html"))
        assertFalse(isAllowedPluginDownloadUrl("http://example.com/a.html"))
    }

    @Test
    fun repositoryMarketplaceIndex_matchesExactFileChecksumsAndBundledAssets() {
        // Gradle executes unit tests with working directory at <repo>/app
        val repoRoot = listOf(File(".."), File(".")).firstOrNull {
            File(it, "marketplace/plugins-index.json").isFile
        }
        assertTrue("marketplace/plugins-index.json should exist in repository", repoRoot != null)
        val marketDir = File(repoRoot!!, "marketplace")
        val assetsDir = File(repoRoot, "app/src/main/assets/starter_plugins")

        val indexFile = File(marketDir, "plugins-index.json")
        val index = CompanionJson.decodeFromString<MarketIndexDto>(indexFile.readText(Charsets.UTF_8))
        assertTrue("plugins-index.json must list starter plugins", index.plugins.size >= 6)

        val pluginMgr = PluginManager(File(tempDir, "import_check"))
        for (entry in index.plugins) {
            val file = File(marketDir, entry.file)
            assertTrue("Missing marketplace file: ${entry.file}", file.isFile)
            val bytes = file.readBytes()
            val actualHash = computeBytesSha256(bytes)
            assertEquals("SHA-256 mismatch for marketplace/${entry.file}", entry.sha256.lowercase(), actualHash)

            val bundled = File(assetsDir, entry.file)
            assertTrue("Missing bundled starter asset: ${entry.file}", bundled.isFile)
            assertEquals("Bundled asset differs from marketplace/${entry.file}", actualHash, computeBytesSha256(bundled.readBytes()))

            val installed = pluginMgr.importFromBytes(entry.file, bytes, source = "market")
            assertTrue("Starter plugin ${entry.id} failed to load: ${installed.error}", installed.isReady)
        }

        // Verify Japanese & Russian language packs translate both static and dynamic strings
        val jaPack = pluginMgr.getPlugin("japanese")!!.i18nData!!
        val jaStrings = AppStrings(isZh = true, i18nPack = jaPack)
        assertEquals("概要", jaStrings.l("概览", "Overview"))
        assertEquals("プラグイン", jaStrings.l("插件", "Plugins"))
        assertEquals("インストール済み (6)", jaStrings.l("已安装 (6)", "Installed (6)"))

        val ruPack = pluginMgr.getPlugin("russian")!!.i18nData!!
        val ruStrings = AppStrings(isZh = true, i18nPack = ruPack)
        assertEquals("Обзор", ruStrings.l("概览", "Overview"))
        assertEquals("Серверы", ruStrings.l("服务器", "Servers"))
        assertEquals("Сервер", ruStrings.l("服务器", "Server"))
        assertEquals("Установлено (6)", ruStrings.l("已安装 (6)", "Installed (6)"))

        val koPack = pluginMgr.getPlugin("korean")!!.i18nData!!
        val koStrings = AppStrings(isZh = true, i18nPack = koPack)
        assertEquals("개요", koStrings.l("概览", "Overview"))
        assertEquals("플러그인", koStrings.l("插件", "Plugins"))
        assertEquals("앱 아이콘", koStrings.l("应用图标", "App icon"))
        assertEquals("설치됨 (7)", koStrings.l("已安装 (7)", "Installed (7)"))

        // Verify all 4 official language packs carry valid inline PNG flag icons
        for (langId in listOf("zh_tw", "japanese", "russian", "korean")) {
            val marketEntry = index.plugins.first { it.id == langId }
            val marketIcon = parsePluginIconSpec(marketEntry.icon, allowLocalFile = false)
            assertTrue("Expected inline PNG icon in plugins-index for $langId", marketIcon is PluginIconSpec.InlineImage)
            val marketBytes = (marketIcon as PluginIconSpec.InlineImage).bytes
            assertTrue("Expected PNG magic header for $langId", marketBytes.size > 8 && marketBytes[0] == 0x89.toByte() && marketBytes[1] == 0x50.toByte())

            val installedIcon = parsePluginIconSpec(pluginMgr.getPlugin(langId)!!.manifest.icon)
            assertEquals("Manifest icon should match marketplace index icon for $langId", marketIcon, installedIcon)
        }
    }

    @Test
    fun chinaMirror_prefersGiteeIndexAndDownloadUrlsWithFallback() = runTest {
        val defaultMarket = PluginMarketClient()
        val mirrorSources = defaultMarket.activeIndexSources(useChinaMirror = true)
        assertEquals(GITEE_PLUGIN_MARKET_RAW_URL to "raw", mirrorSources[0])
        assertEquals(GITEE_PLUGIN_MARKET_API_URL to "gitee_api", mirrorSources[1])

        val sample = MarketPluginEntry(id = "demo", file = "demo.html")
        val mirrorUrls = defaultMarket.candidateDownloadUrls(sample, useChinaMirror = true)
        assertEquals("${GITEE_PLUGIN_MARKET_RAW_BASE}demo.html", mirrorUrls.first())
        assertEquals(3, mirrorUrls.size)

        val payload = "<!doctype html><html><body>OK</body></html>".toByteArray(Charsets.UTF_8)
        val goodHash = computeBytesSha256(payload)
        val indexJson = """
            {
              "api": 1,
              "updated": "2026-12-26",
              "plugins": [
                {
                  "id": "gitee_demo",
                  "type": "page",
                  "name": ["镜像插件", "Mirror Plugin"],
                  "version": "1.0.0",
                  "file": "gitee_demo.html",
                  "sha256": "$goodHash"
                }
              ]
            }
        """.trimIndent()
        val hits = mutableListOf<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                hits.add(path)
                return when (path) {
                    "/gitee/index.json" -> MockResponse().setBody(indexJson)
                    "/gitee/raw/gitee_demo.html" -> MockResponse().setBody(payload.toString(Charsets.UTF_8))
                    "/gitee/raw/stale.html" -> MockResponse().setBody("STALE")
                    "/cdn/stale.html" -> MockResponse().setBody(payload.toString(Charsets.UTF_8))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val market = PluginMarketClient(
            indexSources = listOf(server.url("/github/index.json").toString() to "raw"),
            giteeIndexSources = listOf(server.url("/gitee/index.json").toString() to "raw"),
            cdnBaseUrl = server.url("/cdn/").toString(),
            rawBaseUrl = server.url("/raw/").toString(),
            giteeRawBaseUrl = server.url("/gitee/raw/").toString(),
            allowHttpForTests = true,
        )

        val fetched = market.fetchIndex(useChinaMirror = true)
        assertFalse(fetched.fromCache)
        assertEquals("gitee_demo", fetched.index.plugins.first().id)
        assertEquals(listOf("/gitee/index.json"), hits)

        val (_, bytes) = market.downloadVerifiedPluginBytes(fetched.index.plugins.first(), useChinaMirror = true)
        assertEquals(goodHash, computeBytesSha256(bytes))
        assertEquals("/gitee/raw/gitee_demo.html", hits.last())

        // Stale mirror file falls back to CDN when SHA-256 mismatches.
        val staleEntry = fetched.index.plugins.first().copy(file = "stale.html")
        val (_, fallbackBytes) = market.downloadVerifiedPluginBytes(staleEntry, useChinaMirror = true)
        assertEquals(goodHash, computeBytesSha256(fallbackBytes))
        assertTrue("/gitee/raw/stale.html" in hits)
        assertTrue("/cdn/stale.html" in hits)
    }
}
