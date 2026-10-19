package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

@Composable
internal actual fun DocumentEditMenu(commands: NativeDocumentInputCommands, rect: Rect?, hasSelection: Boolean, onDismiss: () -> Unit, onAction: (NativeDocumentInputAction) -> Unit) =
    PopupDocumentEditMenu(rect, hasSelection, onDismiss, onAction)

@Composable
internal actual fun DocumentSelectionHandleIcon(isLeft: Boolean, modifier: Modifier) = StandardSelectionHandleIcon(isLeft, modifier.size(24.dp))
