package com.flowbench.companion.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

const val GITHUB_REPO = "Flowbench-Org/flowbench-android"
const val GITHUB_RELEASES_URL = "https://github.com/$GITHUB_REPO/releases"
const val GITHUB_LATEST_PAGE_URL = "https://github.com/$GITHUB_REPO/releases/latest"
const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

const val GITEE_REPO = "flowbench-org/flowbench-android"
const val GITEE_REPO_URL = "https://gitee.com/$GITEE_REPO"
const val GITEE_RELEASES_URL = "$GITEE_REPO_URL/releases"
const val GITEE_LATEST_PAGE_URL = "$GITEE_RELEASES_URL/latest"
const val GITEE_LATEST_API_URL = "https://gitee.com/api/v5/repos/$GITEE_REPO/releases/latest"

private val APK_FILENAME_REGEX = Regex("^FlowBench-Android-[0-9A-Za-z._-]+\\.apk$", RegexOption.IGNORE_CASE)
private val TAG_PATH_REGEX = Regex("^/[^/]+/[^/]+/releases/tag/([^/?#]+)$")
private val CACHED_APK_REGEX = Regex("^FlowBench-Android-(.+?)\\.apk(?:\\.[0-9a-f]{8})?(\\.part)?$", RegexOption.IGNORE_CASE)
private val SHA256SUMS_FILENAME_REGEX = Regex("^SHA256SUMS[0-9A-Za-z._-]*\\.txt$", RegexOption.IGNORE_CASE)
private val SHA256SUMS_LINE_REGEX = Regex("^\\s*([0-9a-fA-F]{64})\\s+\\*?(\\S+)\\s*$")
private val TRUSTED_DOWNLOAD_HOSTS = setOf(
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    val digest: String? = null,
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GiteeWebAttachFileDto(
    val name: String = "",
    @SerialName("cli_download_url") val cliDownloadUrl: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    val size: Long = 0L,
)

@Serializable
private data class GiteeWebTagDto(
    val name: String = "",
)

@Serializable
private data class GiteeWebReleaseDetailDto(
    val title: String = "",
    val path: String = "",
    val description: String = "",
    @SerialName("is_prerelease") val isPrerelease: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("attach_files") val attachFiles: List<GiteeWebAttachFileDto> = emptyList(),
)

@Serializable
private data class GiteeWebReleaseWrapperDto(
    val tag: GiteeWebTagDto = GiteeWebTagDto(),
    val release: GiteeWebReleaseDetailDto = GiteeWebReleaseDetailDto(),
)

@Serializable
private data class GiteeWebLatestResponseDto(
    val release: GiteeWebReleaseWrapperDto? = null,
)

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val asset: ReleaseAsset?,
    val fromChinaMirror: Boolean = false,
)

data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
}

class UpdateVerificationException(message: String) : IOException(message)

class NoPublishedReleaseException(message: String) : IOException(message)

class UpdateRateLimitException(message: String) : IOException(message)

fun normalizeVersion(raw: String): String = raw.trim().trimStart('v', 'V')

fun parseVersionParts(raw: String): List<Int> {
    val core = normalizeVersion(raw).substringBefore('-').substringBefore('+')
    val parsed = core.split('.').map { seg ->
        val digits = seg.takeWhile { it.isDigit() }
        digits.toIntOrNull() ?: 0
    }.toMutableList()
    while (parsed.size < 3) {
        parsed.add(0)
    }
    return parsed
}

fun isNewerVersion(latest: String, current: String): Boolean {
    val latestNorm = normalizeVersion(latest)
    val currentNorm = normalizeVersion(current)
    if (latestNorm.isEmpty()) return false
    val latestParts = parseVersionParts(latestNorm)
    val currentParts = parseVersionParts(currentNorm)
    val maxLen = maxOf(latestParts.size, currentParts.size)
    for (i in 0 until maxLen) {
        val l = latestParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (l != c) return l > c
    }
    val latestIsPre = latestNorm.contains('-')
    val currentIsPre = currentNorm.contains('-')
    return currentIsPre && !latestIsPre
}

fun isTrustedDownloadUrl(
    url: String,
    allowHttpForTests: Boolean = false,
    allowGitee: Boolean = false,
): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (allowHttpForTests && (parsed.host == "127.0.0.1" || parsed.host == "localhost")) {
        return true
    }
    if (!parsed.isHttps) return false
    val host = parsed.host.lowercase()
    if (host in TRUSTED_DOWNLOAD_HOSTS || host.endsWith(".githubusercontent.com")) {
        return true
    }
    if (allowGitee && host == "gitee.com") {
        return parsed.encodedPath.lowercase().startsWith("/${GITEE_REPO.lowercase()}/")
    }
    return false
}

