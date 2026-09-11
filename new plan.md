# Methode Compose Editor: целевое видение и план

Methode Compose Editor — Kotlin Multiplatform-библиотека для создания нативных редакторов на Compose Multiplatform. Она должна покрывать путь от обычного rich-text поля до блочного редактора документов, не превращая каждый профиль в отдельный движок.

Главный продукт — не готовый экран и не универсальный layout engine, а связка:

```text
Pure KMP editor core
+ Compose Multiplatform editing surface
+ schemas and extensions
+ format adapters
+ optional collaboration
```

Первая публичная версия — базовый rich-text editor. Она обязана одинаково работать на Android, iOS, Desktop/JVM и Web/Wasm.

---

## 1. Формулировка продукта

```text
Methode Compose Editor
├── plain/inline profiles
├── basic rich-text profile
├── block profile
├── document workflows
├── format adapters
└── optional collaboration
```

Это не аналог Notion «из коробки», не web editor внутри WebView и не набор независимых `TextField`. Приложение собирает редактор из schema, commands, extensions, policies, formats и Compose slots.

Профили — готовые композиции возможностей:

- `plain`: обычный одно- или многострочный текст;
- `inline`: chips, mentions и другие атомарные inline entities;
- `rich-text`: paragraphs, headings, lists, marks и cross-block selection;
- `block`: slash commands, block selection, drag-and-drop и custom blocks;
- `document`: comments, suggestions, sections, history и collaboration.

Профили используют одно ядро и не образуют пять несовместимых API.

---

## 2. Разделение модели и состояния

Четыре состояния нельзя объединять:

```text
Document model       persistent, portable, versioned
Editor snapshot      selection, active marks, revision, history cursor
Compose view state   focus, IME composition, viewport, menus, drag state
Collaboration state  peers, pending updates, connection status
```

Document model — неизменяемое логическое дерево. В нём нет `MutableState`, `TextFieldState`, focus, toolbar state, cursors других пользователей или CRDT metadata.

Editor snapshot создаётся pure Kotlin-ядром после принятой transaction. Compose view state принадлежит Compose-модулю. Collaboration подключается отдельным слоем.

---

## 3. Архитектура KMP и Compose

```text
Compose intent / text input
        ↓
MethodeEditorState (@Stable Compose adapter)
        ↓
Command → policy → transaction
        ↓
Pure KMP EditorSession
        ↓
schema validation + deterministic normalization
        ↓
EditorChange(snapshot, changedNodeIds)
        ↓
granular Compose invalidation
```

`commonMain` ядра содержит model, schema, commands, transactions, selection, history, validation, normalization и format contracts. Оно не зависит от Compose.

`commonMain` Compose-модуля содержит общий renderer, state adapter, semantics и editing behavior. `androidMain`, `iosMain`, `jvmMain` и `wasmJsMain` добавляют только то, чего нет в общем Compose API: clipboard MIME, platform shortcuts, IME workarounds, drag-and-drop и accessibility bridges.

Сначала используется общий Compose API. `expect/actual` вводится только для подтверждённого платформенного разрыва.

---

## 4. Canonical document model

Первая model family — rich text:

```kotlin
data class RichTextDocument(
    val id: DocumentId,
    val schema: SchemaRef,
    val blocks: List<BlockNode>,
)

sealed interface BlockNode { val id: NodeId }
sealed interface InlineNode
sealed interface TextMark
```

Базовые классы узлов:

- text nodes — редактируемый текст и marks;
- structural nodes — document, paragraph, heading, list, list item;
- atomic nodes — chip, mention, image, file, embed.

Стабильные IDs обязательны для blocks и atomic nodes. Text leaves не получают публичные IDs; позиция текста задаётся через стабильного родителя и offset.

Публичные коллекции неизменяемы. Внутренняя реализация может использовать structural sharing, но не раскрывает конкретную persistent-collection библиотеку в API.

---

## 5. Schema, constraints и policies

Schema задаёт типы nodes/marks, атрибуты и допустимую вложенность. Type IDs namespaced: `core:paragraph`, `acme:approval`.

```kotlin
val schema = richTextSchema {
    nodes(document, paragraph, heading, bulletList, orderedList, listItem, text)
    marks(bold, italic, inlineCode, link)
}
```

Разные механизмы не подменяют друг друга:

- schema проверяет структуру;
- constraints задают статические лимиты;
- policy разрешает действие в текущем контексте;
- validation возвращает diagnostics;
- sanitizer обрабатывает недоверенный внешний input;
- server повторно проверяет permissions.

Schema компилируется один раз при создании editor session. Неизвестные ссылки, повторяющиеся IDs типов и неоднозначная ownership являются ошибкой конфигурации.

---

## 6. Commands и transactions

UI никогда не меняет document tree напрямую.

```kotlin
val result = editor.dispatch(
    EditorCommand.InsertText("Hello")
)
```

Command описывает намерение. Transaction содержит атомарный набор операций и результат mapping selection. Event сообщает о принятой или отклонённой transaction.

Pipeline:

