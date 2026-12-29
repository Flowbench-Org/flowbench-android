package com.flowbench.companion

import com.flowbench.companion.plugins.MAX_PLUGIN_ICON_BYTES
import com.flowbench.companion.plugins.PluginException
import com.flowbench.companion.plugins.PluginIconSpec
import com.flowbench.companion.plugins.PluginManager
import com.flowbench.companion.plugins.PluginPermission
import com.flowbench.companion.plugins.PluginType
import com.flowbench.companion.plugins.isValidPluginId
import com.flowbench.companion.plugins.normalizeSafeRelativePath
import com.flowbench.companion.plugins.parsePluginIconSpec
import com.flowbench.companion.ui.i18n.AppStrings
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PluginManagerTest {
    private lateinit var tempDir: File
    private lateinit var manager: PluginManager

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("flowbench-plugin-manager-test").toFile()
        manager = PluginManager(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun idAndPathValidation_blocksTraversalAndInvalidNames() {
        assertTrue(isValidPluginId("hello_plugin"))
        assertTrue(isValidPluginId("zh-tw.v1"))
        assertFalse(isValidPluginId("_internal"))
        assertFalse(isValidPluginId("../escape"))
        assertFalse(isValidPluginId("bad/slash"))
        assertFalse(isValidPluginId(""))

        assertEquals("assets/app.js", normalizeSafeRelativePath("assets/app.js"))
        assertEquals("index.html", normalizeSafeRelativePath("index.html"))
        assertNull(normalizeSafeRelativePath("../secret.json"))
        assertNull(normalizeSafeRelativePath("a/../../b"))
        assertNull(normalizeSafeRelativePath("/etc/passwd"))
        assertNull(normalizeSafeRelativePath("C:\\windows\\win.ini"))
    }

    @Test
    fun importSingleHtmlPlugin_parsesManifestAndIsolatesStorage() {
        val html = """
            <!doctype html>
            <html>
            <head>
              <script type="application/json" id="flowbench-manifest">
              {
                "api_version": 1,
                "id": "demo_html",
                "name": ["演示插件", "Demo Plugin"],
                "version": "1.2.0",
                "author": "Alice",
                "permissions": ["storage", "status", "toast"]
              }
              </script>
            </head>
            <body><h1>Hello</h1></body>
            </html>
        """.trimIndent()

        val installed = manager.importFromBytes("ignored_name.html", html.toByteArray(Charsets.UTF_8))
        assertEquals("demo_html", installed.id)
        assertEquals(PluginType.PAGE, installed.type)
        assertEquals("演示插件", installed.manifest.displayName(true))
        assertEquals("Demo Plugin", installed.manifest.displayName(false))
        assertEquals(setOf(PluginPermission.STORAGE, PluginPermission.STATUS, PluginPermission.TOAST), installed.manifest.parsedPermissions)
        assertTrue(installed.enabled)
        assertTrue(installed.isReady)
        assertNotNull(manager.resolvePluginAsset("demo_html", "index.html"))
        assertNull(manager.resolvePluginAsset("demo_html", "../_registry.json"))

        // Isolated key-value storage CRUD
        manager.setStorageValue("demo_html", "counter", JsonPrimitive(42))
        manager.setStorageValue("demo_html", "note", JsonPrimitive("hello"))
        assertEquals(JsonPrimitive(42), manager.getStorageValue("demo_html", "counter"))
        assertEquals(listOf("counter", "note"), manager.listStorageKeys("demo_html"))

        manager.removeStorageValue("demo_html", "counter")
        assertEquals(JsonNull, manager.getStorageValue("demo_html", "counter"))

        // Disable & remove cleans files and storage
        assertTrue(manager.setEnabled("demo_html", false))
        assertFalse(manager.getPlugin("demo_html")!!.enabled)
        assertTrue(manager.remove("demo_html"))
        assertNull(manager.getPlugin("demo_html"))
        assertEquals(JsonNull, manager.getStorageValue("demo_html", "note"))
    }

    @Test
    fun importSingleJsonI18nPlugin_translatesAppStringsAndExclusivelyEnables() {
        val packA = """
            {
              "api_version": 1,
              "id": "ja_pack",
              "type": "i18n",
              "name": {"zh": "日语包", "en": "Japanese Pack"},
              "version": "1.0.0",
              "locale": "ja",
              "language_name": "日本語",
              "fallback_lang": "en",
              "strings": {
                "概览": "概要",
                "插件": "プラグイン"
              }
            }
        """.trimIndent()
        val packB = """
            {
              "api_version": 1,
              "id": "tw_pack",
              "type": "i18n",
              "name": "繁體中文",
              "version": "1.0.0",
              "locale": "zh-TW",
              "fallback_lang": "zh",
              "strings": {
                "概览": "概覽"
              },
              "replacements": [
                ["服务器", "伺服器"],
                ["电脑", "電腦"]
              ]
            }
        """.trimIndent()

        manager.importFromBytes("ja_pack.json", packA.toByteArray(Charsets.UTF_8))
        assertEquals("ja_pack", manager.activeI18nPlugin()?.id)

        val jaStrings = AppStrings(isZh = true, i18nPack = manager.activeI18nPlugin()!!.i18nData)
        assertEquals("概要", jaStrings.l("概览", "Overview"))
        assertEquals("プラグイン", jaStrings.l("插件", "Plugins"))
        assertEquals("Tasks", jaStrings.l("任务", "Tasks")) // fallback_lang = "en"

        // Installing a second i18n pack automatically disables the first so only one is active
        manager.importFromBytes("tw_pack.json", packB.toByteArray(Charsets.UTF_8))
        assertEquals("tw_pack", manager.activeI18nPlugin()?.id)
        assertFalse(manager.getPlugin("ja_pack")!!.enabled)

        val twStrings = AppStrings(isZh = true, i18nPack = manager.activeI18nPlugin()!!.i18nData)
        assertEquals("概覽", twStrings.l("概览", "Overview"))
        assertEquals("已連接 3 台伺服器與 1 台電腦", twStrings.l("已連接 3 台服务器与 1 台电脑", "Connected").replace("与", "與"))
        assertEquals("伺服器狀態", twStrings.l("服务器狀態", "Server Status"))
    }

    @Test
    fun importZipPlugin_unwrapsSingleWrapperDirAndRejectsZipSlip() {
        val validZip = buildZipBytes(
            mapOf(
                "my_pkg/manifest.json" to """
                    {
                      "api_version": 1,
                      "id": "zip_tool",
                      "type": "page",
                      "name": {"zh": "压缩包插件", "en": "Zip Plugin"},
                      "version": "2.0.0",
                      "entry": "ui/main.html",
                      "permissions": ["storage"]
                    }
                """.trimIndent().toByteArray(),
                "my_pkg/ui/main.html" to "<html><body><script src='../app.js'></script></body></html>".toByteArray(),
                "my_pkg/app.js" to "console.log('ok');".toByteArray(),
            )
        )

        val installed = manager.importFromBytes("zip_tool.fbplugin", validZip)
        assertEquals("zip_tool", installed.id)
        assertTrue(installed.isReady)
        assertNotNull(manager.resolvePluginAsset("zip_tool", "ui/main.html"))
        assertNotNull(manager.resolvePluginAsset("zip_tool", "app.js"))

        // Zip-Slip attack must be rejected cleanly
        val evilZip = buildZipBytes(
            mapOf(
                "manifest.json" to """{"id":"evil","type":"page","entry":"index.html"}""".toByteArray(),
                "../escaped.txt" to "pwned".toByteArray(),
            )
        )
        try {
            manager.importFromBytes("evil.zip", evilZip)
            fail("Expected PluginException for zip-slip archive")
        } catch (exc: PluginException) {
            assertTrue(exc.message.orEmpty().contains("Unsafe file path", ignoreCase = true))
        }
        assertFalse(File(tempDir, "escaped.txt").exists())
    }

    @Test
    fun parsePluginIconSpec_supportsPresetsEmojiDataUriAndLocalPathsSafely() {
        assertEquals(PluginIconSpec.Preset("code"), parsePluginIconSpec("Code"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("   "))
        assertEquals(PluginIconSpec.Emoji("🚀"), parsePluginIconSpec("🚀"))
        assertEquals(PluginIconSpec.Emoji("🇰🇷"), parsePluginIconSpec("🇰🇷"))

        val sampleBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val b64 = Base64.getEncoder().encodeToString(sampleBytes)
        val parsedInline = parsePluginIconSpec("data:image/png;base64,$b64")
        assertTrue(parsedInline is PluginIconSpec.InlineImage)
        assertTrue((parsedInline as PluginIconSpec.InlineImage).bytes.contentEquals(sampleBytes))

        assertEquals(PluginIconSpec.LocalFile("assets/icon.png"), parsePluginIconSpec("assets/icon.png"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("assets/icon.png", allowLocalFile = false))

        // Unsafe / disallowed formats must cleanly fall back to Preset("")
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("https://evil.example/icon.png"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("http://127.0.0.1/icon.png"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("file:///etc/passwd"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("data:image/png;base64,!!!not-base64!!!"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("../escape.png"))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("/absolute/icon.png"))

        val oversizedB64 = Base64.getEncoder().encodeToString(ByteArray(MAX_PLUGIN_ICON_BYTES + 16))
        assertEquals(PluginIconSpec.Preset(""), parsePluginIconSpec("data:image/png;base64,$oversizedB64"))
    }

    @Test
    fun importZipPlugin_resolvesPackagedCustomIconAndRejectsOversizedIcon() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val zipWithIcon = buildZipBytes(
            mapOf(
                "manifest.json" to """
                    {
                      "api_version": 1,
                      "id": "custom_icon_pkg",
                      "type": "page",
                      "name": "Custom Icon",
                      "version": "1.0.0",
                      "entry": "index.html",
                      "icon": "assets/icon.png"
                    }
                """.trimIndent().toByteArray(),
                "index.html" to "<html><body>ok</body></html>".toByteArray(),
                "assets/icon.png" to fakePng,
            )
        )

        val installed = manager.importFromBytes("custom_icon.fbplugin", zipWithIcon)
        assertTrue(installed.isReady)
        assertNotNull(installed.iconFile)
        assertEquals("icon.png", installed.iconFile!!.name)
        assertTrue(installed.iconFile!!.readBytes().contentEquals(fakePng))

        val zipOversizedIcon = buildZipBytes(
            mapOf(
                "manifest.json" to """
                    {
                      "api_version": 1,
                      "id": "oversized_icon_pkg",
                      "type": "page",
                      "name": "Oversized Icon",
                      "version": "1.0.0",
                      "entry": "index.html",
                      "icon": "big.png"
                    }
                """.trimIndent().toByteArray(),
                "index.html" to "<html><body>ok</body></html>".toByteArray(),
                "big.png" to ByteArray(MAX_PLUGIN_ICON_BYTES + 64),
            )
        )
        val oversizedInstalled = manager.importFromBytes("oversized.fbplugin", zipOversizedIcon)
        assertTrue(oversizedInstalled.isReady)
        assertNull(oversizedInstalled.iconFile)
    }

    private fun buildZipBytes(files: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, data) in files) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
