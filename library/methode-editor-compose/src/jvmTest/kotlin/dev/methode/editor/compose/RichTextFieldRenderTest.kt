@file:OptIn(ExperimentalMethodeRichTextApi::class)

package dev.methode.editor.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import dev.methode.editor.core.*
import java.io.File
import kotlin.test.*

class RichTextFieldRenderTest {
    @Test fun realComposableIsMeasuredInsideTheSamePlaceholderUsedByTheField() {
        var measured = IntSize.Zero
        var layout: TextLayoutResult? = null
        var context: InlineElementContext? = null
        val scene = ImageComposeScene(360, 180) {
            val state = rememberMethodeRichTextFieldState(listOf(
                TextNode("Compose content with "), ChipNode(NodeId("chip"), "Mila"),
                TextNode(" and wrapping text.\nBold", listOf(Bold)), TextNode(" • שלום עולם"),
            ))
            remember(state) { state.setSelection(TextRange(21, 22)) }
            MethodeRichTextField(state,
                Modifier.width(240.dp).background(Color.White).padding(8.dp),
                textStyle = TextStyle(fontSize = 18.sp, color = Color.Black),
                minLines = 3, maxLines = 5,
                inlineContent = richTextInlineContent {
                    chip(MethodeInlineElementSize(96.sp, 30.sp)) { chip, display ->
                        context = display
                        Box(Modifier.fillMaxSize().onSizeChanged { measured = it }
                            .background(if (display.selected) Color(0xFFB5D9FF) else Color.LightGray, RoundedCornerShape(12.dp))
                            .padding(5.dp)) { BasicText("● ${chip.label}", style = TextStyle(fontSize = 16.sp)) }
                    }
                }, onTextLayout = { layout = it },
            )
        }
        try {
            repeat(3) { scene.render(it * 16_000_000L).close() }
            assertEquals(IntSize(96, 30), measured)
            val placeholder = assertNotNull(assertNotNull(layout).placeholderRects.single())
            assertEquals(measured.width.toFloat(), placeholder.width, 0.5f)
            assertEquals(measured.height.toFloat(), placeholder.height, 0.5f)
            assertTrue(assertNotNull(context).selected)
            assertTrue(assertNotNull(layout).lineCount >= 3)
            val output = File("build/reports/rich-text-field/prototype.png")
            output.parentFile.mkdirs()
            scene.render(64_000_000L).use { image -> image.encodeToData()?.use { output.writeBytes(it.bytes) } }
        } finally { scene.close() }
    }
}
