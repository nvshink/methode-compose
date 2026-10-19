package dev.methode.editor.compose

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.size

@Composable
internal actual fun DocumentEditMenu(commands: NativeDocumentInputCommands, rect: Rect?, hasSelection: Boolean, onDismiss: () -> Unit, onAction: (NativeDocumentInputAction) -> Unit) {
    val view = LocalView.current
    val latestRect by rememberUpdatedState(rect)
    val selected by rememberUpdatedState(hasSelection)
    val dismiss by rememberUpdatedState(onDismiss)
    val action by rememberUpdatedState(onAction)
    var mode by remember { mutableStateOf<ActionMode?>(null) }
    DisposableEffect(view, rect != null) {
        if (rect != null) {
            mode = view.startActionMode(object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean { populate(menu); return true }
                override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean { menu.clear(); populate(menu); return true }
                private fun populate(menu: Menu) {
                    if (selected) {
                        menu.add(0, android.R.id.cut, 0, android.R.string.cut).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                        menu.add(0, android.R.id.copy, 1, android.R.string.copy).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    }
                    menu.add(0, android.R.id.paste, 2, android.R.string.paste).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    menu.add(0, android.R.id.selectAll, 3, android.R.string.selectAll).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                }
                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    val command = when (item.itemId) {
                        android.R.id.copy -> NativeDocumentInputAction.Copy
                        android.R.id.cut -> NativeDocumentInputAction.Cut
                        android.R.id.paste -> NativeDocumentInputAction.Paste
                        android.R.id.selectAll -> NativeDocumentInputAction.SelectAll
                        else -> return false
                    }
                    action(command)
                    mode.finish()
                    return true
                }
                override fun onDestroyActionMode(mode: ActionMode) { dismiss() }
                override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
                    val location = IntArray(2)
                    view.getLocationInWindow(location)
                    latestRect?.let { outRect.set(it.left.toInt() - location[0], it.top.toInt() - location[1],
                        it.right.toInt() - location[0], it.bottom.toInt() - location[1]) }
                }
            }, ActionMode.TYPE_FLOATING)
        }
        onDispose { mode?.finish(); mode = null }
    }
    LaunchedEffect(rect, hasSelection) { mode?.invalidate(); mode?.invalidateContentRect() }
}

@Composable
internal actual fun DocumentSelectionHandleIcon(isLeft: Boolean, modifier: Modifier) {
    val context = LocalView.current.context
    val color = LocalTextSelectionColors.current.handleColor
    val density = LocalDensity.current
    val drawable = remember(context, isLeft) {
        val attributes = context.obtainStyledAttributes(intArrayOf(
            if (isLeft) android.R.attr.textSelectHandleLeft else android.R.attr.textSelectHandleRight,
            android.R.attr.textSelectHandle,
        ))
        try { (attributes.getDrawable(0) ?: attributes.getDrawable(1))?.mutate() } finally { attributes.recycle() }
    }
    if (drawable == null || drawable.intrinsicWidth <= 0 || drawable.intrinsicHeight <= 0) return
    val iconWidth = with(density) { drawable.intrinsicWidth.toDp() }
    val iconHeight = with(density) { drawable.intrinsicHeight.toDp() }
    Canvas(modifier.size(iconWidth, iconHeight)) {
        drawable.setTint(color.toArgb())
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }
}
