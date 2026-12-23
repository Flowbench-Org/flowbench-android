package com.flowbench.companion.plugins

import com.flowbench.companion.data.CompanionJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

const val PLUGIN_API_VERSION = 1

private val PLUGIN_ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,63}$")
private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
private val HTML_MANIFEST_REGEX = Regex(
    """<script\b[^>]*\bid\s*=\s*["']flowbench-manifest["'][^>]*>([\s\S]*?)</script>""",
    setOf(RegexOption.IGNORE_CASE),
)
private val HTML_TITLE_REGEX = Regex(
    """<title\b[^>]*>([\s\S]*?)</title>""",
    setOf(RegexOption.IGNORE_CASE),
)

fun isValidPluginId(value: String): Boolean {
    if (value == "." || value == ".." || value.startsWith("_")) return false
    return PLUGIN_ID_REGEX.matches(value)
}

fun isValidSha256Hex(value: String): Boolean = SHA256_HEX_REGEX.matches(value.trim())

fun sanitizeDerivedPluginId(rawName: String): String {
    val base = rawName.trim()
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringBeforeLast('.')
    val cleaned = base.replace(Regex("[^A-Za-z0-9_.-]+"), "_")
        .trim('_', '.', '-')
        .take(64)
    return if (cleaned.isNotEmpty() && isValidPluginId(cleaned)) {
        cleaned
    } else {
        "plugin_${cleaned.filter { it.isLetterOrDigit() }.take(32).ifBlank { "custom" }}"
    }
}

/**
 * Validates and normalizes a relative path inside a plugin package.
 * Returns null if the path attempts traversal, uses absolute roots, or contains illegal characters.
 */
fun normalizeSafeRelativePath(raw: String): String? {
    val trimmed = raw.trim().replace('\\', '/')
    if (trimmed.isEmpty() || trimmed.startsWith("/") || trimmed.contains('\u0000')) return null
    if (trimmed.length >= 2 && trimmed[1] == ':') return null
    val parts = trimmed.split('/').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    for (part in parts) {
        if (part == "." || part == "..") return null
    }
    return parts.joinToString("/")
}

@Serializable(with = LocalizedTextSerializer::class)
data class LocalizedText(
    val zh: String = "",
    val en: String = "",
) {
    fun resolve(isZh: Boolean): String = if (isZh) zh.ifBlank { en } else en.ifBlank { zh }

    fun isBlank(): Boolean = zh.isBlank() && en.isBlank()
}

object LocalizedTextSerializer : KSerializer<LocalizedText> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("LocalizedText") {
        element<String>("zh")
        element<String>("en")
    }

    override fun deserialize(decoder: Decoder): LocalizedText {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return LocalizedText(zh = decoder.decodeString(), en = "")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                val text = element.contentOrNull.orEmpty()
                LocalizedText(zh = text, en = text)
            }

            is JsonArray -> {
                val first = element.getOrNull(0)?.jsonPrimitive?.contentOrNull.orEmpty()
                val second = element.getOrNull(1)?.jsonPrimitive?.contentOrNull.orEmpty()
                LocalizedText(zh = first, en = second.ifBlank { first })
            }

            is JsonObject -> {
                val zh = element["zh"]?.jsonPrimitive?.contentOrNull
                    ?: element["zh-CN"]?.jsonPrimitive?.contentOrNull
                    ?: element["zh_CN"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                val en = element["en"]?.jsonPrimitive?.contentOrNull
                    ?: element["en-US"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                LocalizedText(zh = zh, en = en)
            }
        }
    }

    override fun serialize(encoder: Encoder, value: LocalizedText) {
        val jsonEncoder = encoder as? JsonEncoder
        if (jsonEncoder == null) {
            encoder.encodeString(value.zh.ifBlank { value.en })
            return
        }
        val obj = buildJsonObject {
            put("zh", JsonPrimitive(value.zh))
            put("en", JsonPrimitive(value.en))
        }
        jsonEncoder.encodeJsonElement(obj)
    }
}

enum class PluginType(val key: String) {
    PAGE("page"),
    I18N("i18n");

    companion object {
        fun fromKey(raw: String?): PluginType = when (raw?.trim()?.lowercase()) {
            "i18n", "lang", "language", "language_pack" -> I18N
            else -> PAGE
        }
    }
}

enum class PluginPermission(val key: String) {
    STORAGE("storage"),
    TOAST("toast"),
    STATUS("status"),
    MONITOR("monitor"),
    LOGS("logs"),
    CONTROL("control");

    companion object {
        fun fromKey(raw: String?): PluginPermission? {
            val clean = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.key == clean }
        }

        fun parseAll(rawList: List<String>): Set<PluginPermission> =
            rawList.mapNotNull(::fromKey).toSet()
    }
}

@Serializable
data class PluginManifest(
    @SerialName("api_version") val apiVersion: Int = PLUGIN_API_VERSION,
    val id: String = "",
    val type: String = "page",
    val name: LocalizedText = LocalizedText(),
    val version: String = "1.0.0",
    val author: String = "",
    val description: LocalizedText = LocalizedText(),
    val category: String = "",
    val icon: String = "",
    val entry: String = "index.html",
    val permissions: List<String> = listOf("storage", "toast"),
    val locale: String = "",
    @SerialName("language_name") val languageName: String = "",
    @SerialName("fallback_lang") val fallbackLang: String = "zh",
    @SerialName("strings_file") val stringsFile: String = "",
    val strings: Map<String, String> = emptyMap(),
    val replacements: List<List<String>> = emptyList(),
    val homepage: String = "",
    @SerialName("min_app") val minApp: String = "",
) {
    val pluginType: PluginType
        get() = PluginType.fromKey(type)

    val parsedPermissions: Set<PluginPermission>
        get() = PluginPermission.parseAll(permissions)

    val hasControlPermission: Boolean
        get() = PluginPermission.CONTROL in parsedPermissions

    val resolvedCategory: String
        get() = category.trim().lowercase().ifBlank {
            if (pluginType == PluginType.I18N) "i18n" else "tool"
        }

    fun displayName(isZh: Boolean): String = name.resolve(isZh).ifBlank { id }

    fun displayDescription(isZh: Boolean): String = description.resolve(isZh)
}

