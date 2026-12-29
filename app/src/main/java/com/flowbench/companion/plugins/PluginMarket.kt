package com.flowbench.companion.plugins

import android.content.Context
import com.flowbench.companion.data.CompanionJson
import com.flowbench.companion.data.GITHUB_REPO
import com.flowbench.companion.data.GITEE_REPO
import com.flowbench.companion.data.GITEE_REPO_URL
import com.flowbench.companion.data.isNewerVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit

const val PLUGIN_MARKET_BRANCH = "main"
const val PLUGIN_MARKET_API_URL =
    "https://api.github.com/repos/$GITHUB_REPO/contents/marketplace/plugins-index.json?ref=$PLUGIN_MARKET_BRANCH"
const val PLUGIN_MARKET_RAW_URL =
    "https://raw.githubusercontent.com/$GITHUB_REPO/$PLUGIN_MARKET_BRANCH/marketplace/plugins-index.json"
const val PLUGIN_MARKET_CDN_BASE =
    "https://cdn.jsdelivr.net/gh/$GITHUB_REPO@$PLUGIN_MARKET_BRANCH/marketplace/"
const val PLUGIN_MARKET_RAW_BASE =
    "https://raw.githubusercontent.com/$GITHUB_REPO/$PLUGIN_MARKET_BRANCH/marketplace/"

const val GITEE_PLUGIN_MARKET_RAW_URL =
    "$GITEE_REPO_URL/raw/$PLUGIN_MARKET_BRANCH/marketplace/plugins-index.json"
const val GITEE_PLUGIN_MARKET_API_URL =
    "https://gitee.com/api/v5/repos/$GITEE_REPO/contents/marketplace/plugins-index.json?ref=$PLUGIN_MARKET_BRANCH"
const val GITEE_PLUGIN_MARKET_RAW_BASE =
    "$GITEE_REPO_URL/raw/$PLUGIN_MARKET_BRANCH/marketplace/"

const val STARTER_ASSETS_DIR = "starter_plugins"

class PluginVerificationException(message: String) : IOException(message)

@Serializable
private data class GitHubContentFileDto(
    val content: String = "",
    val encoding: String = "",
)

fun computeBytesSha256(bytes: ByteArray): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(bytes)
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun isAllowedPluginDownloadUrl(url: String, allowHttpForTests: Boolean = false): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (allowHttpForTests && (parsed.host == "127.0.0.1" || parsed.host == "localhost")) {
        return true
    }
    return parsed.isHttps
}

fun mergeMarketAndStarterPlugins(
    remote: List<MarketPluginEntry>,
    starters: List<MarketPluginEntry>,
): List<MarketPluginEntry> {
    val byId = linkedMapOf<String, MarketPluginEntry>()
    for (item in starters) {
        if (isValidPluginId(item.id)) {
            byId[item.id] = item
        }
    }
    for (item in remote) {
        if (!isValidPluginId(item.id)) continue
        val existing = byId[item.id]
        byId[item.id] = if (existing != null) {
            when {
                isNewerVersion(item.version, existing.version) -> item
                isNewerVersion(existing.version, item.version) -> existing
                item.sha256.equals(existing.sha256, ignoreCase = true) -> item.copy(
                    bundledAssetPath = existing.bundledAssetPath,
                )
                existing.date > item.date -> existing
                else -> item.copy(bundledAssetPath = "")
            }
        } else {
            item
        }
    }
    return byId.values.toList()
}

data class MarketFetchResult(
    val index: MarketIndexDto,
    val fromCache: Boolean,
    val remoteError: String? = null,
)

