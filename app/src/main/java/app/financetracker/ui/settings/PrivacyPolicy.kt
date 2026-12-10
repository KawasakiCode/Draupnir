package app.financetracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.financetracker.ui.design.AppScreen
import app.financetracker.ui.theme.AppTheme

/** The parts of Markdown that PRIVACY.md uses. */
internal sealed interface PolicyBlock {
    data class Heading(val text: String) : PolicyBlock
    data class Paragraph(val text: String) : PolicyBlock
    data class Bullets(val items: List<String>) : PolicyBlock
}

/**
 * Splits the policy into blocks: "## " headings, "- " bullet lists (continuation lines
 * indented) and paragraphs. The top-level "# " title is dropped; the screen shows its own.
 */
internal fun parsePolicy(markdown: String): List<PolicyBlock> =
    markdown.replace("\r\n", "\n").split(Regex("\n\\s*\n")).mapNotNull { raw ->
        val block = raw.trim()
        when {
            block.isEmpty() || block.startsWith("# ") -> null
            block.startsWith("## ") -> PolicyBlock.Heading(block.removePrefix("## ").trim())
            block.startsWith("- ") -> PolicyBlock.Bullets(
                block.split(Regex("\n(?=- )")).map { item ->
                    item.removePrefix("- ").lines().joinToString(" ") { it.trim() }
                },
            )
            else -> PolicyBlock.Paragraph(block.lines().joinToString(" ") { it.trim() })
        }
    }

/** Turns **bold** spans into bold text; everything else stays as written. */
internal fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
    }
}

/** Shows PRIVACY.md, which the build copies into the app's assets. */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val blocks = remember {
        parsePolicy(context.assets.open("PRIVACY.md").bufferedReader().use { it.readText() })
    }
    val c = AppTheme.colors

    AppScreen(title = "Privacy Policy", onBack = onBack, spacing = 12.dp) {
        items(blocks.size) { i ->
            SelectionContainer {
                when (val block = blocks[i]) {
                    is PolicyBlock.Heading -> Text(
                        block.text,
                        style = AppTheme.type.title3,
                        color = c.label,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                    )
                    is PolicyBlock.Paragraph -> Text(
                        inlineMarkdown(block.text),
                        style = AppTheme.type.body,
                        color = c.label,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    is PolicyBlock.Bullets -> Column(
                        Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        block.items.forEach { item ->
                            Row {
                                Text("•", style = AppTheme.type.body, color = c.secondaryLabel, modifier = Modifier.width(18.dp))
                                Text(inlineMarkdown(item), style = AppTheme.type.body, color = c.label)
                            }
                        }
                    }
                }
            }
        }
    }
}
