package dev.methode.editor.compose

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import dev.methode.editor.core.Bold
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.Link
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.TextNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChipRenderingTest {
    private val content = listOf(
        TextNode("ab", listOf(Bold, Link("https://example.com"))),
        ChipNode(NodeId("chip"), "long label"),
        TextNode("cd", listOf(Bold)),
    )

    @Test
    fun documentLayoutUsesOneCharacterPerChip() {
        val text = markedText(content, null)
        assertEquals("ab\uFFFCcd", text.text)
        assertEquals(5, text.length)
    }

    @Test
    fun transformationPreservesFormattingAndMapsCustomRendererLength() {
        val source = editableMarkedText(content)
        val result = chipVisualTransformation(content) { AnnotatedString("XYZ") }.filter(source)
        assertEquals("abXYZcd", result.text.text)
        assertTrue(result.text.spanStyles.any { it.start == 0 && it.end == 2 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(result.text.spanStyles.any { it.start == 5 && it.end == 7 && it.item.fontWeight == FontWeight.Bold })
        assertEquals("https://example.com", result.text.getStringAnnotations("URL", 0, 2).single().item)
        assertEquals(2, result.offsetMapping.originalToTransformed(2))
        assertEquals(5, result.offsetMapping.originalToTransformed(3))
        assertEquals(3, result.offsetMapping.transformedToOriginal(5))
        assertEquals(5, result.offsetMapping.transformedToOriginal(7))
    }
}
