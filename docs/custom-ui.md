# Собственный UI

Редактор разделён на три слоя:

```text
EditorSession → EditorTextController → single-host UI
              └→ DocumentInputController → MethodeTextField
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

## Контекстное меню документа

`MethodeTextField` по умолчанию открывает системное контекстное меню платформы.
Чтобы полностью заменить его собственным Compose UI, передайте слот `contextMenu`:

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

`menu.anchorBounds` задаёт прямоугольник точки вызова в координатах окна Compose.
`performAction` выполняет действие редактора и закрывает меню; `dismiss` только
закрывает его. Если слот задан, системное меню не открывается.

## Собственный single-host UI без default renderer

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

Для собственного UI всего документа используйте `DocumentInputController` и
`DocumentPoint`. Renderer сообщает layout и hit testing в документный registry;
он не создаёт отдельный `TextFieldState`. Составной editor имеет один platform
input backend, а выделение и структурные операции проходят через `EditorSession`.

Host приложения должен ограничивать editor viewport доступной областью над
IME. При `Scaffold` используйте его padding, `consumeWindowInsets` и
`imePadding`, если IME ещё не учтена родительским контейнером. Android Activity
sample использует `enableEdgeToEdge` и manifest `adjustResize`. Document surface
прокручивает collapsed caret в доступный viewport при вводе и изменении его
размера; обычная ручная прокрутка не возвращает viewport к caret.
