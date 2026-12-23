package com.flowbench.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowbench.companion.ui.theme.LocalSemanticColors

/**
 * Block-level AST nodes parsed from GitHub Flavored Markdown release notes.
 */
internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletListItem(
        val indentLevel: Int,
        val text: String,
        val checked: Boolean? = null,
    ) : MarkdownBlock

    data class OrderedListItem(
        val indentLevel: Int,
        val number: String,
        val text: String,
    ) : MarkdownBlock

    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Blockquote(val blocks: List<MarkdownBlock>) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Inline AST nodes parsed inside headings, paragraphs, list items, and table cells.
 */
internal sealed interface MarkdownInline {
    data class Text(val value: String) : MarkdownInline
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline
    data class BoldItalic(val children: List<MarkdownInline>) : MarkdownInline
    data class Strikethrough(val children: List<MarkdownInline>) : MarkdownInline
    data class Code(val value: String) : MarkdownInline
    data class Link(val url: String, val children: List<MarkdownInline>) : MarkdownInline
}

private val HEADING_REGEX = Regex("^\\s{0,3}(#{1,6})(?:\\s+(.*?)(?:\\s+#+)?)?\\s*$")
private val FENCE_REGEX = Regex("^\\s{0,3}(`{3,}|~{3,})(.*)$")
private val HR_REGEX = Regex("^\\s{0,3}(?:(\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$")
private val BULLET_REGEX = Regex("^([ \\t]*)[-*+]\\s+(.*)$")
private val ORDERED_REGEX = Regex("^([ \\t]*)(\\d+)[.)]\\s+(.*)$")
private val TASK_PREFIX_REGEX = Regex("^\\[([ xX])]\\s+(.*)$")
private val TABLE_SEPARATOR_REGEX = Regex("^\\s*\\|?(?:\\s*:?-{3,}:?\\s*\\|)+\\s*:?-{3,}:?\\s*\\|?\\s*$")
private val TABLE_SINGLE_COL_SEP_REGEX = Regex("^\\s*\\|\\s*:?-{3,}:?\\s*\\|\\s*$")
private val BLOCKQUOTE_REGEX = Regex("^\\s{0,3}> ?(.*)$")
private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
private val HTML_BR_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val URL_REGEX = Regex("https?://[^\\s<>()\\[\\]]+(?:\\([^\\s<>()\\[\\]]*\\)[^\\s<>()\\[\\]]*)*")

private const val MAX_INLINE_DEPTH = 8
private const val MAX_BLOCK_DEPTH = 4

