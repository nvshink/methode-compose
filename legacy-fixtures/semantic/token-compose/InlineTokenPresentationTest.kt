package dev.methode.token.compose

import androidx.compose.ui.text.TextRange
import dev.methode.token.core.MarkdownLinkTokenCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class InlineTokenPresentationTest {
    private val codec = MarkdownLinkTokenCodec(setOf("ref"))

    @Test
    fun `project visual text replaces token source with label`() {
        val source = "Open [UserService](ref://class/UserService) now."

        val projected = InlineTokenPresentation.projectVisualText(source, codec)

        assertEquals("Open UserService now.", projected)
    }

    @Test
    fun `normalize source leaves canonical markdown unchanged`() {
        val source = "Open [UserService](ref://class/UserService) now."

        val normalized = InlineTokenPresentation.normalizeSource(source, codec)

        assertEquals(source, normalized)
    }

    @Test
    fun `project visual text leaves unsupported markdown untouched`() {
        val source = "Open [site](https://example.com) now."

        val projected = InlineTokenPresentation.projectVisualText(source, codec)

        assertEquals(source, projected)
    }

    @Test
    fun `tokenAtProjectedIndex resolves token from projected label range`() {
        val source = "Open [UserService](ref://class/UserService) now."

        val token = InlineTokenPresentation.tokenAtProjectedIndex(source, codec, projectedIndex = 7)

        assertEquals("UserService", token?.label)
    }

    @Test
    fun `tokenAtProjectedIndex returns null outside token label`() {
        val source = "Open [UserService](ref://class/UserService) now."

        val token = InlineTokenPresentation.tokenAtProjectedIndex(source, codec, projectedIndex = 2)

        assertNull(token)
    }

    @Test
    fun `projection ranges keep raw token span for output mapping`() {
        val source = "Open [UserService](ref://class/UserService) now."

        val projection = InlineTokenPresentation.projectedTokenRanges(source, codec)

        assertFalse(projection.isEmpty())
        assertEquals("[UserService](ref://class/UserService)", source.substring(projection.single().sourceStart, projection.single().sourceEndExclusive))
        assertEquals(5, projection.single().projectedStart)
        assertEquals(16, projection.single().projectedEndExclusive)
    }

    @Test
    fun `atomic delete removes entire token on partial deletion`() {
        val original = "Open [UserService](ref://class/UserService) now."
        val current = "Open [UserServce](ref://class/UserService) now."

        val corrected = InlineTokenPresentation.applyAtomicDelete(
            originalText = original,
            currentText = current,
            originalChanges = listOf(TextRange(14, 15)),
            codec = codec,
        )

        assertEquals("Open  now.", corrected)
    }

    @Test
    fun `atomic delete ignores insertions`() {
        val original = "Open [UserService](ref://class/UserService) now."
        val current = "Open [UserServiceX](ref://class/UserService) now."

        val corrected = InlineTokenPresentation.applyAtomicDelete(
            originalText = original,
            currentText = current,
            originalChanges = listOf(TextRange(17, 17)),
            codec = codec,
        )

        assertEquals(current, corrected)
    }
}