1. resolve command;
2. capability, constraint и policy checks;
3. построение transaction;
4. применение операций;
5. normalization;
6. schema validation;
7. commit snapshot;
8. history/collaboration hooks;
9. публикация `EditorChange`.

Rejected transaction не меняет document, selection, revision и history. Undo/redo строится на transactions и восстанавливает selection; remote transactions не попадают в local undo.

---

## 7. Selection и позиции

Публичная selection model поддерживает:

```kotlin
sealed interface EditorSelection {
    data class Text(val anchor: TextPosition, val head: TextPosition) : EditorSelection
    data class Node(val nodeId: NodeId) : EditorSelection
    data class Blocks(val blockIds: List<NodeId>) : EditorSelection
    data object All : EditorSelection
}
```

`TextPosition` использует block/parent ID и offset, а не единственный хрупкий offset всего документа. Любая операция обязана map selection либо вернуть typed fallback diagnostic.

Cross-block selection входит в v0.1 basic rich text и проверяется отдельно на каждой платформе.

---

## 8. Compose editing surface

### v0.2: два публичных поля поверх одного core

`MethodeBasicTextField` — один logical editing surface для коротких rich-text сценариев. Он поддерживает marks, links, chips, bullet/ordered lists, undo/redo, clipboard и IME, но запрещает code block, независимые соседние blocks, block selection и cross-block navigation.

`MethodeTextField` — полноценный document editing surface для paragraph, heading, code block, списков и custom renderer registry. Его text hosts связаны одним document-order selection: Enter создаёт следующий block, Backspace/Delete склеивают соседние совместимые hosts, стрелки и selection передают focus без потери caret.

Оба API используют один `EditorSession` и pipeline `input → input rules → command → transaction → normalization → selection mapping`. Basic surface применяет `BasicSurfacePolicy`; full surface использует `MethodeEditorExtensionSet` и fallback renderer. Ввод Markdown-подобных маркеров форматируется realtime только после committed edit и объединяется с ним в одну undo-группу.

Основной подход — block-based hybrid editor:

```text
Lazy document viewport
├── editable text block → TextFieldState
├── editable text block → TextFieldState
├── atomic block        → composable slot
└── custom block        → extension renderer
```

Один гигантский `BasicTextField` не используется как модель всего документа. Отдельные text blocks используют state-based Compose text input API. Atomic и custom nodes остаются отдельными composable, а document-level selection связывает блоки.

`TextFieldState` — временный editing buffer, а не второй persistent document. Во время активной IME composition Compose adapter не должен перепроецировать поле из snapshot и разрушать composition. После committed edit adapter создаёт минимальную transaction и синхронизирует только затронутый блок.

Публичный Compose API:

```kotlin
val editorState = rememberMethodeEditorState(
    initialDocument = document,
    preset = RichTextPreset,
    extensions = extensions,
)

MethodeEditor(
    state = editorState,
    modifier = Modifier.fillMaxSize(),
)
```

Headless API остаётся доступным без Compose:

```kotlin
val editor = EditorSession.create(
    document = document,
    schema = RichTextPreset.schema,
)

editor.dispatch(EditorCommand.ToggleMark(CoreMarks.Bold))
```

Базовый Compose-модуль зависит от Foundation, Runtime и UI, но не от Material 3. Toolbar, dialogs и визуальный дизайн принадлежат приложению; готовый Material пример живёт в sample, а отдельный Material-модуль появляется только при реальном повторно используемом поведении.

---

## 9. Compose-first performance contract

Производительность закладывается с первой vertical slice, а не отдельной поздней фазой.

Обязательные правила:

- stable `NodeId` используется как lazy item key;
- `contentType` разделяет типы block renderer;
- один edit публикует IDs реально изменённых nodes;
- неизменённые visible blocks не получают новый state holder;
- document целиком не превращается в `AnnotatedString`, JSON или plain text на каждый keystroke;
- serialization и search projection запускаются явно или инкрементально;
- input transactions группируются для history, но не задерживают видимый ввод;
- decorations хранятся отдельно и инвалидируют только затронутые ranges;
- virtualization добавляется поверх block model без изменения public document schema.

Compose `MethodeEditorState` имеет стабильную identity. Он хранит granular observable state, но не переносит Compose snapshot types в core API.

Budget v0.1 на закреплённом reference device каждой платформы:

- local input и отображение результата: p95 не хуже одного 60 Hz frame для документа до 1 000 простых blocks;
- core transaction для активного text block: p95 ≤ 5 ms;
- редактирование одного блока не рекомпозирует остальные неизменённые visible blocks;
- открытие первого viewport документа из 10 000 простых blocks не требует compose/layout всех blocks;
- repeated mount/unmount не оставляет линейно растущие subscriptions и text buffers.

---

## 10. Extensions

Extension может добавлять только реализованные части:

```text
schema contribution
commands and input rules
validation and normalization
format codecs
plain-text projection
Compose block/inline renderers
clipboard codecs
decorations
lifecycle hooks
```

Model extension не содержит `@Composable`. Compose renderer регистрируется в Compose-модуле по стабильному extension/type ID. Это сохраняет headless core и позволяет серверу читать документ без UI dependency.

