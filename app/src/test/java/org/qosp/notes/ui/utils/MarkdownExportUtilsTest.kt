package org.qosp.notes.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.qosp.notes.data.model.Note
import org.qosp.notes.data.model.NoteTask

class MarkdownExportUtilsTest {

    @Test
    fun `plain note gets the title as a heading`() {
        val note = Note(title = "Groceries", content = "Milk and eggs")
        assertEquals("# Groceries\n\nMilk and eggs\n", note.toMarkdownDocument())
    }

    @Test
    fun `markdown body is kept as it is`() {
        val body = "## Section\n\n- one\n- two\n\n```kotlin\nval x = 1\n```\n\n" +
            "**bold** and [a link](https://example.com)"
        val note = Note(title = "Notes", content = body, isMarkdownEnabled = true)
        assertEquals("# Notes\n\n$body\n", note.toMarkdownDocument())
    }

    @Test
    fun `task list is written as markdown tasks`() {
        val note = Note(
            title = "Todo",
            isList = true,
            taskList = listOf(
                NoteTask(0, "Buy milk", false),
                NoteTask(1, "Call mum ", true),
            ),
        )
        assertEquals("# Todo\n\n- [ ] Buy milk\n- [x] Call mum\n", note.toMarkdownDocument())
    }

    @Test
    fun `note without a title has no heading`() {
        val note = Note(title = "  ", content = "Just a body")
        assertEquals("Just a body\n", note.toMarkdownDocument())
    }

    @Test
    fun `note without a body has only the heading`() {
        assertEquals("# Title only\n", Note(title = "Title only").toMarkdownDocument())
    }

    @Test
    fun `line breaks in the title are folded into the heading`() {
        val note = Note(title = "First line\nsecond line", content = "Body")
        assertEquals("# First line second line\n\nBody\n", note.toMarkdownDocument())
    }

    @Test
    fun `file name comes from the title`() {
        assertEquals("Groceries.md", Note(title = "Groceries").markdownFileName("Untitled"))
    }

    @Test
    fun `characters not allowed in file names are replaced`() {
        val note = Note(title = "a/b\\c:d*e?f\"g<h>i|j")
        assertEquals("a_b_c_d_e_f_g_h_i_j.md", note.markdownFileName("Untitled"))
    }

    @Test
    fun `control characters and line breaks are removed from file names`() {
        val note = Note(title = "  Line one\nLine\ttwo\u0000 ")
        assertEquals("Line one Line two_.md", note.markdownFileName("Untitled"))
    }

    @Test
    fun `leading dots are removed so the file is not hidden`() {
        assertEquals("config.md", Note(title = "..config").markdownFileName("Untitled"))
    }

    @Test
    fun `unicode titles are kept`() {
        assertEquals("Café 日本語 🎉.md", Note(title = "Café 日本語 🎉").markdownFileName("Untitled"))
    }

    @Test
    fun `blank title falls back to the given name`() {
        assertEquals("Untitled.md", Note(title = "   ").markdownFileName("Untitled"))
        assertEquals("Untitled.md", Note(title = "...").markdownFileName("Untitled"))
    }

    @Test
    fun `long titles are cut to fit the file name limit`() {
        val name = Note(title = "日".repeat(200)).markdownFileName("Untitled")
        assertTrue(name.endsWith(".md"))
        assertTrue(name.toByteArray(Charsets.UTF_8).size <= 255)
        assertEquals("日".repeat(84) + ".md", name)
    }

    @Test
    fun `surrogate pairs are not split when cutting long titles`() {
        val name = Note(title = "🎉".repeat(100)).markdownFileName("Untitled")
        assertEquals("🎉".repeat(63) + ".md", name)
    }
}