@Serializable
data class I18nPackData(
    val locale: String = "",
    @SerialName("language_name") val languageName: String = "",
    @SerialName("fallback_lang") val fallbackLang: String = "zh",
    val strings: Map<String, String> = emptyMap(),
    val replacements: List<List<String>> = emptyList(),
) {
    val isEmpty: Boolean
        get() = strings.isEmpty() && replacements.isEmpty()

    fun translate(zh: String, en: String, baseIsZh: Boolean): String {
        strings[zh]?.let { return it }
        strings[en]?.let { return it }

        val base = when {
            fallbackLang.lowercase().startsWith("en") -> en
            fallbackLang.lowercase().startsWith("zh") -> zh
            baseIsZh -> zh
            else -> en
        }
        if (replacements.isEmpty()) return base
        var out = base
        for (pair in replacements) {
            if (pair.size >= 2 && pair[0].isNotEmpty()) {
                out = out.replace(pair[0], pair[1])
            }
        }
        return out
    }
}

data class InstalledPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean,
    val installDir: File,
    val entryFile: File?,
    val source: String = "local",
    val installedAtMs: Long = 0L,
    val i18nData: I18nPackData? = null,
    val error: String? = null,
) {
    val id: String get() = manifest.id
    val type: PluginType get() = manifest.pluginType
    val isReady: Boolean get() = error == null
}

@Serializable
data class MarketPluginEntry(
    val id: String = "",
    val type: String = "page",
    val name: LocalizedText = LocalizedText(),
    val version: String = "1.0.0",
    val author: String = "",
    val description: LocalizedText = LocalizedText(),
    val category: String = "",
    val icon: String = "",
    val date: String = "",
    val file: String = "",
    val url: String = "",
    val sha256: String = "",
    @SerialName("min_app") val minApp: String = "",
    val homepage: String = "",
    val permissions: List<String> = emptyList(),
    val locale: String = "",
    @SerialName("language_name") val languageName: String = "",
    val bundledAssetPath: String = "",
) {
    val pluginType: PluginType
        get() = PluginType.fromKey(type)

    val parsedPermissions: Set<PluginPermission>
        get() = PluginPermission.parseAll(permissions)

    val resolvedCategory: String
        get() = category.trim().lowercase().ifBlank {
            if (pluginType == PluginType.I18N) "i18n" else "tool"
        }

    fun displayName(isZh: Boolean): String = name.resolve(isZh).ifBlank { id }

    fun displayDescription(isZh: Boolean): String = description.resolve(isZh)
}

@Serializable
data class MarketIndexDto(
    val api: Int = PLUGIN_API_VERSION,
    val updated: String = "",
    val plugins: List<MarketPluginEntry> = emptyList(),
)

class PluginException(message: String, cause: Throwable? = null) : Exception(message, cause)

fun parseSingleHtmlManifest(htmlContent: String, fallbackFileName: String): PluginManifest {
    val match = HTML_MANIFEST_REGEX.find(htmlContent)
    val fallbackId = sanitizeDerivedPluginId(fallbackFileName)
    val titleFromHtml = HTML_TITLE_REGEX.find(htmlContent)?.groupValues?.getOrNull(1)?.trim().orEmpty()

    if (match == null) {
        val displayTitle = titleFromHtml.ifBlank { fallbackId }
        return PluginManifest(
            apiVersion = PLUGIN_API_VERSION,
            id = fallbackId,
            type = "page",
            name = LocalizedText(zh = displayTitle, en = displayTitle),
            version = "1.0.0",
            author = "",
            description = LocalizedText(),
            entry = "index.html",
            permissions = listOf("storage", "toast"),
        )
    }

    val rawJson = match.groupValues[1].trim()
    val parsed = try {
        CompanionJson.decodeFromString<PluginManifest>(rawJson)
    } catch (exc: Exception) {
        throw PluginException("Invalid flowbench-manifest JSON inside HTML: ${exc.message}", exc)
    }

    val resolvedId = parsed.id.trim().ifBlank { fallbackId }
    val resolvedName = if (parsed.name.isBlank()) {
        val label = titleFromHtml.ifBlank { resolvedId }
        LocalizedText(zh = label, en = label)
    } else {
        parsed.name
    }
    return parsed.copy(
        id = resolvedId,
        type = "page",
        name = resolvedName,
        entry = "index.html",
    )
}

fun parseSingleJsonI18nManifest(jsonContent: String, fallbackFileName: String): PluginManifest {
    val parsed = try {
        CompanionJson.decodeFromString<PluginManifest>(jsonContent)
    } catch (exc: Exception) {
        throw PluginException("Invalid JSON plugin file: ${exc.message}", exc)
    }
    val fallbackId = sanitizeDerivedPluginId(fallbackFileName)
    val resolvedId = parsed.id.trim().ifBlank { fallbackId }
    val resolvedName = if (parsed.name.isBlank()) {
        val label = parsed.languageName.ifBlank { parsed.locale.ifBlank { resolvedId } }
        LocalizedText(zh = label, en = label)
    } else {
        parsed.name
    }
    return parsed.copy(
        id = resolvedId,
        type = "i18n",
        name = resolvedName,
        permissions = emptyList(),
    )
}
