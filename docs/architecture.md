# Целевая архитектура

## 1. Архитектурная позиция

Methode Compose Editor состоит из pure Kotlin rich-text engine и двух Compose Multiplatform editing surfaces поверх одного adapter/core pipeline. Универсальность находится в schema, commands, transactions, extensions, formats и platform service contracts; отдельный engine abstraction не создаётся.

## 2. Границы состояния

```text
Canonical document  immutable, portable, versioned
Editor snapshot     selection, active marks, revision
Document address  block IDs, UTF-16 offsets, atomic node edges
Document input    one active IME context and transient composition
Compose view state  layout registry, viewport, menus, selection geometry
Collaboration       presence, pending updates, sync status
```

Compose types не появляются в `methode-editor-core`. View state, runtime text buffers и decorations не сериализуются в canonical JSON.

## 3. Поток изменения

```text
UI input/intent
  → DocumentInputController / EditorTextController
  → command
  → capability/constraint/policy check
  → transaction
  → pure reducer
  → deterministic normalization + schema validation
  → EditorChange(snapshot, changedNodeIds)
  → history/collaboration observers
  → granular Compose update
```

`EditorChange` сообщает минимум данных для обновления view. UI не мутирует nodes, а format adapter не создаёт пользовательские side effects.

## 4. Целевые модули

```text
library/
├── methode-editor-core
├── methode-editor-compose
├── methode-editor-format-json
├── methode-editor-format-text
├── methode-editor-format-markdown      # v0.2
├── methode-editor-format-html          # v0.2
├── methode-editor-collaboration-core   # v0.4
└── methode-editor-testing

samples/
└── composeApp
```

Новый module создаётся только вместе с поведением, test suite и public entry point. Малые built-in nodes/marks остаются в core, пока отдельный dependency boundary не даёт измеримой пользы.

## 5. Dependency rules

- `core` зависит только от KMP-safe libraries и не импортирует Compose, platform UI, formats или CRDT.
- `compose` зависит от `core`, Compose Foundation/UI/Runtime и `format-json` для versioned internal clipboard payload; Material 3 не входит в base graph.
- `format-*` зависят от core model/codec contracts, но не от Compose.
- `collaboration-core` зависит от transaction contracts, но core не зависит от него.
- `testing` предоставляет reusable contract suites без runtime dependency production artifacts.
- sample может зависеть от Material 3 и всех демонстрируемых adapters.
- deep imports, cycles и optional UI feature dependencies в `methode-editor-compose` запрещены. `format-json` остаётся обязательной implementation dependency только для внутреннего clipboard MIME.

## 6. Source-set layout

`commonMain` содержит максимум общей реализации. Targets первой версии:

- Android через KMP Android library target;
- iOS device/simulator targets;
- Desktop через JVM target;
- Web через Wasm browser target.

Platform source sets содержат только clipboard MIME, shortcuts, IME workarounds, drag/drop, pointer/context menu и accessibility glue, которых нет в common Compose API. `expect/actual` не используется для классов без различающегося поведения.

## 7. Public и internal API

Публичны:

- canonical model и schema definitions;
- `EditorSession`, immutable `EditorSnapshot`, commands, transactions и typed results;
- selections/positions и `EditorChange.changedNodeIds`;
- extension, format и collaboration contracts;
- `DocumentPoint`, `DocumentTextIndex`, `DocumentInputController`;
- `EditorTextController`, `EditorTextRange`, `EditorTextHostState` for a single-host surface;
- `MethodeEditorState`, `rememberMethodeEditorState` и `MethodeEditor`;
- `MethodeBasicTextField` / `MethodeBasicTextFieldState` для одного logical surface;
- `MethodeTextField` / `MethodeTextFieldState` для heterogeneous documents;
- renderer/decorator slots и platform capabilities.

Внутренни:

- storage/layout persistent collections;
- Compose text-buffer reconciliation;
- focus requester map, layout coordinates и selection geometry;
- platform IME workarounds;
- renderer caches и lazy viewport bookkeeping;
- future CRDT layout.

## 8. Compose optimization contract

- `EditorTextController` и `DocumentInputController` имеют по одной подписке на свой `EditorSession`; каждый surface подписывается только на свой controller.
- `MethodeEditorState` имеет stable identity и является Compose adapter над controller.
- `MethodeTextField` имеет один input backend на документ; block renderers не владеют focus, IME и selection.
- Block state holders keyed by `NodeId`; unchanged holders сохраняют identity.
- Lazy items используют stable keys и content types.
- Composition принадлежит одному активному текстовому узлу и не сбрасывается новым snapshot во время активного IME.
- Transaction result перечисляет changed node IDs; invalidation не сравнивает и не сериализует весь document.
- Full JSON/plain-text projection не выполняется на input path.
- Decorations и UI state обновляются независимо от canonical model.
- Structural sharing может использоваться внутри core, но конкретная collection implementation не является public API.

## 9. Extensions

Model extension и Compose renderer разделены. Pure extension объявляет schema contribution, commands, normalization, validation и codecs. Compose registry сопоставляет namespaced type ID с renderer/input behavior.

`MethodeEditorExtensionSet` регистрирует renderer по `TypeId`; отсутствие renderer не ломает core и даёт atomic/fallback block. Редактируемый renderer обязан предоставлять геометрию текста и hit testing. Непрозрачный extension node остаётся атомарным. В документе существует ровно один platform input backend; он переживает смену активного блока.

Одинаковые IDs или неоднозначная ownership завершают initialization ошибкой. Hooks выполняются в детерминированном порядке. Toolbar и visual design не входят в behavioral extension.

## 10. Storage, network и security

SDK не диктует storage backend. Application сохраняет canonical snapshots или collaboration state. Client policy улучшает UX, но server повторно проверяет permissions.

Canonical JSON, clipboard и remote updates считаются недоверенными: применяются size/depth limits, schema validation, URL/file host policies и safe fallback rendering.

## 11. Отложенные решения

- CRDT engine выбирается после отдельного convergence spike.
- Material components выделяются только после повторно используемого product behavior.
- Generic workspace/engine abstractions появляются после второго специализированного engine.
- Markdown synchronized-source и DOCX не проектируются до устойчивых import/export adapters.
- Сложная virtualization вводится после benchmark, но block keys и incremental change contract существуют с v0.1.

Действующее решение: [ADR-004](adr/ADR-004-compose-multiplatform-reset.md).