internal fun parseMarkdownBlocks(markdown: String, depth: Int = 0): List<MarkdownBlock> {
    if (markdown.isBlank()) return emptyList()
    val normalized = markdown.replace("\r\n", "\n").replace("\r", "\n")
    val lines = normalized.split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        // Blank line
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Standalone HTML comment block (outside code fences)
        if (trimmed.startsWith("<!--")) {
            val endIdx = findHtmlCommentEndLine(lines, i)
            i = endIdx + 1
            continue
        }

        // Fenced code block (``` or ~~~)
        val fenceMatch = FENCE_REGEX.matchEntire(rawLine)
        if (fenceMatch != null) {
            val fenceToken = fenceMatch.groupValues[1]
            val fenceChar = fenceToken[0]
            val fenceLen = fenceToken.length
            val language = fenceMatch.groupValues[2].trim().substringBefore(' ')
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size) {
                val closeTrimmed = lines[i].trim()
                if (closeTrimmed.length >= fenceLen &&
                    closeTrimmed.all { it == fenceChar }
                ) {
                    i++
                    break
                }
                codeLines.add(lines[i])
                i++
            }
            blocks.add(MarkdownBlock.CodeBlock(language = language, code = codeLines.joinToString("\n")))
            continue
        }

        // Heading (# to ######)
        val headingMatch = HEADING_REGEX.matchEntire(rawLine)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
            val text = stripInlineHtmlComments(headingMatch.groupValues[2]).trim()
            if (text.isNotEmpty()) {
                blocks.add(MarkdownBlock.Heading(level = level, text = text))
            }
            i++
            continue
        }

        // Horizontal rule (---, ***, ___)
        if (HR_REGEX.matches(rawLine)) {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // Blockquote (> ...)
        if (BLOCKQUOTE_REGEX.matches(rawLine) && depth < MAX_BLOCK_DEPTH) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size) {
                val qm = BLOCKQUOTE_REGEX.matchEntire(lines[i]) ?: break
                quoteLines.add(qm.groupValues[1])
                i++
            }
            val innerBlocks = parseMarkdownBlocks(quoteLines.joinToString("\n"), depth + 1)
            if (innerBlocks.isNotEmpty()) {
                blocks.add(MarkdownBlock.Blockquote(innerBlocks))
            }
            continue
        }

        // GFM Table (header row + separator row)
        if (i + 1 < lines.size && rawLine.contains('|') && isTableSeparatorRow(lines[i + 1])) {
            val headers = splitTableRow(rawLine)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
                if (isBlockStart(lines[i])) break
                rows.add(splitTableRow(lines[i]))
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
            }
            continue
        }

        // Bullet list item (-, *, +) with optional task checkbox
        val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
        if (bulletMatch != null) {
            val indentLevel = computeIndentLevel(bulletMatch.groupValues[1])
            val bodyBuilder = StringBuilder(bulletMatch.groupValues[2].trim())
            i++
            while (i < lines.size && isListContinuationLine(lines[i])) {
                bodyBuilder.append(' ').append(lines[i].trim())
                i++
            }
            val fullText = stripInlineHtmlComments(bodyBuilder.toString()).trim()
            val taskMatch = TASK_PREFIX_REGEX.matchEntire(fullText)
            if (taskMatch != null) {
                val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(
                    MarkdownBlock.BulletListItem(
                        indentLevel = indentLevel,
                        text = taskMatch.groupValues[2].trim(),
                        checked = checked,
                    )
                )
            } else {
                blocks.add(
                    MarkdownBlock.BulletListItem(
                        indentLevel = indentLevel,
                        text = fullText,
                    )
                )
            }
            continue
        }

        // Ordered list item (1. or 1))
        val orderedMatch = ORDERED_REGEX.matchEntire(rawLine)
        if (orderedMatch != null) {
            val indentLevel = computeIndentLevel(orderedMatch.groupValues[1])
            val number = orderedMatch.groupValues[2]
            val bodyBuilder = StringBuilder(orderedMatch.groupValues[3].trim())
            i++
            while (i < lines.size && isListContinuationLine(lines[i])) {
                bodyBuilder.append(' ').append(lines[i].trim())
                i++
            }
            blocks.add(
                MarkdownBlock.OrderedListItem(
                    indentLevel = indentLevel,
                    number = number,
                    text = stripInlineHtmlComments(bodyBuilder.toString()).trim(),
                )
            )
            continue
        }

        // Paragraph: collect consecutive non-blank plain lines
        val paraLines = mutableListOf<String>()
        while (i < lines.size && lines[i].isNotBlank()) {
            if (paraLines.isNotEmpty() && (
                    isBlockStart(lines[i]) ||
                        (i + 1 < lines.size && lines[i].contains('|') && isTableSeparatorRow(lines[i + 1]))
                    )
            ) {
                break
            }
            paraLines.add(lines[i].trimEnd())
            i++
        }
        val cleanedPara = stripInlineHtmlComments(paraLines.joinToString("\n")).trim()
        if (cleanedPara.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(cleanedPara))
        }
    }

    return blocks
}

private fun findHtmlCommentEndLine(lines: List<String>, startIndex: Int): Int {
    for (idx in startIndex until lines.size) {
        if (lines[idx].contains("-->")) return idx
    }
    return lines.lastIndex
}

private fun stripInlineHtmlComments(text: String): String =
    if (text.contains("<!--")) HTML_COMMENT_REGEX.replace(text, "") else text

private fun computeIndentLevel(leadingWhitespace: String): Int {
    var spaces = 0
    for (ch in leadingWhitespace) {
        spaces += if (ch == '\t') 2 else 1
    }
    return (spaces / 2).coerceAtMost(3)
}

private fun isTableSeparatorRow(line: String): Boolean =
    TABLE_SEPARATOR_REGEX.matches(line) || TABLE_SINGLE_COL_SEP_REGEX.matches(line)

