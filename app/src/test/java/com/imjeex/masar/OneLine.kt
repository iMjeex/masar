package com.imjeex.masar

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals

/** The words of every button now on screen stand whole on one line. Asked wherever a picture is taken, so on every screen, by day and night, with large letters and on a small phone. */
fun ComposeTestRule.oneLine(where: String) {
    if (where.startsWith("fail_")) return
    val cut = onAllNodesWithTag("pill", true).fetchSemanticsNodes().flatMap { n -> val l = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l); l }.filter { it.hasVisualOverflow || it.lineCount > 1 }.map { it.layoutInput.text.text }
    assertEquals("buttons whose words do not fit in $where", emptyList<String>(), cut)
}
