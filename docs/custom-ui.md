# Custom UI

The editor has three layers:

```text
EditorSession → EditorTextController → single-host UI
              └→ DocumentInputController → MethodeTextField
```

## Ready-made Compose surface

```kotlin
@Composable
fun DocumentScreen(document: RichTextDocument) {
    val state = rememberMethodeTextFieldState(document)
    MethodeTextField(state)
}
```

`MethodeTextField` and `MethodeBasicTextField` use the Foundation-only implementation in `methode-editor-compose`. The application supplies its toolbar, menus and Material theme.

## Document context menu

By default, `MethodeTextField` opens the platform's system context menu. Supply the `contextMenu` slot to replace it completely with your own Compose UI:

```kotlin
MethodeTextField(state, contextMenu = { menu ->
    Popup(onDismissRequest = menu::dismiss) {
        Column {
            if (menu.hasSelection) {
                TextButton(onClick = { menu.performAction(MethodeEditorContextMenuAction.Copy) }) {
                    Text("Copy")
                }
                TextButton(onClick = { menu.performAction(MethodeEditorContextMenuAction.Cut) }) {
                    Text("Cut")
                }
            }
            TextButton(onClick = { menu.performAction(MethodeEditorContextMenuAction.Paste) }) {
                Text("Paste")
            }
            TextButton(onClick = { menu.performAction(MethodeEditorContextMenuAction.SelectAll) }) {
                Text("Select all")
            }
        }
    }
})
```

`menu.anchorBounds` identifies the invocation rectangle in Compose window coordinates. `performAction` performs an editor action and closes the menu; `dismiss` only closes it. The system menu is not opened when the slot is supplied.

## Custom single-host UI without the default renderer

```kotlin
val controller = EditorTextController(session)
val host = controller.host(hostId)

controller.applyTextChange(
    id = hostId,
    text = widgetText,
    selection = EditorTextRange(selectionStart, selectionEnd),
    composing = isComposing,
)
```

Subscribe using `controller.subscribe { ... }`, display `controller.hosts`, and send structural or formatting commands through `controller.dispatch(...)`. A null result from `applyTextChange` means the change remains in IME composition and has not yet entered the canonical document.

`EditorTextController` does not own focus, layout, viewport or widget lifecycle. Call `dispose()` when finished; it closes the controller subscription but does not close the supplied `EditorSession`.

For a custom whole-document UI, use `DocumentInputController` and `DocumentPoint`. The renderer reports layout and hit testing to the document registry and does not create a separate `TextFieldState`. The composed editor uses one platform input backend; selection and structural operations go through `EditorSession`.

The host application must constrain the editor viewport to the available area above the IME. With `Scaffold`, use its padding, `consumeWindowInsets` and `imePadding` if the parent has not already accounted for the IME. The sample Android Activity uses `enableEdgeToEdge` and manifest `adjustResize`. The document surface scrolls the collapsed caret into the available viewport on input and size changes; ordinary manual scrolling does not snap back to the caret.