fun extractSha256Digest(rawDigest: String?): String {
    val text = rawDigest?.trim().orEmpty()
    if (!text.lowercase().startsWith("sha256:")) return ""
    val hex = text.substring(7).trim().lowercase()
    return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) hex else ""
}

fun parseSha256SumsText(text: String, fileName: String): String {
    val target = fileName.trim().lowercase()
    if (target.isEmpty() || text.isBlank()) return ""
    for (line in text.lineSequence()) {
        val m = SHA256SUMS_LINE_REGEX.matchEntire(line) ?: continue
        val digest = m.groupValues[1].lowercase()
        val rawName = m.groupValues[2].trim()
        val baseName = rawName.substringAfterLast('/').substringAfterLast('\\')
        if (rawName.equals(target, ignoreCase = true) || baseName.equals(target, ignoreCase = true)) {
            return digest
        }
    }
    return ""
}

private fun isRateLimitResponse(code: Int, remainingHeader: String?, body: String): Boolean {
    if (code != 403 && code != 429) return false
    if (remainingHeader?.trim() == "0") return true
    return body.take(512).contains("rate limit", ignoreCase = true)
}

fun pickApkAsset(
    releaseTag: String,
    assets: List<GitHubAssetDto>,
    allowHttpForTests: Boolean = false,
    allowGitee: Boolean = false,
): ReleaseAsset? {
    val version = normalizeVersion(releaseTag)
    val valid = assets.filter { asset ->
        asset.name.endsWith(".apk", ignoreCase = true) &&
            isTrustedDownloadUrl(asset.browserDownloadUrl, allowHttpForTests, allowGitee)
    }
    if (valid.isEmpty()) return null

    val chosen = valid.sortedWith(
        compareBy<GitHubAssetDto>(
            { !APK_FILENAME_REGEX.matches(it.name) },
            { it.name.contains("debug", ignoreCase = true) },
            { it.name.contains("fdroid", ignoreCase = true) },
            { version.isNotEmpty() && !it.name.contains(version, ignoreCase = true) },
            { it.name },
        )
    ).first()

    return ReleaseAsset(
        name = chosen.name,
        downloadUrl = chosen.browserDownloadUrl,
        sizeBytes = chosen.size.coerceAtLeast(0L),
        sha256 = extractSha256Digest(chosen.digest),
    )
}

fun extractTagFromLatestUrl(finalUrl: String): String? {
    val parsed = finalUrl.toHttpUrlOrNull() ?: return null
    val match = TAG_PATH_REGEX.matchEntire(parsed.encodedPath) ?: return null
    return URLDecoder.decode(match.groupValues[1], "UTF-8").takeIf { it.isNotBlank() }
}

fun sanitizeTagForFilename(tag: String): String {
    val norm = normalizeVersion(tag).replace(Regex("[^0-9A-Za-z._-]"), "")
    return norm.ifBlank { "latest" }
}

