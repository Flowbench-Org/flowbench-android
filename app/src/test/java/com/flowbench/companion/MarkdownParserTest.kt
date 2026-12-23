package com.flowbench.companion

import com.flowbench.companion.ui.components.MarkdownBlock
import com.flowbench.companion.ui.components.MarkdownInline
import com.flowbench.companion.ui.components.isSafeExternalUrl
import com.flowbench.companion.ui.components.parseMarkdownBlocks
import com.flowbench.companion.ui.components.parseMarkdownInline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parseMarkdownBlocks_parsesRealGitHubReleaseNotes() {
        val md = """
            ## FlowBench Android v1.0.1

            In-app GitHub Releases updater & F-Droid distribution readiness release.

            ---

            ### 🇨🇳 更新内容

            - **应用内 GitHub Releases 更新（`github` 分发版）**：
              - 在 **设置 → 软件更新** 中支持手动检查更新。
              - 自动进行**文件大小与 SHA-256 完整性校验**。
            - **F-Droid / IzzyOnDroid 上架准备**：
              - 新增 **`github`** 与 **`fdroid`** 两个分发渠道。

            ### 🔐 Verification / 文件校验

            - **APK SHA-256**: `caf93d45c5d58a1dd27f5d77c097b64d9d299ee9b2ba3bf5224918c7d0f03a0c`
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)

        assertEquals(MarkdownBlock.Heading(2, "FlowBench Android v1.0.1"), blocks[0])
        assertEquals(
            MarkdownBlock.Paragraph("In-app GitHub Releases updater & F-Droid distribution readiness release."),
            blocks[1],
        )
        assertEquals(MarkdownBlock.Divider, blocks[2])
        assertEquals(MarkdownBlock.Heading(3, "🇨🇳 更新内容"), blocks[3])

        val bulletItems = blocks.filterIsInstance<MarkdownBlock.BulletListItem>()
        assertEquals(6, bulletItems.size)
        assertEquals(0, bulletItems[0].indentLevel)
        assertEquals(1, bulletItems[1].indentLevel)
        assertEquals(1, bulletItems[2].indentLevel)
        assertEquals(0, bulletItems[3].indentLevel)
        assertEquals(1, bulletItems[4].indentLevel)
        assertEquals(0, bulletItems[5].indentLevel)
        assertNull(bulletItems[0].checked)
    }

    @Test
    fun parseMarkdownBlocks_handlesHeadingsCodeBlocksQuotesListsAndTables() {
        val md = """
            <!-- hidden release comment -->
            # Top Title ###
            ### C# Support

            > Note with **emphasis**
            > - Quoted item

            1. First step
               continued on next line
            2. Second step

            - [x] Done task
            - [ ] Pending task

            ```kotlin
            val raw = "**not bold**"
            # not a heading
            ```

            | Flavor | Updater |
            | --- | :---: |
            | `github` | Enabled |
            | `fdroid` | Disabled |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(MarkdownBlock.Heading(1, "Top Title"), blocks[0])
        assertEquals(MarkdownBlock.Heading(3, "C# Support"), blocks[1])

        val quote = blocks[2] as MarkdownBlock.Blockquote
        assertEquals(2, quote.blocks.size)
        assertEquals(MarkdownBlock.Paragraph("Note with **emphasis**"), quote.blocks[0])
        assertEquals(MarkdownBlock.BulletListItem(0, "Quoted item"), quote.blocks[1])

        val ord1 = blocks[3] as MarkdownBlock.OrderedListItem
        assertEquals("1", ord1.number)
        assertEquals("First step continued on next line", ord1.text)

        val ord2 = blocks[4] as MarkdownBlock.OrderedListItem
        assertEquals("2", ord2.number)
        assertEquals("Second step", ord2.text)

        val task1 = blocks[5] as MarkdownBlock.BulletListItem
        assertEquals(true, task1.checked)
        assertEquals("Done task", task1.text)

        val task2 = blocks[6] as MarkdownBlock.BulletListItem
        assertEquals(false, task2.checked)
        assertEquals("Pending task", task2.text)

        val code = blocks[7] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("val raw = \"**not bold**\"\n# not a heading", code.code)

        val table = blocks[8] as MarkdownBlock.Table
        assertEquals(listOf("Flavor", "Updater"), table.headers)
        assertEquals(
            listOf(listOf("`github`", "Enabled"), listOf("`fdroid`", "Disabled")),
            table.rows,
        )
    }

    @Test
    fun parseMarkdownInline_handlesNestedFormattingChineseBoldAndLinks() {
        // Bold inside link (from release-notes-v1.0.0.md)
        val linkNodes = parseMarkdownInline(
            "App for [**FlowBench Desktop**](https://github.com/Flowbench-Org/FlowBench)."
        )
        assertEquals(
            listOf(
                MarkdownInline.Text("App for "),
                MarkdownInline.Link(
                    url = "https://github.com/Flowbench-Org/FlowBench",
                    children = listOf(
                        MarkdownInline.Bold(listOf(MarkdownInline.Text("FlowBench Desktop")))
                    ),
                ),
                MarkdownInline.Text("."),
            ),
            linkNodes,
        )

        // Inline code inside bold (from release-notes-v1.0.1.md)
        val boldCodeNodes = parseMarkdownInline("新增 **`github`** 与自动进行**文件大小与 SHA-256 完整性校验**。")
        assertEquals(
            listOf(
                MarkdownInline.Text("新增 "),
                MarkdownInline.Bold(listOf(MarkdownInline.Code("github"))),
                MarkdownInline.Text(" 与自动进行"),
                MarkdownInline.Bold(listOf(MarkdownInline.Text("文件大小与 SHA-256 完整性校验"))),
                MarkdownInline.Text("。"),
            ),
            boldCodeNodes,
        )
    }

    @Test
    fun parseMarkdownInline_preservesSnakeCaseEscapesAndAutoLinks() {
        // Intraword underscores must NOT turn into italics
        val snakeNodes = parseMarkdownInline("Set ENABLE_IN_APP_UPDATER and browser_download_url")
        assertEquals(
            listOf(MarkdownInline.Text("Set ENABLE_IN_APP_UPDATER and browser_download_url")),
            snakeNodes,
        )

        // Multiplication with spaces must NOT turn into italics
        val mathNodes = parseMarkdownInline("Rate = 2 * 3 * 4")
        assertEquals(listOf(MarkdownInline.Text("Rate = 2 * 3 * 4")), mathNodes)

        // Italic, strikethrough, bold+italic, escapes, br
        val richNodes = parseMarkdownInline("*em* ~~old~~ ***both*** \\*lit\\*<br/>next")
        assertEquals(
            listOf(
                MarkdownInline.Italic(listOf(MarkdownInline.Text("em"))),
                MarkdownInline.Text(" "),
                MarkdownInline.Strikethrough(listOf(MarkdownInline.Text("old"))),
                MarkdownInline.Text(" "),
                MarkdownInline.BoldItalic(listOf(MarkdownInline.Text("both"))),
                MarkdownInline.Text(" *lit*\nnext"),
            ),
            richNodes,
        )

        // Bare URL with trailing punctuation
        val urlNodes = parseMarkdownInline("See https://github.com/Flowbench-Org/flowbench-android/releases.")
        assertEquals(
            listOf(
                MarkdownInline.Text("See "),
                MarkdownInline.Link(
                    url = "https://github.com/Flowbench-Org/flowbench-android/releases",
                    children = listOf(
                        MarkdownInline.Text("https://github.com/Flowbench-Org/flowbench-android/releases")
                    ),
                ),
                MarkdownInline.Text("."),
            ),
            urlNodes,
        )

        // Image renders alt text cleanly
        val imgNodes = parseMarkdownInline("Preview: ![Screenshot](https://example.com/a.png)")
        assertEquals(listOf(MarkdownInline.Text("Preview: Screenshot")), imgNodes)
    }

    @Test
    fun parseMarkdownInline_handlesMalformedMarkersAndUnsafeUrlsSafely() {
        val unclosed = parseMarkdownInline("**unclosed *marker `code [link](oops")
        assertTrue(unclosed.isNotEmpty())

        assertTrue(isSafeExternalUrl("https://github.com/Flowbench-Org/flowbench-android"))
        assertTrue(isSafeExternalUrl("http://example.com"))
        assertFalse(isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(isSafeExternalUrl("file:///etc/passwd"))
        assertFalse(isSafeExternalUrl(""))
    }
}
