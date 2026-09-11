# Модель документа и редактирования

## 1. Canonical document

Первая model family — rich text. Документ является неизменяемым логическим деревом и не содержит selection, history, Compose state или collaboration metadata.

```json
{
  "format": "methode-compose-editor",
  "formatVersion": 1,
  "schema": "methode:rich-text",
  "schemaVersion": 1,
  "documentId": "doc-1",
  "root": {
    "type": "core:doc",
    "content": [
      {
        "type": "core:paragraph",
        "id": "block-1",
        "content": [
          { "type": "core:text", "text": "Hello" }
        ]
      }
    ]
  }
}
```

`documentId`, blocks и atomic nodes имеют stable IDs. Text leaves не имеют публичных IDs. ID уникален в документе, не меняется при move, а generator передаётся окружением; reducer/normalizer не используют random, clock или platform API.

## 2. Nodes и marks v0.2

| Класс | Встроенные типы v0.1 | Поведение |
|---|---|---|
| root | `core:doc` | содержит blocks |
| text block | paragraph, heading, code block, list item | редактируемый inline content; code block mark-free |
| structural | bullet list, ordered list | задаёт вложенность |
| text | `core:text` | текст + marks |
| atomic inline | `core:chip` | один logical caret position, payload и plain-text fallback |
| marks | bold, italic, inline code, link | оформление/семантика range |

Chips входят в v0.2. Mentions/autocomplete, images, files, tables и сложные custom blocks добавляются позже через те же schema/transaction contracts.

## 3. Schema

```kotlin
val schema = richTextSchema(
    id = SchemaId("methode:rich-text"),
    version = 1,
) {
    nodes(document, paragraph, heading, bulletList, orderedList, listItem, text)
    marks(bold, italic, inlineCode, link)
}
```

Schema задаёт node/mark definitions, attributes и grammar. Compile выполняется один раз при создании `EditorSession` и возвращает typed configuration error для неизвестных references, duplicate type IDs, отсутствующего root или неоднозначной extension ownership.

## 4. Constraints, policies и validation

- Schema всегда проверяет structural validity.
- Constraints проверяют статические ограничения до commit.
- Policy разрешает command в текущем editor/user mode.
- Validation возвращает document diagnostics.
- Server-side application повторно проверяет permissions.

```kotlin
val session = EditorSession.create(
    document = document,
    schema = schema,
    constraints = EditorConstraints(maxCharacters = 50_000, maxDepth = 8),
    policy = documentPolicy,
)
```

Недоверенный import проходит decode/sanitize → schema filter → normalize → validate. Default при потере пользовательских данных — rejection, а не silent drop.

## 5. Editor session и snapshot

```kotlin
data class EditorSnapshot(
    val document: RichTextDocument,
    val selection: EditorSelection,
    val activeMarks: Set<MarkType>,
    val revision: Long,
)

class EditorSession {
    val snapshot: EditorSnapshot
    fun dispatch(command: EditorCommand): DispatchResult
    fun subscribe(listener: (EditorChange) -> Unit): Subscription
    fun close()
}
```

`EditorSession` pure Kotlin и не содержит `MutableState`, `TextFieldState`, focus или layout. Snapshot immutable. `close` идемпотентен.

## 6. Selection

```kotlin
sealed interface EditorSelection {
    data class Text(val anchor: TextPosition, val head: TextPosition) : EditorSelection
    data class Node(val nodeId: NodeId) : EditorSelection
    data class Blocks(val blockIds: List<NodeId>) : EditorSelection
    data object All : EditorSelection
}

data class TextPosition(
    val parentId: NodeId,
    val offset: Int,
    val pathHint: List<Int> = emptyList(),
)
```

Stable parent ID является anchor; `pathHint` только ускоряет resolve. Selection поддерживает forward/backward и cross-block ranges. Transaction либо map selection, либо возвращает diagnostic с безопасной fallback position.

## 7. Commands, transactions и results

Commands v0.2:

- insert/delete text;
- split/merge text blocks;
- set/extend selection;
- toggle/add/remove mark;
- set heading level;
- set block type;
- replace inline content (text/chips);
- wrap/lift bullet or ordered list;
- insert/remove/move block;
- undo/redo.

```kotlin
sealed interface DispatchResult {
    data class Applied(val change: EditorChange) : DispatchResult
    data class Rejected(val reason: Rejection) : DispatchResult
}

data class EditorChange(
    val transaction: EditorTransaction,
    val snapshot: EditorSnapshot,
    val changedNodeIds: Set<NodeId>,
    val selectionChanged: Boolean,
)
```

`changedNodeIds` — часть public integration contract: Compose adapter использует её для granular invalidation. Rejected command не меняет revision, document, selection или history.

`TextHost` — общий logical adapter для paragraph, heading, list item и code block.
`EditorTextController` проходит hosts в document order и предоставляет UI-neutral
состояние текста. `MethodeBasicTextField` подключает один surface policy, а
`MethodeTextField` использует тот же controller для heterogeneous document.

## 8. History

History хранит accepted local transactions и inverse operations, а не полные Compose buffers. Consecutive typing объединяется по документированному grouping policy; structural commands, selection discontinuity и timeout закрывают group.

Undo/redo восстанавливает document и selection. Remote transactions, preview operations и rejected commands не входят в local undo stack.

## 9. Normalization

Normalization восстанавливает обязательные invariants: допустимый root, валидную list structure, отсутствие пустых запрещённых containers, совместимые marks и корректные positions.

Требования:

- pure и deterministic;
- idempotent;
- bounded passes;
- без network, clock, random и Compose;
- одинаковый результат на всех KMP targets.

Превышение pass limit — hard rejection с diagnostic.

## 10. Extensions

Pure model extension может добавить schema definitions, commands, validation/normalization, plain-text projection и format codecs. Он не содержит `@Composable`.

Compose renderer регистрируется отдельно:

```kotlin
val composeExtensions = composeEditorExtensions {
    blockRenderer(CalloutType, ::CalloutBlock)
    inlineRenderer(MentionType, ::MentionChip)
}
```

Одинаковый namespaced ID и version связывают model/format/view части. Отсутствующий renderer получает safe fallback; отсутствующий model codec создаёт `UnknownNode`, если raw envelope валиден.

## 11. Editing modes и decorations

Core modes: `editable`, `readOnly`, `restricted`. `commentOnly`, `suggestion`, `formFill` и `source` добавляются вместе с реальным workflow.

Placeholder, search highlights, remote cursors, diagnostics и autocomplete preview являются decorations. Они map через transactions, но не сериализуются в document.

## 12. Compose adapter

Public editing surfaces use the same session:

```kotlin
MethodeBasicTextField(basicState) // one logical surface, marks/chips/lists
MethodeTextField(documentState)   // heterogeneous document, cross-block editing
```

```kotlin
val state = rememberMethodeTextFieldState(document)
MethodeTextField(state)
```

`EditorTextController` — нейтральная прослойка для собственного UI:

```kotlin
val controller = EditorTextController(session)
val host = controller.host(hostId)
controller.applyTextChange(
    hostId,
    text = widgetText,
    selection = EditorTextRange(selectionStart, selectionEnd),
    composing = isComposing,
)
```

`MethodeEditorState` имеет stable identity и является Compose adapter над
controller. Он хранит только view-only focus/viewport state и per-block
`TextFieldState`; прямого setter canonical document нет.
