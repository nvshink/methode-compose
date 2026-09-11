# Собственный UI

Редактор разделён на три слоя:

```text
EditorSession → EditorTextController → UI
                         └→ MethodeEditorState → default Compose surface
```

## Готовый Compose surface

```kotlin
@Composable
fun DocumentScreen(document: RichTextDocument) {
    val state = rememberMethodeTextFieldState(document)
    MethodeTextField(state)
}
```

`MethodeTextField` и `MethodeBasicTextField` используют Foundation-only
реализацию из `methode-editor-compose`. Toolbar, menus и Material theme остаются
ответственностью приложения.

## Собственный UI без default renderer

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

UI подписывается на `controller.subscribe { ... }`, отображает `controller.hosts`
и отправляет structural/formatting commands через `controller.dispatch(...)`.
`null` из `applyTextChange` означает, что изменение пока находится только в IME
composition и ещё не попало в canonical document.

`EditorTextController` не владеет focus, layout, viewport или widget lifecycle.
После завершения работы вызовите `dispose()`; это закрывает подписку controller,
но не закрывает переданный `EditorSession`.
