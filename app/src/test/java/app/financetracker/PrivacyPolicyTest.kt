package app.financetracker

import app.financetracker.ui.settings.PolicyBlock
import app.financetracker.ui.settings.inlineMarkdown
import app.financetracker.ui.settings.parsePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyPolicyTest {

    @Test
    fun parsesHeadingsParagraphsAndBullets() {
        val blocks = parsePolicy(
            """
            # Title

            Intro line one
            line two.

            ## Section

            - first item
              continued here
            - second item
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                PolicyBlock.Paragraph("Intro line one line two."),
                PolicyBlock.Heading("Section"),
                PolicyBlock.Bullets(listOf("first item continued here", "second item")),
            ),
            blocks,
        )
    }

    @Test
    fun boldSpansLoseTheirMarkers() {
        val text = inlineMarkdown("Use **Settings → Erase All Data** now")
        assertEquals("Use Settings → Erase All Data now", text.text)
        assertEquals(1, text.spanStyles.size)
    }

    /** The shipped policy: the app shows this file, so it must keep parsing cleanly. */
    @Test
    fun realPolicyParses() {
        val file = listOf(File("../PRIVACY.md"), File("PRIVACY.md")).first { it.exists() }
        val blocks = parsePolicy(file.readText())
        val headings = blocks.filterIsInstance<PolicyBlock.Heading>().map { it.text }
        assertTrue("Permissions" in headings)
        assertTrue("Contact" in headings)
        val text = blocks.joinToString("\n") { it.toString() }
        assertFalse("Markdown markers left over", text.contains("## ") || text.contains("\n- "))
    }
}
