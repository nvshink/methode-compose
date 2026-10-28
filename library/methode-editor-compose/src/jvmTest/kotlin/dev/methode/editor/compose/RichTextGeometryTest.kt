@file:OptIn(ExperimentalMethodeRichTextApi::class)

package dev.methode.editor.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.NodeId
import kotlin.test.*

class RichTextGeometryTest {
    private fun geometry(text: String, width: Int, chipWidth: Int, direction: TextDirection = TextDirection.Ltr): RichTextFieldGeometry {
        val offset = text.indexOf('\uFFFC')
        val measured = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr).measure(
            AnnotatedString(text), TextStyle(fontSize = 20.sp, textDirection = direction),
            placeholders = listOf(AnnotatedString.Range(Placeholder(chipWidth.sp, 30.sp, PlaceholderVerticalAlign.Center), offset, offset + 1)),
            constraints = Constraints(maxWidth = width),
        )
        return RichTextFieldGeometry(measured, listOf(RichChipPosition(offset, ChipNode(NodeId("chip"), "with icon"))))
    }

    @Test fun declaredWidthChangesWrappingAndCaretMatchesBothChipEdges() {
        val small = geometry("prefix \uFFFC suffix", 160, 30)
        val wide = geometry("prefix \uFFFC suffix", 160, 110)
        val smallRect = assertNotNull(small.layout.placeholderRects.single())
        val rect = assertNotNull(wide.layout.placeholderRects.single())
        assertEquals(110f, rect.width, 0.5f)
        assertEquals(30f, rect.height, 0.5f)
        assertTrue(rect.top > smallRect.top, "The actual chip width must move it to the next line")
        assertEquals(rect.left, wide.caret(7).left, 0.5f)
        assertEquals(rect.right, wide.caret(8).left, 0.5f)
        assertEquals(7, wide.offsetAt(Offset(rect.left + 1, rect.center.y)))
        assertEquals(8, wide.offsetAt(Offset(rect.right - 1, rect.center.y)))
    }

    @Test fun rtlHitTestingAndCursorUseTheSamePlaceholderRectangle() {
        val geometry = geometry("שלום \uFFFC עולם", 300, 80, TextDirection.Rtl)
        val rect = assertNotNull(geometry.layout.placeholderRects.single())
        assertEquals(6, geometry.offsetAt(Offset(rect.left + 1, rect.center.y)))
        assertEquals(5, geometry.offsetAt(Offset(rect.right - 1, rect.center.y)))
        assertEquals(rect.right, geometry.caret(5).left, 0.5f)
        assertEquals(rect.left, geometry.caret(6).left, 0.5f)
    }

    @Test fun navigationTreatsComplexCharactersAndChipsAsAtomicBoundaries() {
        for (cluster in listOf("e\u0301", "👩‍💻", "🇫🇷", "👍🏽", "😀")) {
            val text = "\uFFFC${cluster}\uFFFC"
            assertEquals(1, richNextBoundary(text, 0))
            assertEquals(1 + cluster.length, richNextBoundary(text, 1), cluster)
            assertEquals(1, richPreviousBoundary(text, 1 + cluster.length), cluster)
            assertEquals(1 + cluster.length, richPreviousBoundary(text, text.length))
        }
    }
}