class PluginMarketClient(
    private val indexSources: List<Pair<String, String>> = listOf(
        PLUGIN_MARKET_API_URL to "api",
        PLUGIN_MARKET_RAW_URL to "raw",
    ),
    private val giteeIndexSources: List<Pair<String, String>> = listOf(
        GITEE_PLUGIN_MARKET_RAW_URL to "raw",
        GITEE_PLUGIN_MARKET_API_URL to "gitee_api",
    ),
    private val cdnBaseUrl: String = PLUGIN_MARKET_CDN_BASE,
    private val rawBaseUrl: String = PLUGIN_MARKET_RAW_BASE,
    private val giteeRawBaseUrl: String = GITEE_PLUGIN_MARKET_RAW_BASE,
    private val userAgent: String = "FlowBench-Android",
    private val allowHttpForTests: Boolean = false,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    fun activeIndexSources(useChinaMirror: Boolean = false): List<Pair<String, String>> {
        return if (useChinaMirror) giteeIndexSources + indexSources else indexSources
    }

    suspend fun fetchIndex(
        cacheFile: File? = null,
        useChinaMirror: Boolean = false,
    ): MarketFetchResult = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for ((url, kind) in activeIndexSources(useChinaMirror)) {
            try {
                val parsed = fetchIndexFromSource(url, kind)
                if (cacheFile != null) {
                    try {
                        cacheFile.parentFile?.mkdirs()
                        cacheFile.writeText(CompanionJson.encodeToString(parsed), Charsets.UTF_8)
                    } catch (_: Exception) {
                        // Best-effort cache write
                    }
                }
                return@withContext MarketFetchResult(index = parsed, fromCache = false)
            } catch (exc: CancellationException) {
                throw exc
            } catch (exc: Exception) {
                lastError = exc
            }
        }

        if (cacheFile != null && cacheFile.isFile) {
            try {
                val cached = CompanionJson.decodeFromString<MarketIndexDto>(cacheFile.readText(Charsets.UTF_8))
                return@withContext MarketFetchResult(
                    index = cached,
                    fromCache = true,
                    remoteError = lastError?.message,
                )
            } catch (_: Exception) {
                // Corrupt cache ignored
            }
        }

        MarketFetchResult(
            index = MarketIndexDto(),
            fromCache = true,
            remoteError = lastError?.message ?: "Failed to fetch plugin index",
        )
    }

    private fun fetchIndexFromSource(url: String, kind: String): MarketIndexDto {
        val targetUrl = if (kind == "raw") {
            val sep = if ('?' in url) "&" else "?"
            "${url}${sep}cachebust=${System.nanoTime()}"
        } else {
            url
        }
        val req = Request.Builder()
            .url(targetUrl)
            .header("Accept", if (kind == "api") "application/vnd.github+json" else "application/json")
            .header("User-Agent", userAgent)
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}")
            }
            val jsonText = if (kind == "api" || kind == "gitee_api") {
                val dto = CompanionJson.decodeFromString<GitHubContentFileDto>(raw)
                if (!dto.encoding.equals("base64", ignoreCase = true) || dto.content.isBlank()) {
                    throw IOException("Unexpected Contents API response")
                }
                val decoded = Base64.getMimeDecoder().decode(dto.content)
                decoded.toString(Charsets.UTF_8)
            } else {
                raw
            }
            val parsed = CompanionJson.decodeFromString<MarketIndexDto>(jsonText)
            val validEntries = parsed.plugins.filter { isValidPluginId(it.id) }
            return parsed.copy(plugins = validEntries)
        }
    }

    fun candidateDownloadUrls(entry: MarketPluginEntry, useChinaMirror: Boolean = false): List<String> {
        val explicitUrl = entry.url.trim()
        if (explicitUrl.isNotEmpty()) {
            return if (isAllowedPluginDownloadUrl(explicitUrl, allowHttpForTests)) {
                listOf(explicitUrl)
            } else {
                emptyList()
            }
        }
        val safeFile = normalizeSafeRelativePath(entry.file) ?: return emptyList()
        val bases = if (useChinaMirror) {
            listOf(giteeRawBaseUrl, cdnBaseUrl, rawBaseUrl)
        } else {
            listOf(cdnBaseUrl, rawBaseUrl)
        }
        return bases
            .map { it.trimEnd('/') + "/" + safeFile }
            .distinct()
            .filter { isAllowedPluginDownloadUrl(it, allowHttpForTests) }
    }

    suspend fun downloadVerifiedPluginBytes(
        entry: MarketPluginEntry,
        useChinaMirror: Boolean = false,
    ): Pair<String, ByteArray> =
        withContext(Dispatchers.IO) {
            if (!isValidPluginId(entry.id)) {
                throw PluginVerificationException("Invalid plugin ID: ${entry.id}")
            }
            val expectedHash = entry.sha256.trim().lowercase()
            if (!isValidSha256Hex(expectedHash)) {
                throw PluginVerificationException("Plugin entry '${entry.id}' is missing a valid SHA-256 checksum")
            }

            val urls = candidateDownloadUrls(entry, useChinaMirror)
            if (urls.isEmpty()) {
                throw PluginVerificationException("No trusted download URL available for '${entry.id}'")
            }

            val fileName = entry.file.trim().ifBlank {
                entry.url.substringBefore('?').substringAfterLast('/').ifBlank { "${entry.id}.zip" }
            }

            var verificationError: PluginVerificationException? = null
            var lastError: Exception? = null
            for (url in urls) {
                try {
                    val bytes = downloadBoundedBytes(url)
                    val actualHash = computeBytesSha256(bytes)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        throw PluginVerificationException("SHA-256 checksum mismatch for '${entry.id}'")
                    }
                    return@withContext fileName to bytes
                } catch (exc: CancellationException) {
                    throw exc
                } catch (exc: PluginVerificationException) {
                    verificationError = exc
                } catch (exc: Exception) {
                    lastError = exc
                }
            }
            throw verificationError ?: lastError ?: IOException("Failed to download plugin '${entry.id}'")
        }

    private fun downloadBoundedBytes(url: String): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Download HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IOException("Empty response body")
            val contentLength = body.contentLength()
            if (contentLength > MAX_PLUGIN_PACKAGE_BYTES) {
                throw PluginVerificationException("Plugin file exceeds maximum allowed size")
            }
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PLUGIN_PACKAGE_BYTES) {
                        throw PluginVerificationException("Plugin file exceeds maximum allowed size")
                    }
                    out.write(buf, 0, read)
                }
            }
            return out.toByteArray()
        }
    }
}

object StarterPluginCatalog {
    fun loadBundledEntries(context: Context): List<MarketPluginEntry> {
        return try {
            val raw = context.assets.open("$STARTER_ASSETS_DIR/plugins-index.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val index = CompanionJson.decodeFromString<MarketIndexDto>(raw)
            index.plugins.filter { isValidPluginId(it.id) && it.file.isNotBlank() }.map { item ->
                item.copy(bundledAssetPath = "$STARTER_ASSETS_DIR/${item.file}")
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun readBundledBytes(context: Context, entry: MarketPluginEntry): Pair<String, ByteArray> {
        val assetPath = entry.bundledAssetPath.trim()
        if (assetPath.isEmpty()) {
            throw PluginException("Bundled asset path is missing for '${entry.id}'")
        }
        val bytes = context.assets.open(assetPath).use { it.readBytes() }
        val expectedHash = entry.sha256.trim()
        if (expectedHash.isNotEmpty() && isValidSha256Hex(expectedHash)) {
            val actual = computeBytesSha256(bytes)
            if (!actual.equals(expectedHash, ignoreCase = true)) {
                throw PluginVerificationException("Bundled plugin checksum mismatch for '${entry.id}'")
            }
        }
        val fileName = entry.file.ifBlank { assetPath.substringAfterLast('/') }
        return fileName to bytes
    }
}