private fun splitTableRow(line: String): List<String> {
    var content = line.trim()
    if (content.startsWith('|')) content = content.substring(1)
    if (content.endsWith('|') && !content.endsWith("\\|")) {
        content = content.dropLast(1)
    }
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < content.length) {
        val c = content[i]
        if (c == '\\' && i + 1 < content.length && content[i + 1] == '|') {
            current.append('|')
            i += 2
        } else if (c == '|') {
            cells.add(stripInlineHtmlComments(current.toString()).trim())
            current.clear()
            i++
        } else {
            current.append(c)
            i++
        }
    }
    cells.add(stripInlineHtmlComments(current.toString()).trim())
    return cells
}

private fun isBlockStart(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.startsWith("<!--")) return true
    return FENCE_REGEX.matches(line) ||
        HEADING_REGEX.matches(line) ||
        HR_REGEX.matches(line) ||
        BLOCKQUOTE_REGEX.matches(line) ||
        BULLET_REGEX.matches(line) ||
        ORDERED_REGEX.matches(line)
}

private fun isListContinuationLine(line: String): Boolean {
    if (line.isBlank()) return false
    if (!line.startsWith(' ') && !line.startsWith('\t')) return false
    return !isBlockStart(line)
}

internal fun parseMarkdownInline(text: String, depth: Int = 0): List<MarkdownInline> {
    if (text.isEmpty()) return emptyList()
    if (depth > MAX_INLINE_DEPTH) return listOf(MarkdownInline.Text(text))

    val normalized = if (text.contains("<br", ignoreCase = true)) {
        HTML_BR_REGEX.replace(text, "\n")
    } else {
        text
    }

    val nodes = mutableListOf<MarkdownInline>()
    val buffer = StringBuilder()

    fun flushBuffer() {
        if (buffer.isNotEmpty()) {
            nodes.add(MarkdownInline.Text(buffer.toString()))
            buffer.clear()
        }
    }

    var i = 0
    val len = normalized.length
    while (i < len) {
        val ch = normalized[i]

        // 1. Backslash escape
        if (ch == '\\' && i + 1 < len && isEscapableMarkdownChar(normalized[i + 1])) {
            buffer.append(normalized[i + 1])
            i += 2
            continue
        }

        // 2. Inline code (`...` or ``...``)
        if (ch == '`') {
            var tickCount = 0
            while (i + tickCount < len && normalized[i + tickCount] == '`') tickCount++
            val delimiter = "`".repeat(tickCount)
            val closeIdx = normalized.indexOf(delimiter, startIndex = i + tickCount)
            if (closeIdx > i + tickCount) {
                flushBuffer()
                val rawCode = normalized.substring(i + tickCount, closeIdx)
                val cleaned = if (rawCode.length >= 2 && rawCode.startsWith(' ') && rawCode.endsWith(' ') && rawCode.isNotBlank()) {
                    rawCode.substring(1, rawCode.length - 1)
                } else {
                    rawCode
                }
                nodes.add(MarkdownInline.Code(cleaned))
                i = closeIdx + tickCount
                continue
            }
        }

        // 3. Image ![alt](url) -> render alt cleanly without fetching external images
        if (ch == '!' && i + 1 < len && normalized[i + 1] == '[') {
            val closeBracket = findClosingBracket(normalized, i + 1)
            if (closeBracket != -1 && closeBracket + 1 < len && normalized[closeBracket + 1] == '(') {
                val closeParen = findClosingParen(normalized, closeBracket + 1)
                if (closeParen != -1) {
                    val alt = normalized.substring(i + 2, closeBracket).trim()
                    if (alt.isNotEmpty()) {
                        buffer.append(alt)
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        // 4. Markdown Link [label](url)
        if (ch == '[') {
            val closeBracket = findClosingBracket(normalized, i)
            if (closeBracket != -1 && closeBracket + 1 < len && normalized[closeBracket + 1] == '(') {
                val closeParen = findClosingParen(normalized, closeBracket + 1)
                if (closeParen != -1) {
                    val label = normalized.substring(i + 1, closeBracket)
                    val rawTarget = normalized.substring(closeBracket + 2, closeParen).trim()
                    val url = extractUrlFromLinkTarget(rawTarget)
                    if (url.isNotEmpty()) {
                        flushBuffer()
                        val children = if (label.isEmpty()) {
                            listOf(MarkdownInline.Text(url))
                        } else {
                            parseMarkdownInline(label, depth + 1)
                        }
                        nodes.add(MarkdownInline.Link(url = url, children = children))
                        i = closeParen + 1
                        continue
                    }
                }
            }
        }

        // 5. Bold + Italic (***...*** or ___...___)
        if ((ch == '*' || ch == '_') &&
            i + 2 < len &&
            normalized[i + 1] == ch &&
            normalized[i + 2] == ch &&
            (ch == '*' || canOpenUnderscoreEmphasis(normalized, i))
        ) {
            val marker = "$ch$ch$ch"
            val closeIdx = findClosingDelimiter(normalized, i + 3, marker, requireWordBoundary = (ch == '_'))
            if (closeIdx > i + 3) {
                flushBuffer()
                nodes.add(
                    MarkdownInline.BoldItalic(
                        parseMarkdownInline(normalized.substring(i + 3, closeIdx), depth + 1)
                    )
                )
                i = closeIdx + 3
                continue
            }
        }

        // 6. Bold (**...** or __...__)
        if ((ch == '*' || ch == '_') &&
            i + 1 < len &&
            normalized[i + 1] == ch &&
            (ch == '*' || canOpenUnderscoreEmphasis(normalized, i))
        ) {
            val marker = "$ch$ch"
            val closeIdx = findClosingDelimiter(normalized, i + 2, marker, requireWordBoundary = (ch == '_'))
            if (closeIdx > i + 2) {
                flushBuffer()
                nodes.add(
                    MarkdownInline.Bold(
                        parseMarkdownInline(normalized.substring(i + 2, closeIdx), depth + 1)
                    )
                )
                i = closeIdx + 2
                continue
            }
        }

        // 7. Strikethrough (~~...~~)
        if (ch == '~' && i + 1 < len && normalized[i + 1] == '~') {
            val closeIdx = findClosingDelimiter(normalized, i + 2, "~~", requireWordBoundary = false)
            if (closeIdx > i + 2) {
                flushBuffer()
                nodes.add(
                    MarkdownInline.Strikethrough(
                        parseMarkdownInline(normalized.substring(i + 2, closeIdx), depth + 1)
                    )
                )
                i = closeIdx + 2
                continue
            }
        }

        // 8. Italic (*...* or _..._)
        if ((ch == '*' || ch == '_') &&
            i + 1 < len &&
            !normalized[i + 1].isWhitespace() &&
            normalized[i + 1] != ch &&
            (ch == '*' || canOpenUnderscoreEmphasis(normalized, i))
        ) {
            val closeIdx = findClosingSingleEmphasis(normalized, i + 1, ch)
            if (closeIdx > i + 1) {
                flushBuffer()
                nodes.add(
                    MarkdownInline.Italic(
                        parseMarkdownInline(normalized.substring(i + 1, closeIdx), depth + 1)
                    )
                )
                i = closeIdx + 1
                continue
            }
        }

        // 9. Bare URL auto-link (http:// or https://)
        if (ch == 'h' && (normalized.startsWith("https://", i) || normalized.startsWith("http://", i))) {
            val match = URL_REGEX.matchAt(normalized, i)
            if (match != null) {
                val trimmedUrl = trimTrailingUrlPunctuation(match.value)
                if (trimmedUrl.length > "https://".length) {
                    flushBuffer()
                    nodes.add(
                        MarkdownInline.Link(
                            url = trimmedUrl,
                            children = listOf(MarkdownInline.Text(trimmedUrl)),
                        )
                    )
                    i += trimmedUrl.length
                    continue
                }
            }
        }

        // Fallback: plain character
        buffer.append(ch)
        i++
    }

    flushBuffer()
    return nodes
}

private fun isEscapableMarkdownChar(c: Char): Boolean =
    c in "\\`*_{}[]()#+-.!~|>"

private fun isAsciiWordChar(c: Char): Boolean =
    c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'

private fun canOpenUnderscoreEmphasis(text: String, index: Int): Boolean {
    if (index > 0 && isAsciiWordChar(text[index - 1])) return false
    return true
}

private fun canCloseUnderscoreEmphasis(text: String, endExclusive: Int): Boolean {
    if (endExclusive < text.length && isAsciiWordChar(text[endExclusive])) return false
    return true
}

private fun findInlineCodeClose(text: String, openIndex: Int): Int {
    var tickCount = 0
    while (openIndex + tickCount < text.length && text[openIndex + tickCount] == '`') {
        tickCount++
    }
    if (tickCount == 0) return -1
    val delimiter = "`".repeat(tickCount)
    val closeIdx = text.indexOf(delimiter, openIndex + tickCount)
    return if (closeIdx != -1) closeIdx + tickCount else -1
}

private fun findClosingBracket(text: String, openIndex: Int): Int {
    var depth = 0
    var i = openIndex
    while (i < text.length) {
        val c = text[i]
        if (c == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (c == '`') {
            val nextIdx = findInlineCodeClose(text, i)
            if (nextIdx != -1) {
                i = nextIdx
                continue
            }
        }
        if (c == '[') depth++
        else if (c == ']') {
            depth--
            if (depth == 0) return i
        }
        i++
    }
    return -1
}

private fun findClosingParen(text: String, openIndex: Int): Int {
    var depth = 0
    var i = openIndex
    while (i < text.length) {
        val c = text[i]
        if (c == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (c == '(') depth++
        else if (c == ')') {
            depth--
            if (depth == 0) return i
        }
        i++
    }
    return -1
}

private fun extractUrlFromLinkTarget(rawTarget: String): String {
    if (rawTarget.isEmpty()) return ""
    // Support optional title: (https://example.com "title") or (<https://example.com>)
    val cleaned = if (rawTarget.startsWith('<') && rawTarget.contains('>')) {
        rawTarget.substringAfter('<').substringBefore('>').trim()
    } else {
        rawTarget.substringBefore(' ').trim()
    }
    return cleaned
}

private fun findClosingDelimiter(
    text: String,
    startIndex: Int,
    delimiter: String,
    requireWordBoundary: Boolean,
): Int {
    var i = startIndex
    val dLen = delimiter.length
    while (i <= text.length - dLen) {
        val c = text[i]
        if (c == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (c == '`') {
            val nextIdx = findInlineCodeClose(text, i)
            if (nextIdx != -1) {
                i = nextIdx
                continue
            }
        }
        if (text.startsWith(delimiter, i)) {
            val validBoundary = !requireWordBoundary || canCloseUnderscoreEmphasis(text, i + dLen)
            if (validBoundary) return i
        }
        i++
    }
    return -1
}

private fun findClosingSingleEmphasis(text: String, startIndex: Int, marker: Char): Int {
    var i = startIndex
    while (i < text.length) {
        val c = text[i]
        if (c == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (c == '`') {
            val nextIdx = findInlineCodeClose(text, i)
            if (nextIdx != -1) {
                i = nextIdx
                continue
            }
        }
        if (c == marker) {
            val isDouble = (i + 1 < text.length && text[i + 1] == marker)
            if (isDouble) {
                // Skip over bold marker inside italic (e.g. *foo **bar** baz*)
                i += 2
                continue
            }
            val prevNotSpace = !text[i - 1].isWhitespace()
            val boundaryOk = (marker == '*') || canCloseUnderscoreEmphasis(text, i + 1)
            if (prevNotSpace && boundaryOk) return i
        }
        i++
    }
    return -1
}

private fun trimTrailingUrlPunctuation(url: String): String {
    var end = url.length
    while (end > 0) {
        val last = url[end - 1]
        val shouldTrim = when (last) {
            '.', ',', ';', ':', '!', '?', '\'', '"', '。', '，', '；', '！', '？', '、', '）', '》', '】' -> true
            ')' -> {
                val sub = url.substring(0, end)
                sub.count { it == ')' } > sub.count { it == '(' }
            }
            else -> false
        }
        if (!shouldTrim) break
        end--
    }
    return url.substring(0, end)
}

internal fun isSafeExternalUrl(url: String): Boolean {
    val lower = url.trim().lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://")
}

// ---------------------------------------------------------------------------
// Jetpack Compose compact renderer designed for mobile release notes
// ---------------------------------------------------------------------------

private data class MarkdownPalette(
    val textColor: Color,
    val mutedColor: Color,
    val headingColor: Color,
    val accentColor: Color,
    val linkColor: Color,
    val codeBackground: Color,
    val codeTextColor: Color,
    val codeBlockBackground: Color,
    val dividerColor: Color,
    val quoteBarColor: Color,
    val tableHeaderBackground: Color,
    val checkColor: Color,
)

/**
 * Renders GitHub Flavored Markdown with compact typography tuned for mobile screens
 * (especially inside dialogs and release-note cards where oversized headings make scrolling difficult).
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val cs = MaterialTheme.colorScheme
    val sem = LocalSemanticColors.current
    val uriHandler = LocalUriHandler.current

    val palette = remember(cs, sem) {
        MarkdownPalette(
            textColor = cs.onSurface,
            mutedColor = cs.onSurfaceVariant,
            headingColor = cs.onSurface,
            accentColor = sem.info,
            linkColor = sem.info,
            codeBackground = cs.surfaceContainerHigh,
            codeTextColor = cs.onSurface,
            codeBlockBackground = cs.surfaceContainerLow,
            dividerColor = cs.outlineVariant.copy(alpha = 0.55f),
            quoteBarColor = sem.info.copy(alpha = 0.65f),
            tableHeaderBackground = cs.surfaceContainerLow,
            checkColor = sem.success,
        )
    }

    val openUrl: (String) -> Unit = remember(onLinkClick, uriHandler) {
        { url ->
            if (isSafeExternalUrl(url)) {
                if (onLinkClick != null) {
                    onLinkClick(url)
                } else {
                    try {
                        uriHandler.openUri(url)
                    } catch (_: Exception) {
                        // Ignore malformed URLs or missing browser handler
                    }
                }
            }
        }
    }

    MarkdownBlocksColumn(
        blocks = blocks,
        palette = palette,
        openUrl = openUrl,
        modifier = modifier,
    )
}

@Composable
private fun MarkdownBlocksColumn(
    blocks: List<MarkdownBlock>,
    palette: MarkdownPalette,
    openUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    defaultTextColor: Color = palette.textColor,
) {
    val bodyStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.5.sp,
        color = defaultTextColor,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        blocks.forEachIndexed { index, block ->
            if (index > 0) {
                val prev = blocks[index - 1]
                val gap = when {
                    block is MarkdownBlock.Heading -> 6.dp
                    prev is MarkdownBlock.Heading -> 3.dp
                    isListBlock(prev) && isListBlock(block) -> 3.dp
                    block is MarkdownBlock.Divider || prev is MarkdownBlock.Divider -> 4.dp
                    else -> 6.dp
                }
                Spacer(Modifier.height(gap))
            }

            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> TextStyle(
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.headingColor,
                        )

                        2 -> TextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 18.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.headingColor,
                        )

                        3 -> TextStyle(
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.headingColor,
                        )

                        else -> TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.mutedColor,
                        )
                    }
                    MarkdownInlineText(
                        rawText = block.text,
                        style = headingStyle,
                        palette = palette,
                        openUrl = openUrl,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    MarkdownInlineText(
                        rawText = block.text,
                        style = bodyStyle,
                        palette = palette,
                        openUrl = openUrl,
                    )
                }

                is MarkdownBlock.BulletListItem -> {
                    val indentDp = (block.indentLevel * 11).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = indentDp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        val markerText = when (block.checked) {
                            true -> "☑"
                            false -> "☐"
                            null -> when (block.indentLevel) {
                                0 -> "•"
                                1 -> "◦"
                                else -> "▪"
                            }
                        }
                        val markerColor = when (block.checked) {
                            true -> palette.checkColor
                            false -> palette.mutedColor
                            null -> if (block.indentLevel == 0) palette.accentColor.copy(alpha = 0.85f) else palette.mutedColor
                        }
                        Text(
                            text = markerText,
                            style = bodyStyle.copy(
                                color = markerColor,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.width(if (block.checked != null) 16.dp else 11.dp),
                        )
                        MarkdownInlineText(
                            rawText = block.text,
                            style = bodyStyle,
                            palette = palette,
                            openUrl = openUrl,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.OrderedListItem -> {
                    val indentDp = (block.indentLevel * 11).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = indentDp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = bodyStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.mutedColor,
                            ),
                            modifier = Modifier
                                .widthIn(min = 16.dp)
                                .padding(end = 4.dp),
                        )
                        MarkdownInlineText(
                            rawText = block.text,
                            style = bodyStyle,
                            palette = palette,
                            openUrl = openUrl,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.codeBlockBackground,
                        border = BorderStroke(0.5.dp, palette.dividerColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                        ) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language,
                                    style = TextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.mutedColor,
                                    ),
                                    modifier = Modifier.padding(bottom = 3.dp),
                                )
                            }
                            Text(
                                text = block.code,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 15.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.codeTextColor,
                                ),
                            )
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .background(palette.quoteBarColor, RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(8.dp))
                        MarkdownBlocksColumn(
                            blocks = block.blocks,
                            palette = palette,
                            openUrl = openUrl,
                            defaultTextColor = palette.mutedColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    val colCount = maxOf(
                        block.headers.size,
                        block.rows.maxOfOrNull { it.size } ?: 0,
                    )
                    if (colCount > 0) {
                        val cellStyle = TextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = palette.textColor,
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent,
                            border = BorderStroke(0.75.dp, palette.dividerColor),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                Column(
                                    modifier = Modifier.width(IntrinsicSize.Max),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(palette.tableHeaderBackground)
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        for (c in 0 until colCount) {
                                            MarkdownInlineText(
                                                rawText = block.headers.getOrElse(c) { "" },
                                                style = cellStyle.copy(fontWeight = FontWeight.SemiBold),
                                                palette = palette,
                                                openUrl = openUrl,
                                                modifier = Modifier.widthIn(min = 56.dp, max = 180.dp),
                                            )
                                        }
                                    }
                                    block.rows.forEach { row ->
                                        HorizontalDivider(thickness = 0.5.dp, color = palette.dividerColor)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            for (c in 0 until colCount) {
                                                MarkdownInlineText(
                                                    rawText = row.getOrElse(c) { "" },
                                                    style = cellStyle,
                                                    palette = palette,
                                                    openUrl = openUrl,
                                                    modifier = Modifier.widthIn(min = 56.dp, max = 180.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = palette.dividerColor,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private fun isListBlock(block: MarkdownBlock): Boolean =
    block is MarkdownBlock.BulletListItem || block is MarkdownBlock.OrderedListItem

@Composable
private fun MarkdownInlineText(
    rawText: String,
    style: TextStyle,
    palette: MarkdownPalette,
    openUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val inlineNodes = remember(rawText) { parseMarkdownInline(rawText) }
    val annotated = remember(inlineNodes, palette, openUrl) {
        buildMarkdownAnnotatedString(inlineNodes, palette, openUrl)
    }
    Text(
        text = annotated,
        style = style,
        modifier = modifier,
    )
}

private fun buildMarkdownAnnotatedString(
    nodes: List<MarkdownInline>,
    palette: MarkdownPalette,
    openUrl: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    appendInlineNodes(nodes, palette, openUrl)
}

private fun AnnotatedString.Builder.appendInlineNodes(
    nodes: List<MarkdownInline>,
    palette: MarkdownPalette,
    openUrl: (String) -> Unit,
) {
    for (node in nodes) {
        when (node) {
            is MarkdownInline.Text -> append(node.value)

            is MarkdownInline.Bold -> {
                val styleIdx = pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                appendInlineNodes(node.children, palette, openUrl)
                pop(styleIdx)
            }

            is MarkdownInline.Italic -> {
                val styleIdx = pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInlineNodes(node.children, palette, openUrl)
                pop(styleIdx)
            }

            is MarkdownInline.BoldItalic -> {
                val styleIdx = pushStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                    )
                )
                appendInlineNodes(node.children, palette, openUrl)
                pop(styleIdx)
            }

            is MarkdownInline.Strikethrough -> {
                val styleIdx = pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                appendInlineNodes(node.children, palette, openUrl)
                pop(styleIdx)
            }

            is MarkdownInline.Code -> {
                val styleIdx = pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        background = palette.codeBackground,
                        color = palette.codeTextColor,
                    )
                )
                append(node.value)
                pop(styleIdx)
            }

            is MarkdownInline.Link -> {
                if (isSafeExternalUrl(node.url)) {
                    val linkIdx = pushLink(
                        LinkAnnotation.Url(
                            url = node.url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = palette.linkColor,
                                    textDecoration = TextDecoration.Underline,
                                )
                            ),
                            linkInteractionListener = { openUrl(node.url) },
                        )
                    )
                    appendInlineNodes(node.children, palette, openUrl)
                    pop(linkIdx)
                } else {
                    appendInlineNodes(node.children, palette, openUrl)
                }
            }
        }
    }
}