Конфликт одинаковых IDs — ошибка запуска. Порядок hooks детерминирован. Не создаётся engine abstraction с одной реализацией.

---

## 11. Форматы

Canonical JSON — стабильный переносимый snapshot. Runtime editor snapshot, Compose view state и collaboration updates не являются document format.

Каждый adapter объявляет проверенные capabilities и возвращает diagnostics/losses:

```kotlin
interface DocumentFormatAdapter<Source> {
    val id: FormatId
    val capabilities: FormatCapabilities
    fun decode(source: Source, context: DecodeContext): DecodeResult
    fun encode(document: RichTextDocument, context: EncodeContext): EncodeResult<Source>
}
```

v0.1 включает canonical JSON и plain text. Markdown и sanitized HTML добавляются после стабилизации editing pipeline; DOCX остаётся поздним lossy adapter.

Unknown extension nodes сохраняют raw JSON и отображаются безопасным placeholder. Malformed core node не маскируется под unknown.

---

## 12. Clipboard и platform services

Clipboard использует тот же format pipeline. Приоритет чтения:

1. internal Methode fragment;
2. безопасный поддерживаемый rich format;
3. plain text;
4. files/images через host policy.

В v0.1 обязательны internal JSON fragment и plain-text fallback. Markdown/HTML MIME подключаются вместе с соответствующими adapters.

Platform services не складываются заранее в отдельный «универсальный» модуль. Контракты находятся рядом с Compose consumer, а actual implementation добавляется только для реального различия Android/iOS/Desktop/Web.

---

## 13. Collaboration

Collaboration — опциональный слой после стабильной локальной transaction model:

```text
EditorSession
  → local transaction
Collaboration binding
  ↔ CRDT document
Provider
  ↔ transport/persistence
```

Core и Compose packages не зависят от CRDT. Первая CRDT-технология выбирается отдельным ADR после convergence spike; абстракции Yjs/Automerge/Loro «на будущее» не создаются.

Stable IDs, transaction origins, deterministic normalization и schema negotiation закладываются в core до подключения collaboration.

---

## 14. Модули

Целевая структура создаётся по мере появления поведения:

```text
library/
├── methode-editor-core
├── methode-editor-compose
├── methode-editor-format-json
├── methode-editor-format-text
├── methode-editor-format-markdown      # после v0.1
├── methode-editor-format-html          # после v0.1
├── methode-editor-collaboration-core   # после local pipeline
└── methode-editor-testing

samples/
└── composeApp                          # Android/iOS/Desktop/Web
```

Пустые modules, compatibility facades и отдельные packages для каждого малого node type не создаются. Feature module выделяется только когда он уменьшает dependency graph или имеет самостоятельный lifecycle.

---

## 15. Первый релиз: basic rich text v0.1

В v0.1 входят:

- document, paragraph, heading, bullet/ordered list, list item и text nodes;
- bold, italic, inline code и link marks;
- stable block IDs;
- text и cross-block selection;
- insert/delete/split/merge/wrap/lift commands;
- transaction pipeline, validation, normalization и history;
- canonical JSON и plain-text projection;
- block-based Compose editor и read-only renderer;
- keyboard, focus, clipboard fallback и IME behavior;
- Android, iOS, Desktop/JVM и Web/Wasm samples/tests;
- Foundation-only theming and renderer slots.

В v0.2 входят chips и code block. Не входят: mentions/autocomplete, tables, images/files, drag-and-drop, slash menu, comments, suggestions, Markdown/HTML adapters, collaboration и Material UI kit.

---

## 16. Дальнейший release train

```text
Foundation
  → v0.1 basic rich text
  → v0.2 two editing surfaces, chips, code block and realtime formatting
  → v0.3 advanced entities, Markdown/HTML and custom blocks
  → v0.4 collaboration
  → v0.5 document workflows + format platform
  → 1.0 stabilization
```

Каждый package появляется вместе с поведением, тестом и public entry point. Фаза не начинается при красном exit gate предыдущей.

---

## 17. Главные риски

- IME/composition на Gboard, Samsung Keyboard, iOS keyboards, CJK, Web/Wasm и Desktop;
- cross-block selection поверх нескольких text surfaces;
- focus handoff при Enter/Backspace и lazy item disposal;
- clipboard различия платформ;
- recomposition storms и полное копирование больших documents;
- schema mismatch и unknown nodes;
- history grouping и remote origins;
- accessibility custom/atomic nodes;
- lossy format conversion.

Релиз блокируют corruption данных, потеря input/selection, schema-invalid transaction и недоступный keyboard/screen-reader основной сценарий.

---

## 18. Основная рекомендация

Строить Methode Compose Editor как pure Kotlin transaction engine и один общий Compose Multiplatform adapter с узкими platform actuals. Начать с полноценной, но ограниченной basic rich-text vertical slice на четырёх target families. Оптимизацию Compose проверять granular recomposition и input benchmarks с первой версии; расширения, форматы и collaboration подключать только после устойчивого локального editing pipeline.
