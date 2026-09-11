# Поэтапный план реализации

## 1. Правила исполнения

- Реализация новая; legacy Kotlin API/model не расширяются и не становятся compatibility layer.
- Фаза начинается только после зелёного exit gate предыдущей.
- Module создаётся вместе с первым behavior, test suite и public entry point.
- Android, iOS, Desktop/JVM и Web/Wasm проходят одну фазу; «потом добавим target» не считается завершением.
- Compose performance contract проверяется с первой editable vertical slice.
- Features сокращаются раньше data safety, IME, selection, accessibility и deterministic core behavior.

## 2. Release train

```text
Rewrite foundation
  → v0.1 basic rich text
  → v0.2 two Compose editing surfaces + realtime formatting
  → v0.3 advanced entities and rich formats
  → v0.4 collaboration
  → v0.5 document/format platform
  → 1.0 stabilization
```

## Phase 0. Documentation reset и legacy baseline

**Цель:** сделать Compose/KMP направление единственным активным решением.

Работы:

- принять ADR-004 и согласованный комплект документации;
- зафиксировать green legacy build/tests и semantic fixtures;
- решить, существуют ли production legacy documents;
- поставить tag `legacy-kmp-prototype-final`;
- запретить новые features в текущих modules.

Exit gate: docs не содержат активных web-first требований; baseline воспроизводим; data decision и fixtures записаны.

## Phase 1. Новый KMP workspace и pure core model

**Модули:** `methode-editor-core`, `methode-editor-format-json`, `methode-editor-format-text`, `methode-editor-testing`.

Работы:

- создать новые modules рядом с legacy code без package/API reuse;
- настроить Android, iOS, JVM/Desktop и Wasm browser targets;
- реализовать immutable document model, namespaced schema и stable IDs;
- добавить nodes v0.1: doc, paragraph, heading, bullet/ordered list, list item, text;
- добавить marks: bold, italic, inline code, link;
- structural validation, deterministic normalization, canonical JSON v1 и plain-text adapter;
- shared contract tests на всех targets.

Exit gate: golden JSON round-trip, invalid schema diagnostics, normalization idempotence и identical common contract results на target matrix; core dependency graph не содержит Compose.

## Phase 2. Transactions, selection и history

**Цель:** complete headless editing pipeline.

Работы:

- `EditorSession`, immutable snapshot, subscription lifecycle;
- commands/operations для text, blocks, marks и lists;
- text/node/block/all selection с cross-block mapping;
- applied/rejected result и `EditorChange.changedNodeIds`;
- history grouping, inverse operations, undo/redo selection restore;
- constraints/policy hooks и extension-aware plain-text projection contract;
- property/fuzz command sequences.

Exit gate: every command работает headless; rejected operation не меняет state; undo/redo restores document+selection; random accepted sequence не создаёт schema-invalid document; single-block transaction сообщает минимальный changed-node set.

## Phase 3. Compose read-only renderer и state adapter

**Модуль:** `methode-editor-compose`.

Работы:

- `@Stable MethodeEditorState` и subscription lifecycle;
- UI-neutral `EditorTextController` и public text-host state contract;
- per-node observable holders keyed by `NodeId`;
- Lazy viewport со stable keys/content types;
- Foundation-only theme and renderer slots;
- read-only paragraph/heading/list/marks rendering;
- semantics и selection visualization foundation;
- common sample shell для четырёх platform families.

Exit gate: 10k-block fixture composes only viewport; unchanged visible blocks не recomposed при isolated change; mount/unmount не оставляет subscriptions; screenshots/semantics fixtures проходят target-appropriate tests.

## Phase 4. Editable blocks и input pipeline — v0.1

**Цель:** production-testable basic rich text на всех targets.

Работы:

- `MethodeEditorState` как тонкий adapter над `EditorTextController`;
- state-based Compose text input per editable block;
- committed text delta → minimal core transaction через controller;
- IME composition-safe reconciliation в core controller;
- Enter/Backspace split/merge и focus handoff;
- cross-block keyboard/touch selection and deletion;
- bold/italic/inline-code/link commands;
- list wrap/lift/continue behavior;
- internal JSON fragment + plain-text clipboard;
- state save/reset contract and Material sample UI;
- custom UI integration without default renderer;
- platform suites Android/iOS/Desktop/Web.

Exit gate:

- IME/input matrix из [quality-plan.md](quality-plan.md) зелёная;
- forward/backward cross-block selection, copy/delete/undo работают;
- one-block edit не recomposes sibling blocks;
- local input p95 укладывается в frame budget;
- base artifact не содержит Material, Markdown/HTML или collaboration dependencies;
- published consumer smoke проходит на каждом target.

Release: `0.1.0` preview.

## Phase 5. Два Compose editing surface — v0.2

Работы:

- общий `EditorSession` pipeline: input → input rules → command → transaction → normalization → selection mapping;
- `CodeBlockNode`, `ChipNode`, публичный `TextHost` и block type command;
- `MethodeBasicTextField` как один logical surface с marks, chips и bullet/ordered lists;
- `MethodeTextField` как document surface с paragraph/heading/code/list, cross-block selection и focus handoff;
- realtime rules `**`, `*`, backticks, list prefixes, `# ` и code fence;
- atomic chip deletion/copy/paste и canonical JSON payload round-trip;
- расширяемый Compose renderer registry с fallback для custom blocks;
- seamless Enter/Backspace/Delete/стрелки между text hosts и lazy block viewport.

Exit gate: atomic entity нельзя разделить caret; internal copy/paste preserves payload; paragraph/code/list сценарий сохраняет selection и history; Basic surface отвергает unsupported blocks; Compose registry и lazy focus работают без потери текста.

Release: `0.2.0` preview. Markdown/HTML adapters перенесены на следующий этап.

## Phase 6. Advanced entities и rich formats — v0.3

Работы:

- mentions/autocomplete и remote entity resolution;
- rich clipboard, Markdown subset и sanitized HTML import/export;
- format diagnostics, losses и source ranges;
- block selection, slash-command discovery и drag-and-drop;
- nested custom blocks, images/files и renderer isolation;
- tables только после отдельного schema/selection spike.

Exit gate: DnD/history сохраняют IDs; lazy disposal не теряет focus/selection; custom nodes имеют keyboard/screen-reader fallback; large-document budgets зелёные.

Release: `0.3.0` preview.

## Phase 7. Collaboration spike и implementation — v0.4

Работы:

- сравнить минимум два KMP-safe merge approaches;
- принять ADR с одной первой implementation;
- transaction mapping, origins и local-only undo;
- provider status, presence, offline outbox, reconnect/ACK;
- schema handshake, generation migration и multi-peer harness.

Exit gate: обязательные scenarios из [collaboration.md](collaboration.md) converge на target matrix; crash/reconnect не теряет acknowledged или pending local work.

Release: `0.4.0` preview.

## Phase 8. Document workflows и format platform — v0.5

Работы:

- comments, suggestions и restricted/form-fill policies;
- public third-party adapter conformance suite;
- source maps/preservation containers;
- synchronized Markdown decision gate;
- DOCX spike with explicit losses;
- sections/print view without changing canonical content.

Exit gate: third-party adapter/extension works without internal imports; anchors survive edits; no false lossless claims; print/pagination remains view-only.

Release: `0.5.0` preview.

## Phase 9. 1.0 hardening

- freeze public exports and canonical JSON v1;
- semver/migration policy for the new API;
- accessibility, security and recovery review;
- performance baselines in CI for all targets;
- telemetry hooks without document content;
- end-to-end samples and publication provenance.

Exit gate: no open P0/P1; target/support matrix published; consumer and migration suites green; all released schema versions have migration fixtures.
