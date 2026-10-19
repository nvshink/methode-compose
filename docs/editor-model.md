# Модель документа и редактирования

## 1. Canonical document

Первая model family — rich text. Документ является неизменяемым логическим деревом и не содержит selection, history, Compose state или collaboration metadata.

```json
{
  "format": "methode-compose-editor",
  "formatVersion": 1,
  "schema": "methode:rich-text",
  "schemaVersion": 2,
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
| text block | paragraph, heading, code block, todo, toggle, list item | редактируемый inline content; code block mark-free |
| wrappers | quote, table | quote содержит `children`; table — `rows[].cells[].blocks`; wrappers не вкладываются и не бывают пустыми |
| divider | divider | non-text horizontal separator |
| structural | bullet list, ordered list | задаёт вложенность |
| text | `core:text` | текст + marks |
| atomic inline | `core:chip` | один logical caret position, payload и plain-text fallback |
| marks | bold, italic, inline code, link | оформление/семантика range |

Chips и wrappers входят в v0.2. Images, files и сложные custom blocks добавляются позже через те же schema/transaction contracts.

## 3. Schema

```kotlin
val schema = richTextSchema(
    id = SchemaId("methode:rich-text"),
    version = 2,
) {
    nodes(document, paragraph, heading, bulletList, orderedList, listItem, quote, table, tableRow, tableCell, text)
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
    data class Range(val anchor: DocumentPoint, val head: DocumentPoint) : EditorSelection
    data class Node(val nodeId: NodeId) : EditorSelection
    data class Blocks(val blockIds: List<NodeId>) : EditorSelection
    data object All : EditorSelection
}

sealed interface DocumentPoint {
    data class Text(val blockId: NodeId, val offset: Int) : DocumentPoint
    data class NodeBoundary(val nodeId: NodeId, val edge: Edge) : DocumentPoint
}
```

Stable node ID является anchor, а текстовый offset измеряется в UTF-16. `DocumentTextIndex` задаёт порядок точек и виртуальные разделители без общей строки. Selection поддерживает прямые и обратные диапазоны через блоки; transaction либо преобразует его, либо возвращает diagnostic с безопасной fallback position. Для single-host интеграций сохраняется локальный `TextPosition`.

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

`EditorCommand.Atomic(commands, finalSelection)` объединяет document commands и
необязательное итоговое направленное выделение в одну revision и запись history.
`finalSelection` проверяется в полученном документе до публикации snapshot;
невалидная точка отклоняет весь batch. Вложенные `Atomic`, `SetSelection`, undo
и redo внутри списка commands запрещены. Rich paste использует `finalSelection`
для caret после вставленного фрагмента.

`TextHost` остаётся логическим текстовым узлом. `MethodeBasicTextField`
использует single-host `EditorTextController`; `MethodeTextField` использует
`DocumentInputController`, единое документное выделение и один platform input
backend. Блочный renderer не становится отдельным редактируемым полем.

В Compose block-start markers (`# `, `## `, `### `, `1. `, `* `, `- `,
`[] `, `> `, `" `, ````` и точный `---`) не
коммитятся как промежуточный текст. При совпадении callback планирует
распознавание в coroutine scope редактора, а Compose продолжает показывать
предыдущий canonical snapshot до применения одной итоговой операции: marker
удаляется, документ получает новый тип блока, и отображается очищенный текст.
Для headless controller распознавание по умолчанию остаётся синхронным.

## 8. History

History хранит immutable snapshots до и после accepted local transactions. Compose buffers не входят в history. Consecutive typing объединяется по документированному grouping policy; structural commands, selection discontinuity и timeout закрывают group.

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

`MethodeTextFieldState.content` предоставляет текущее каноническое
`RichTextDocument`, включая уровни заголовков и inline-содержимое. Это read-only
проекция состояния редактора, а не отдельная копия документа.

При вводе в документ префикса от `# ` до `###### ` текущий текстовый блок
автоматически становится заголовком h1…h6; префикс без пробела не распознаётся.
Также поддерживаются `1. ` для numbered list и `* ` для bullet list.
`- ` создаёт bullet list, `[] ` — unchecked todo, `> ` — quote, `" ` — дополнительный alias quote,
````` — code block, а точный `---` — divider. Shortcut-заголовки поддерживают
уровни H1–H6.

Набор распознаваемых правил можно расширить через `EditorBlockInputRule` и
параметр `EditorTextController.blockInputRules`; правило возвращает удаляемый
префикс и обычную `EditorCommand`, поэтому новая структурная операция получает
тот же undo-контракт.

### Переход по Enter

В `MethodeTextField` добавление нового абзаца — независимо от физической или
экранной клавиатуры — сначала удаляет выделение (если оно есть), затем
применяет правило текущего text host и переводит focus на caret из итогового
snapshot. Для IME committed одиночный `\n` обрабатывается как Enter; literal
перенос сохраняется только в code block.

| Текущий блок | Действие по Enter |
|---|---|
| paragraph | следующий блок — paragraph |
| heading h1–h6 | текущая часть сохраняет уровень; следующий блок — paragraph |
| пустой todo/toggle без детей | текущий блок сохраняется; следующий блок — paragraph |
| блок внутри quote | следующий блок создаётся рядом внутри той же quote |
| блок внутри table cell | следующий блок создаётся в той же ячейке |
| непустой todo | следующий блок того же типа |
| непустой toggle | следующий toggle того же типа; дочерние блоки остаются у текущего toggle |
| toggle с пустым текстом и дочерними блоками | считается непустым и продолжает toggle-режим |
| непустой ordered list item | следующий item того же списка |
| пустой ordered list item | item выходит в paragraph; порядок и нумерация сохраняются |
| непустой bullet list item | следующая строка того же списка |
| пустой bullet list item | item выходит в paragraph |
| code block | `\n` внутри текущего code block |

Переходы между list item поддерживают только плоский item с одним paragraph;
вложенные блоки и вложенные списки не являются частью этого контракта. Для
`MethodeTextField` действует жёсткое правило последовательности: новый блок
может появиться только соседним top-level блоком или внутри quote/table cell.
Разделение list item создаёт только
следующий соседний item того же списка.

`Tab` и `Shift+Tab` перемещают caret между ячейками таблицы в row-major порядке;
`Tab` после последней ячейки добавляет колонку. Внутри таблицы выделение
проходит через ячейки в этом же порядке и сохраняет сетку при удалении. При
пересечении внешней границы таблица выделяется как один атомарный узел.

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
controller. Он хранит только view-only focus/viewport/layout state;
`TextFieldState` у блоков документного surface отсутствует. Прямого setter
canonical document нет.