fun computeFileSha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            md.update(buf, 0, read)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun isVerifiedApkFile(file: File, expectedSize: Long, expectedSha256: String): Boolean {
    if (!file.isFile) return false
    val len = file.length()
    if (len <= 0L) return false
    if (expectedSize > 0L && len != expectedSize) return false
    if (expectedSha256.isNotBlank()) {
        return try {
            computeFileSha256(file).equals(expectedSha256, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }
    return true
}

fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

fun cleanupOldUpdates(updatesDir: File, currentVersion: String) {
    val files = updatesDir.listFiles() ?: return
    for (entry in files) {
        if (!entry.isFile) continue
        val m = CACHED_APK_REGEX.matchEntire(entry.name) ?: continue
        val versionPart = m.groupValues[1]
        val isPart = m.groupValues[2].isNotEmpty()
        if (isPart || !isNewerVersion(versionPart, currentVersion)) {
            try {
                entry.delete()
            } catch (_: Exception) {
                // Best-effort cache cleanup
            }
        }
    }
}

class AppUpdater(
    private val apiUrl: String = GITHUB_LATEST_API_URL,
    private val latestPageUrl: String = GITHUB_LATEST_PAGE_URL,
    private val giteeApiUrl: String = GITEE_LATEST_API_URL,
    private val giteeLatestPageUrl: String = GITEE_LATEST_PAGE_URL,
    private val userAgent: String = "FlowBench-Android",
    private val allowHttpForTests: Boolean = false,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    /**
     * Checks GitHub Releases (or Gitee Releases when [useChinaMirror] is enabled)
     * for the latest published stable version.
     * On GitHub, falls back to following `/releases/latest` redirect if the REST API fails.
     * On Gitee, strictly requires a published Release (does not fall back to Git tags).
     */
    suspend fun checkLatestRelease(useChinaMirror: Boolean = false): ReleaseInfo = withContext(Dispatchers.IO) {
        if (useChinaMirror) {
            return@withContext checkGiteeLatestRelease()
        }
        val apiError: Exception? = try {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", userAgent)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (isRateLimitResponse(resp.code, resp.header("X-RateLimit-Remaining"), raw)) {
                        throw UpdateRateLimitException("GitHub API HTTP ${resp.code} (rate limit exceeded)")
                    }
                    throw IOException("GitHub API HTTP ${resp.code}")
                }
                val dto = CompanionJson.decodeFromString<GitHubReleaseDto>(raw)
                val tag = dto.tagName.trim()
                if (tag.isEmpty() || dto.draft || dto.prerelease) {
                    throw IOException("No published stable release found")
                }
                val version = normalizeVersion(tag)
                val htmlUrl = dto.htmlUrl.takeIf { it.isNotBlank() } ?: "$GITHUB_RELEASES_URL/tag/$tag"
                val asset = pickApkAsset(tag, dto.assets, allowHttpForTests)
                return@withContext ReleaseInfo(
                    tagName = tag,
                    version = version,
                    title = dto.name.ifBlank { "FlowBench Android $tag" },
                    notes = dto.body.trim(),
                    htmlUrl = htmlUrl,
                    publishedAt = dto.publishedAt,
                    asset = asset,
                )
            }
        } catch (exc: CancellationException) {
            throw exc
        } catch (exc: Exception) {
            exc
        }

        // Fallback: HEAD /releases/latest (not subject to the 60/hr GitHub REST API rate limit)
        try {
            val pageReq = Request.Builder()
                .url(latestPageUrl)
                .header("User-Agent", userAgent)
                .head()
                .build()
            client.newCall(pageReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Releases page HTTP ${resp.code}")
                }
                val finalUrl = resp.request.url.toString()
                val tag = extractTagFromLatestUrl(finalUrl)
                    ?: throw IOException("Could not parse release tag from $finalUrl")
                val version = normalizeVersion(tag)
                val fallbackAsset = probeFallbackApkAsset(finalUrl, tag)
                return@withContext ReleaseInfo(
                    tagName = tag,
                    version = version,
                    title = "FlowBench Android $tag",
                    notes = "",
                    htmlUrl = finalUrl,
                    publishedAt = "",
                    asset = fallbackAsset,
                )
            }
        } catch (exc: CancellationException) {
            throw exc
        } catch (fallbackExc: Exception) {
            throw apiError ?: fallbackExc
        }
    }

    private fun checkGiteeLatestRelease(): ReleaseInfo {
        val apiError: Exception = try {
            val req = Request.Builder()
                .url(giteeApiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", userAgent)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    throw NoPublishedReleaseException("Gitee mirror has no published release (HTTP 404)")
                }
                if (!resp.isSuccessful) {
                    if (isRateLimitResponse(resp.code, resp.header("X-RateLimit-Remaining"), raw)) {
                        throw UpdateRateLimitException("Gitee API HTTP ${resp.code} (rate limit exceeded)")
                    }
                    throw IOException("Gitee API HTTP ${resp.code}")
                }
                val dto = CompanionJson.decodeFromString<GitHubReleaseDto>(raw)
                val tag = dto.tagName.trim()
                if (tag.isEmpty() || dto.draft || dto.prerelease) {
                    throw NoPublishedReleaseException("Gitee mirror has no published stable release")
                }
                val version = normalizeVersion(tag)
                val htmlUrl = dto.htmlUrl.takeIf { it.isNotBlank() } ?: "$GITEE_RELEASES_URL/tag/$tag"
                val asset = pickApkAsset(tag, dto.assets, allowHttpForTests, allowGitee = true)
                return ReleaseInfo(
                    tagName = tag,
                    version = version,
                    title = dto.name.ifBlank { "FlowBench Android $tag" },
                    notes = dto.body.trim(),
                    htmlUrl = htmlUrl,
                    publishedAt = dto.publishedAt,
                    asset = asset,
                    fromChinaMirror = true,
                )
            }
        } catch (exc: CancellationException) {
            throw exc
        } catch (exc: NoPublishedReleaseException) {
            throw exc
        } catch (exc: Exception) {
            exc
        }

        // Fallback: Gitee's web /releases/latest JSON endpoint (bypasses /api/v5 403 rate limits).
        return try {
            checkGiteeLatestReleaseWeb()
        } catch (exc: CancellationException) {
            throw exc
        } catch (exc: NoPublishedReleaseException) {
            throw exc
        } catch (_: Exception) {
            throw apiError
        }
    }

    private fun checkGiteeLatestReleaseWeb(): ReleaseInfo {
        // X-Requested-With: XMLHttpRequest is required so Gitee returns JSON even when
        // User-Agent contains "Android" (otherwise Gitee serves the mobile HTML page).
        val req = Request.Builder()
            .url(giteeLatestPageUrl)
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 404) {
                throw NoPublishedReleaseException("Gitee mirror has no published release (HTTP 404)")
            }
            if (!resp.isSuccessful) {
                if (isRateLimitResponse(resp.code, resp.header("X-RateLimit-Remaining"), raw)) {
                    throw UpdateRateLimitException("Gitee web HTTP ${resp.code} (rate limit exceeded)")
                }
                throw IOException("Gitee web HTTP ${resp.code}")
            }

            val finalUrl = resp.request.url.toString()
            val urlTag = extractTagFromLatestUrl(finalUrl)
            val parsedWrapper = try {
                if (raw.trimStart().startsWith("{")) {
                    CompanionJson.decodeFromString<GiteeWebLatestResponseDto>(raw).release
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }

            if (parsedWrapper != null) {
                val detail = parsedWrapper.release
                if (detail.isPrerelease) {
                    throw NoPublishedReleaseException("Gitee mirror has no published stable release")
                }
                val tag = parsedWrapper.tag.name.trim().ifBlank { urlTag.orEmpty() }
                if (tag.isEmpty()) {
                    throw NoPublishedReleaseException("Gitee mirror has no published release")
                }
                val htmlUrl = detail.path.trim()
                    .takeIf { it.startsWith("/") }
                    ?.let { "https://gitee.com$it" }
                    ?: finalUrl.takeIf { urlTag != null }
                    ?: "$GITEE_RELEASES_URL/tag/$tag"

                var sha256SumsUrl: String? = null
                val normalizedAssets = detail.attachFiles.mapNotNull { file ->
                    val name = file.name.trim()
                    val dlUrl = file.cliDownloadUrl.trim().ifBlank {
                        val rel = file.downloadUrl.trim()
                        if (rel.startsWith("/")) "https://gitee.com$rel" else rel
                    }
                    if (name.isEmpty() || dlUrl.isEmpty()) return@mapNotNull null
                    if (sha256SumsUrl == null &&
                        SHA256SUMS_FILENAME_REGEX.matches(name) &&
                        isTrustedDownloadUrl(dlUrl, allowHttpForTests, allowGitee = true)
                    ) {
                        sha256SumsUrl = dlUrl
                    }
                    GitHubAssetDto(
                        name = name,
                        browserDownloadUrl = dlUrl,
                        size = file.size.coerceAtLeast(0L),
                    )
                }

                var asset = pickApkAsset(tag, normalizedAssets, allowHttpForTests, allowGitee = true)
                if (asset != null && asset.sha256.isBlank() && sha256SumsUrl != null) {
                    val digest = fetchSha256FromSumsUrl(sha256SumsUrl!!, asset.name)
                    if (digest.isNotEmpty()) {
                        asset = asset.copy(sha256 = digest)
                    }
                }
                return ReleaseInfo(
                    tagName = tag,
                    version = normalizeVersion(tag),
                    title = detail.title.ifBlank { "FlowBench Android $tag" },
                    notes = detail.description.trim(),
                    htmlUrl = htmlUrl,
                    publishedAt = detail.createdAt,
                    asset = asset,
                    fromChinaMirror = true,
                )
            }

            // Secondary fallback if Gitee returned an HTML redirect page instead of JSON.
            val tag = urlTag ?: throw NoPublishedReleaseException("Gitee mirror has no published release")
            val fallbackAsset = probeFallbackApkAsset(finalUrl, tag, allowGitee = true)
            return ReleaseInfo(
                tagName = tag,
                version = normalizeVersion(tag),
                title = "FlowBench Android $tag",
                notes = "",
                htmlUrl = finalUrl,
                publishedAt = "",
                asset = fallbackAsset,
                fromChinaMirror = true,
            )
        }
    }

    private fun fetchSha256FromSumsUrl(sumsUrl: String, fileName: String): String {
        return try {
            val req = Request.Builder()
                .url(sumsUrl)
                .header("User-Agent", userAgent)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) ""
                else parseSha256SumsText(resp.body?.string().orEmpty(), fileName)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun probeFallbackApkAsset(
        tagPageUrl: String,
        tag: String,
        allowGitee: Boolean = false,
    ): ReleaseAsset? {
        val base = tagPageUrl.substringBefore("/releases/tag/")
        if (base == tagPageUrl) return null
        val norm = normalizeVersion(tag)
        val candidates = listOf(
            "FlowBench-Android-$tag.apk",
            "FlowBench-Android-v$norm.apk",
            "FlowBench-Android-$norm.apk",
        ).distinct()
        for (fileName in candidates) {
            val candidateUrl = "$base/releases/download/$tag/$fileName"
            if (!isTrustedDownloadUrl(candidateUrl, allowHttpForTests, allowGitee = allowGitee)) continue
            val found = try {
                val req = Request.Builder()
                    .url(candidateUrl)
                    .header("User-Agent", userAgent)
                    .head()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else {
                        val contentLen = resp.header("Content-Length")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        ReleaseAsset(
                            name = fileName,
                            downloadUrl = candidateUrl,
                            sizeBytes = contentLen,
                            sha256 = "",
                        )
                    }
                }
            } catch (_: Exception) {
                null
            }
            if (found != null) {
                val sumsCandidates = listOf("SHA256SUMS.txt", "SHA256SUMS-$norm.txt").distinct()
                var digest = ""
                for (sumsName in sumsCandidates) {
                    val sumsUrl = "$base/releases/download/$tag/$sumsName"
                    if (!isTrustedDownloadUrl(sumsUrl, allowHttpForTests, allowGitee = allowGitee)) continue
                    digest = fetchSha256FromSumsUrl(sumsUrl, fileName)
                    if (digest.isNotEmpty()) break
                }
                return if (digest.isNotEmpty()) found.copy(sha256 = digest) else found
            }
        }
        return null
    }

    /**
     * Streams the release APK to [updatesDir], verifying size and SHA-256 (when available).
     * Reuses an already downloaded & verified cached APK if present.
     */
    suspend fun downloadApk(
        release: ReleaseInfo,
        updatesDir: File,
        onProgress: (UpdateDownloadProgress) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val asset = release.asset ?: throw IOException("No downloadable APK asset in this release")
        if (!isTrustedDownloadUrl(asset.downloadUrl, allowHttpForTests, allowGitee = release.fromChinaMirror)) {
            throw UpdateVerificationException("Untrusted download URL")
        }

        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            throw IOException("Failed to create update cache directory")
        }

        val safeVer = sanitizeTagForFilename(release.tagName)
        val dest = File(updatesDir, "FlowBench-Android-$safeVer.apk")

        if (isVerifiedApkFile(dest, asset.sizeBytes, asset.sha256)) {
            val len = dest.length()
            onProgress(UpdateDownloadProgress(len, len))
            return@withContext dest
        }

        val nonce = UUID.randomUUID().toString().replace("-", "").take(8)
        val part = File(updatesDir, "${dest.name}.$nonce.part")
        val call = client.newCall(
            Request.Builder()
                .url(asset.downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", userAgent)
                .get()
                .build()
        )
        val cancelHandle = currentCoroutineContext()[kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                call.cancel()
            }
        }

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IOException("Empty download body")
                val headerLen = body.contentLength().coerceAtLeast(0L)
                val totalBytes = if (asset.sizeBytes > 0L) asset.sizeBytes else headerLen
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastEmitNs = 0L

                onProgress(UpdateDownloadProgress(0L, totalBytes))

                body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.nanoTime()
                            if (now - lastEmitNs >= 60_000_000L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmitNs = now
                                onProgress(UpdateDownloadProgress(downloaded, totalBytes))
                            }
                        }
                        out.fd.sync()
                    }
                }

                onProgress(UpdateDownloadProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded))

                if (asset.sizeBytes > 0L && downloaded != asset.sizeBytes) {
                    throw UpdateVerificationException(
                        "File size mismatch: expected ${asset.sizeBytes} bytes, got $downloaded bytes"
                    )
                }
                if (asset.sha256.isNotBlank()) {
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHash.equals(asset.sha256, ignoreCase = true)) {
                        throw UpdateVerificationException("SHA-256 checksum mismatch")
                    }
                }
            }

            if (dest.exists() && !dest.delete()) {
                throw IOException("Failed to replace existing cached APK")
            }
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            dest
        } catch (exc: Throwable) {
            call.cancel()
            try {
                if (part.exists()) part.delete()
            } catch (_: Exception) {
                // Best-effort cleanup
            }
            throw exc
        } finally {
            cancelHandle?.dispose()
        }
    }
}

object ApkInstaller {
    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openInBrowser(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
