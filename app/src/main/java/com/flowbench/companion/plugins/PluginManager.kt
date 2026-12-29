package com.flowbench.companion.plugins

import com.flowbench.companion.data.CompanionJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

const val MAX_PLUGIN_PACKAGE_BYTES = 5 * 1024 * 1024
const val MAX_ZIP_ENTRIES = 256
const val MAX_ZIP_UNCOMPRESSED_BYTES = 12 * 1024 * 1024L
const val MAX_SINGLE_EXTRACTED_FILE_BYTES = 4 * 1024 * 1024L
const val MAX_PLUGIN_STORAGE_BYTES = 512 * 1024

@Serializable
private data class PluginRegistryEntry(
    val enabled: Boolean = true,
    val source: String = "local",
    val installedAtMs: Long = 0L,
)

@Serializable
private data class PluginRegistryDto(
    val items: Map<String, PluginRegistryEntry> = emptyMap(),
)

/**
 * Manages discovery, validated installation, lifecycle, isolated storage, and safe file serving
 * for FlowBench Android plugins (.html, .json i18n packs, and .zip / .fbplugin packages).
 */
class PluginManager(
    val rootDir: File,
) {
    private val registryFile: File get() = File(rootDir, "_registry.json")
    private val storageDir: File get() = File(rootDir, "_storage")
    private val stagingRootDir: File get() = File(rootDir, "_staging")
    private val lock = Any()

    private fun ensureDirs() {
        if (!rootDir.exists()) rootDir.mkdirs()
        if (!storageDir.exists()) storageDir.mkdirs()
    }

    private fun loadRegistryLocked(): MutableMap<String, PluginRegistryEntry> {
        if (!registryFile.isFile) return linkedMapOf()
        return try {
            val dto = CompanionJson.decodeFromString<PluginRegistryDto>(registryFile.readText(Charsets.UTF_8))
            dto.items.toMutableMap()
        } catch (_: Exception) {
            linkedMapOf()
        }
    }

    private fun saveRegistryLocked(items: Map<String, PluginRegistryEntry>) {
        ensureDirs()
        val encoded = CompanionJson.encodeToString(PluginRegistryDto(items = items))
        val tmp = File(rootDir, "_registry.json.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (registryFile.exists()) registryFile.delete()
        if (!tmp.renameTo(registryFile)) {
            tmp.copyTo(registryFile, overwrite = true)
            tmp.delete()
        }
    }

    fun listPlugins(): List<InstalledPlugin> = synchronized(lock) {
        ensureDirs()
        val registry = loadRegistryLocked()
        val dirs = rootDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith("_") }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

        val result = mutableListOf<InstalledPlugin>()
        for (dir in dirs) {
            val pid = dir.name
            if (!isValidPluginId(pid)) continue
            val reg = registry[pid] ?: PluginRegistryEntry(enabled = true, source = "local", installedAtMs = dir.lastModified())
            result.add(loadPluginDir(dir, reg))
        }
        result.sortedWith(
            compareByDescending<InstalledPlugin> { it.enabled }
                .thenBy { it.type.ordinal }
                .thenBy { it.manifest.id.lowercase() }
        )
    }

    fun getPlugin(pluginId: String): InstalledPlugin? {
        if (!isValidPluginId(pluginId)) return null
        return listPlugins().firstOrNull { it.id == pluginId }
    }

    fun activeI18nPlugin(plugins: List<InstalledPlugin> = listPlugins()): InstalledPlugin? =
        plugins.firstOrNull { it.enabled && it.type == PluginType.I18N && it.isReady && it.i18nData != null }

    fun importFromStream(
        fileName: String,
        input: InputStream,
        source: String = "local",
    ): InstalledPlugin {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_PLUGIN_PACKAGE_BYTES) {
                throw PluginException("Plugin package exceeds maximum allowed size (${MAX_PLUGIN_PACKAGE_BYTES / (1024 * 1024)} MB)")
            }
            baos.write(buf, 0, read)
        }
        return importFromBytes(fileName, baos.toByteArray(), source)
    }

    fun importFromBytes(
        fileName: String,
        bytes: ByteArray,
        source: String = "local",
    ): InstalledPlugin = synchronized(lock) {
        if (bytes.isEmpty()) {
            throw PluginException("Plugin file is empty")
        }
        if (bytes.size > MAX_PLUGIN_PACKAGE_BYTES) {
            throw PluginException("Plugin package exceeds maximum allowed size (${MAX_PLUGIN_PACKAGE_BYTES / (1024 * 1024)} MB)")
        }

        ensureDirs()
        val stageDir = File(stagingRootDir, UUID.randomUUID().toString().replace("-", ""))
        if (!stageDir.mkdirs()) {
            throw PluginException("Failed to create staging directory")
        }

        try {
            val lower = fileName.trim().lowercase()
            val isZipMagic = bytes.size >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte() &&
                (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())

            val manifest: PluginManifest = when {
                lower.endsWith(".zip") || lower.endsWith(".fbplugin") || isZipMagic -> {
                    stageZipPackage(bytes, stageDir)
                }

                lower.endsWith(".json") -> {
                    val content = bytes.toString(Charsets.UTF_8)
                    val parsed = parseSingleJsonI18nManifest(content, fileName)
                    validateManifestForInstall(parsed)
                    if (parsed.strings.isEmpty() && parsed.replacements.isEmpty()) {
                        throw PluginException("Language pack JSON must contain 'strings' or 'replacements'")
                    }
                    File(stageDir, "manifest.json").writeText(
                        CompanionJson.encodeToString(parsed),
                        Charsets.UTF_8,
                    )
                    parsed
                }

                lower.endsWith(".html") || lower.endsWith(".htm") -> {
                    val content = bytes.toString(Charsets.UTF_8)
                    val parsed = parseSingleHtmlManifest(content, fileName)
                    validateManifestForInstall(parsed)
                    File(stageDir, "index.html").writeBytes(bytes)
                    File(stageDir, "manifest.json").writeText(
                        CompanionJson.encodeToString(parsed),
                        Charsets.UTF_8,
                    )
                    parsed
                }

                else -> {
                    // Best-effort sniffing if the file picker stripped extension
                    val trimmed = bytes.toString(Charsets.UTF_8).trimStart()
                    when {
                        trimmed.startsWith("{") -> {
                            val parsed = parseSingleJsonI18nManifest(trimmed, fileName)
                            validateManifestForInstall(parsed)
                            if (parsed.strings.isEmpty() && parsed.replacements.isEmpty()) {
                                throw PluginException("Language pack JSON must contain 'strings' or 'replacements'")
                            }
                            File(stageDir, "manifest.json").writeText(
                                CompanionJson.encodeToString(parsed),
                                Charsets.UTF_8,
                            )
                            parsed
                        }

                        trimmed.startsWith("<") -> {
                            val parsed = parseSingleHtmlManifest(trimmed, fileName)
                            validateManifestForInstall(parsed)
                            File(stageDir, "index.html").writeBytes(bytes)
                            File(stageDir, "manifest.json").writeText(
                                CompanionJson.encodeToString(parsed),
                                Charsets.UTF_8,
                            )
                            parsed
                        }

                        else -> throw PluginException("Unsupported plugin file format. Use .html, .json, .zip, or .fbplugin")
                    }
                }
            }

            // Verify staged directory loads cleanly before touching live plugins folder
            val stagedCheck = loadPluginDir(
                stageDir,
                PluginRegistryEntry(enabled = true, source = source, installedAtMs = System.currentTimeMillis()),
            )
            if (!stagedCheck.isReady) {
                throw PluginException(stagedCheck.error ?: "Invalid plugin package")
            }

            val targetDir = File(rootDir, manifest.id)
            if (targetDir.exists() && !targetDir.deleteRecursively()) {
                throw PluginException("Failed to replace existing plugin '${manifest.id}'")
            }
            if (!stageDir.renameTo(targetDir)) {
                stageDir.copyRecursively(targetDir, overwrite = true)
                stageDir.deleteRecursively()
            }

            val registry = loadRegistryLocked()
            val now = System.currentTimeMillis()
            // Keep only one i18n language pack active at a time when installing a new enabled i18n pack.
            if (manifest.pluginType == PluginType.I18N) {
                disableOtherI18nPacksLocked(registry, keepPluginId = manifest.id)
            }
            registry[manifest.id] = PluginRegistryEntry(
                enabled = true,
                source = source,
                installedAtMs = now,
            )
            saveRegistryLocked(registry)

            loadPluginDir(targetDir, registry[manifest.id]!!)
        } finally {
            if (stageDir.exists()) {
                stageDir.deleteRecursively()
            }
        }
    }

    private fun stageZipPackage(bytes: ByteArray, stageDir: File): PluginManifest {
        val entries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw PluginException("ZIP archive contains too many entries (max $MAX_ZIP_ENTRIES)")
                }
                val rawName = entry.name.orEmpty()
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val safePath = normalizeSafeRelativePath(rawName)
                    ?: throw PluginException("Unsafe file path inside ZIP archive: $rawName")

                val out = ByteArrayOutputStream()
                var entrySize = 0L
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    entrySize += read
                    totalBytes += read
                    if (entrySize > MAX_SINGLE_EXTRACTED_FILE_BYTES) {
                        throw PluginException("File '$safePath' exceeds max single file size limit")
                    }
                    if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
                        throw PluginException("Uncompressed ZIP size exceeds maximum allowed limit")
                    }
                    out.write(buf, 0, read)
                }
                entries[safePath] = out.toByteArray()
                zis.closeEntry()
            }
        }

        if (entries.isEmpty()) {
            throw PluginException("ZIP archive is empty")
        }

        // Automatically unwrap a single top-level directory (e.g. my_plugin/manifest.json)
        val normalizedEntries = unwrapSingleTopDirectory(entries)
        val manifestBytes = normalizedEntries["manifest.json"]
            ?: throw PluginException("ZIP plugin must contain manifest.json")
        val manifest = try {
            CompanionJson.decodeFromString<PluginManifest>(manifestBytes.toString(Charsets.UTF_8))
        } catch (exc: Exception) {
            throw PluginException("Invalid manifest.json: ${exc.message}", exc)
        }
        validateManifestForInstall(manifest)

        val stageCanonical = stageDir.canonicalFile
        for ((relPath, data) in normalizedEntries) {
            val dest = File(stageDir, relPath)
            val destCanonical = dest.canonicalFile
            if (!isChildOf(stageCanonical, destCanonical)) {
                throw PluginException("Blocked path traversal for '$relPath'")
            }
            dest.parentFile?.mkdirs()
            FileOutputStream(dest).use { it.write(data) }
        }
        return manifest
    }

    private fun unwrapSingleTopDirectory(entries: Map<String, ByteArray>): Map<String, ByteArray> {
        if ("manifest.json" in entries) return entries
        val prefixes = entries.keys.map { it.substringBefore('/', "") }.toSet()
        if (prefixes.size == 1) {
            val prefix = prefixes.first()
            if (prefix.isNotEmpty() && entries.keys.all { it.startsWith("$prefix/") }) {
                val stripped = linkedMapOf<String, ByteArray>()
                for ((k, v) in entries) {
                    val rel = k.removePrefix("$prefix/")
                    if (rel.isNotEmpty()) {
                        stripped[rel] = v
                    }
                }
                if ("manifest.json" in stripped) return stripped
            }
        }
        return entries
    }

    private fun validateManifestForInstall(manifest: PluginManifest) {
        if (manifest.apiVersion > PLUGIN_API_VERSION) {
            throw PluginException(
                "Plugin requires API v${manifest.apiVersion}, but this app supports up to API v$PLUGIN_API_VERSION"
            )
        }
        if (manifest.apiVersion < 1) {
            throw PluginException("Invalid plugin api_version: ${manifest.apiVersion}")
        }
        if (!isValidPluginId(manifest.id)) {
            throw PluginException("Invalid plugin ID '${manifest.id}'. Use ASCII letters, digits, '_', '-', '.'")
        }
        if (manifest.pluginType == PluginType.PAGE) {
            val safeEntry = normalizeSafeRelativePath(manifest.entry)
                ?: throw PluginException("Invalid plugin entry path: ${manifest.entry}")
            if (!safeEntry.endsWith(".html", ignoreCase = true) && !safeEntry.endsWith(".htm", ignoreCase = true)) {
                throw PluginException("Page plugin entry must be an .html file")
            }
        }
        if (manifest.stringsFile.isNotBlank() && normalizeSafeRelativePath(manifest.stringsFile) == null) {
            throw PluginException("Invalid strings_file path: ${manifest.stringsFile}")
        }
    }

    private fun loadPluginDir(dir: File, reg: PluginRegistryEntry): InstalledPlugin {
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.isFile) {
            return InstalledPlugin(
                manifest = PluginManifest(id = dir.name),
                enabled = false,
                installDir = dir,
                entryFile = null,
                source = reg.source,
                installedAtMs = reg.installedAtMs,
                error = "manifest.json not found",
            )
        }
        return try {
            val rawManifest = CompanionJson.decodeFromString<PluginManifest>(manifestFile.readText(Charsets.UTF_8))
            val manifest = if (rawManifest.id.isBlank()) rawManifest.copy(id = dir.name) else rawManifest
            validateManifestForInstall(manifest)

            val iconFile = resolvePluginIconFile(dir, manifest.icon)

            when (manifest.pluginType) {
                PluginType.PAGE -> {
                    val safeEntry = normalizeSafeRelativePath(manifest.entry)
                        ?: throw PluginException("Invalid entry file path")
                    val entryFile = resolveChildFile(dir, safeEntry)
                        ?: throw PluginException("Entry file escapes plugin directory")
                    if (!entryFile.isFile) {
                        throw PluginException("Entry file '$safeEntry' not found")
                    }
                    InstalledPlugin(
                        manifest = manifest,
                        enabled = reg.enabled,
                        installDir = dir,
                        entryFile = entryFile,
                        iconFile = iconFile,
                        source = reg.source,
                        installedAtMs = reg.installedAtMs,
                    )
                }

                PluginType.I18N -> {
                    val i18nData = loadI18nData(dir, manifest)
                    if (i18nData.isEmpty) {
                        throw PluginException("Language pack has no translation strings or replacement rules")
                    }
                    InstalledPlugin(
                        manifest = manifest,
                        enabled = reg.enabled,
                        installDir = dir,
                        entryFile = null,
                        iconFile = iconFile,
                        source = reg.source,
                        installedAtMs = reg.installedAtMs,
                        i18nData = i18nData,
                    )
                }
            }
        } catch (exc: Exception) {
            InstalledPlugin(
                manifest = PluginManifest(id = dir.name),
                enabled = false,
                installDir = dir,
                entryFile = null,
                source = reg.source,
                installedAtMs = reg.installedAtMs,
                error = exc.message ?: "Failed to load plugin",
            )
        }
    }

    private fun resolvePluginIconFile(dir: File, rawIcon: String): File? {
        val local = parsePluginIconSpec(rawIcon, allowLocalFile = true) as? PluginIconSpec.LocalFile
            ?: return null
        val file = resolveChildFile(dir, local.relativePath) ?: return null
        if (!file.isFile) return null
        val size = file.length()
        if (size <= 0L || size > MAX_PLUGIN_ICON_BYTES) return null
        return file
    }

    private fun loadI18nData(dir: File, manifest: PluginManifest): I18nPackData {
        var strings = manifest.strings
        var replacements = manifest.replacements
        var locale = manifest.locale
        var languageName = manifest.languageName
        var fallbackLang = manifest.fallbackLang

        val externalFile = manifest.stringsFile.trim().ifBlank {
            if (strings.isEmpty() && replacements.isEmpty() && File(dir, "strings.json").isFile) {
                "strings.json"
            } else {
                ""
            }
        }
        if (externalFile.isNotBlank()) {
            val safe = normalizeSafeRelativePath(externalFile)
                ?: throw PluginException("Invalid strings_file path")
            val target = resolveChildFile(dir, safe)
                ?: throw PluginException("strings_file escapes plugin directory")
            if (!target.isFile) {
                throw PluginException("strings_file '$safe' not found")
            }
            val parsed = CompanionJson.decodeFromString<I18nPackData>(target.readText(Charsets.UTF_8))
            if (parsed.strings.isNotEmpty()) strings = strings + parsed.strings
            if (parsed.replacements.isNotEmpty()) replacements = replacements + parsed.replacements
            if (locale.isBlank()) locale = parsed.locale
            if (languageName.isBlank()) languageName = parsed.languageName
            if (parsed.fallbackLang.isNotBlank()) fallbackLang = parsed.fallbackLang
        }

        return I18nPackData(
            locale = locale,
            languageName = languageName.ifBlank { manifest.name.zh.ifBlank { manifest.name.en } },
            fallbackLang = fallbackLang.ifBlank { "zh" },
            strings = strings,
            replacements = replacements,
        )
    }

    private fun disableOtherI18nPacksLocked(
        registry: MutableMap<String, PluginRegistryEntry>,
        keepPluginId: String,
    ) {
        val dirs = rootDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith("_") }.orEmpty()
        for (dir in dirs) {
            val pid = dir.name
            if (pid == keepPluginId || !isValidPluginId(pid)) continue
            val existingReg = registry[pid] ?: continue
            if (!existingReg.enabled) continue
            val loaded = loadPluginDir(dir, existingReg)
            if (loaded.type == PluginType.I18N) {
                registry[pid] = existingReg.copy(enabled = false)
            }
        }
    }

    fun setEnabled(pluginId: String, enabled: Boolean): Boolean = synchronized(lock) {
        if (!isValidPluginId(pluginId)) return false
        val dir = File(rootDir, pluginId)
        if (!dir.isDirectory) return false
        val registry = loadRegistryLocked()
        val prev = registry[pluginId] ?: PluginRegistryEntry(enabled = true, source = "local", installedAtMs = dir.lastModified())
        val loaded = loadPluginDir(dir, prev)
        if (enabled && loaded.type == PluginType.I18N) {
            disableOtherI18nPacksLocked(registry, keepPluginId = pluginId)
        }
        registry[pluginId] = prev.copy(enabled = enabled)
        saveRegistryLocked(registry)
        true
    }

    fun remove(pluginId: String): Boolean = synchronized(lock) {
        if (!isValidPluginId(pluginId)) return false
        val dir = File(rootDir, pluginId)
        val existed = dir.exists()
        if (existed) {
            dir.deleteRecursively()
        }
        val storageFile = File(storageDir, "$pluginId.json")
        if (storageFile.exists()) {
            storageFile.delete()
        }
        val registry = loadRegistryLocked()
        if (registry.remove(pluginId) != null) {
            saveRegistryLocked(registry)
        }
        existed
    }

    /**
     * Resolves a relative asset file strictly inside [pluginId]'s installation directory.
     */
    fun resolvePluginAsset(pluginId: String, relativePath: String): File? {
        if (!isValidPluginId(pluginId)) return null
        val safePath = normalizeSafeRelativePath(relativePath) ?: return null
        val pluginDir = File(rootDir, pluginId)
        if (!pluginDir.isDirectory) return null
        val file = resolveChildFile(pluginDir, safePath) ?: return null
        return file.takeIf { it.isFile }
    }

    private fun resolveChildFile(parentDir: File, safeRelativePath: String): File? {
        val parentCanonical = parentDir.canonicalFile
        val childCanonical = File(parentCanonical, safeRelativePath).canonicalFile
        return if (isChildOf(parentCanonical, childCanonical)) childCanonical else null
    }

    private fun isChildOf(parentCanonical: File, childCanonical: File): Boolean {
        val parentPath = parentCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        return childCanonical.path.startsWith(parentPath)
    }

    // ---- Namespaced Plugin Private Storage ----

    private fun storageFileFor(pluginId: String): File {
        if (!isValidPluginId(pluginId)) throw PluginException("Invalid plugin ID")
        ensureDirs()
        return File(storageDir, "$pluginId.json")
    }

    private fun readStorageMapLocked(pluginId: String): MutableMap<String, JsonElement> {
        val file = storageFileFor(pluginId)
        if (!file.isFile) return linkedMapOf()
        return try {
            val obj = CompanionJson.decodeFromString<JsonObject>(file.readText(Charsets.UTF_8))
            obj.toMutableMap()
        } catch (_: Exception) {
            linkedMapOf()
        }
    }

    private fun writeStorageMapLocked(pluginId: String, map: Map<String, JsonElement>) {
        val file = storageFileFor(pluginId)
        val encoded = CompanionJson.encodeToString(JsonObject(map))
        if (encoded.toByteArray(Charsets.UTF_8).size > MAX_PLUGIN_STORAGE_BYTES) {
            throw PluginException("Plugin storage quota exceeded (${MAX_PLUGIN_STORAGE_BYTES / 1024} KB max)")
        }
        val tmp = File(storageDir, "$pluginId.json.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    fun getStorageValue(pluginId: String, key: String): JsonElement = synchronized(lock) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return JsonNull
        readStorageMapLocked(pluginId)[cleanKey] ?: JsonNull
    }

    fun setStorageValue(pluginId: String, key: String, value: JsonElement) = synchronized(lock) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty() || cleanKey.length > 128) {
            throw PluginException("Invalid storage key")
        }
        val map = readStorageMapLocked(pluginId)
        if (value is JsonNull) {
            map.remove(cleanKey)
        } else {
            map[cleanKey] = value
        }
        writeStorageMapLocked(pluginId, map)
    }

    fun removeStorageValue(pluginId: String, key: String) = synchronized(lock) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        val map = readStorageMapLocked(pluginId)
        if (map.remove(cleanKey) != null) {
            writeStorageMapLocked(pluginId, map)
        }
    }

    fun listStorageKeys(pluginId: String): List<String> = synchronized(lock) {
        readStorageMapLocked(pluginId).keys.sorted()
    }

    fun clearStorage(pluginId: String) = synchronized(lock) {
        val file = storageFileFor(pluginId)
        if (file.exists()) file.delete()
    }
}
