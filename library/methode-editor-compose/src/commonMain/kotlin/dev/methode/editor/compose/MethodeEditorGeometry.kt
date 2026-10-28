package dev.methode.editor.compose

import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.TextPosition

/**
 * Text layout supplied by block renderers to the document surface. Custom
 * renderers should attach [modifier] to their text and pass their BasicText
 * `onTextLayout` result to [onTextLayout]. Offsets must match the host text,
 * with one U+FFFC character for each inline atom.
 */
public class MethodeEditorGeometry internal constructor() {
    private data class Entry(
        var layout: TextLayoutResult? = null,
        var coordinates: LayoutCoordinates? = null,
        var windowBounds: Rect? = null,
    )

    private val entries = LinkedHashMap<NodeId, Entry>()
    private var revisionState by mutableStateOf(0)
    internal val revision: Int get() = revisionState

    /** Returns a modifier that records the host layout coordinates for hit testing. */
    public fun modifier(id: NodeId): Modifier = Modifier.onGloballyPositioned { coordinates ->
        val entry = entries.getOrPut(id, ::Entry)
        val bounds = coordinates.boundsInWindow()
        val changed = entry.windowBounds != bounds || entry.coordinates?.size != coordinates.size
        entry.coordinates = coordinates
        entry.windowBounds = bounds
        if (changed) revisionState++
    }

    /** Records the text layout for a host after it is measured. */
    public fun onTextLayout(id: NodeId, layout: TextLayoutResult) {
        val entry = entries.getOrPut(id, ::Entry)
        val previous = entry.layout
        entry.layout = layout
        if (previous == null || previous.layoutInput != layout.layoutInput || previous.size != layout.size) revisionState++
    }

    /** Removes layout and coordinate information for a host. */
    public fun forget(id: NodeId) {
        if (entries.remove(id) != null) revisionState++
    }

    internal fun layout(id: NodeId): TextLayoutResult? = entries[id]?.layout

    internal fun boundsInWindow(id: NodeId): Rect? = entries[id]?.coordinates
        ?.takeIf { it.isAttached }
        ?.boundsInWindow()

    /** Returns the caret rectangle in window coordinates, or null if layout is unavailable. */
    public fun caretRectInWindow(position: TextPosition): Rect? {
        val entry = entries[position.parentId] ?: return null
        val coordinates = entry.coordinates?.takeIf { it.isAttached } ?: return null
        val layout = entry.layout ?: return null
        val cursor = layout.getCursorRect(position.offset.coerceIn(0, layout.layoutInput.text.length))
        val topLeft = coordinates.localToWindow(cursor.topLeft)
        val bottomRight = coordinates.localToWindow(cursor.bottomRight)
        return Rect(topLeft, bottomRight)
    }

    /** Hit-tests a window position against visible text hosts, optionally using the nearest host. */
    public fun positionAt(windowPosition: Offset, allowNearest: Boolean = true): TextPosition? = entries
        .mapNotNull { (id, entry) ->
            val coordinates = entry.coordinates?.takeIf { it.isAttached } ?: return@mapNotNull null
            val layout = entry.layout ?: return@mapNotNull null
            val bounds = coordinates.boundsInWindow()
            val inside = windowPosition.x in bounds.left..bounds.right && windowPosition.y in bounds.top..bounds.bottom
            if (!allowNearest && !inside) return@mapNotNull null
            val x = windowPosition.x.coerceIn(bounds.left, bounds.right)
            val y = windowPosition.y.coerceIn(bounds.top, bounds.bottom)
            val local = coordinates.windowToLocal(Offset(x, y))
            val dx = windowPosition.x - x
            val dy = windowPosition.y - y
            (dx * dx + dy * dy) to TextPosition(id, safeOffset(layout, local))
        }
        .minByOrNull { it.first }
        ?.second

    private fun safeOffset(layout: TextLayoutResult, local: Offset): Int {
        val text = layout.layoutInput.text.text
        val offset = layout.getOffsetForPosition(local).coerceIn(0, text.length)
        if (offset == 0 || offset == text.length ||
            !(text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate())
        ) return offset
        val before = layout.getCursorRect(offset - 1).left
        val after = layout.getCursorRect(offset + 1).left
        return if (kotlin.math.abs(local.x - before) <= kotlin.math.abs(local.x - after)) offset - 1 else offset + 1
    }

    internal fun retain(ids: Set<NodeId>) {
        if (entries.keys.retainAll(ids)) revisionState++
    }
}

/** Layout and hit-test registry for text hosts mounted in the document viewport. */
public typealias DocumentLayoutRegistry = MethodeEditorGeometry
