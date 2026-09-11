# Качество, тестирование и риски

## 1. Release gates

Каждый release выполняет:

- common core unit/property tests на Android host/JVM/iOS/Wasm-compatible runners;
- target compile/publication и external consumer smoke;
- canonical JSON/schema/migration fixtures;
- headless command/transaction suite;
- Compose input/selection/clipboard suite для каждой platform family;
- accessibility checks новых renderers;
- dependency graph и binary size comparison;
- macro/micro performance comparison с закреплённым baseline.

Screenshot tests не заменяют editing behavior tests.

## 2. Core model

- valid/invalid grammar и duplicate IDs;
- normalization idempotence/bounded passes;
- selection mapping после insert/delete/split/merge/wrap/lift/move;
- transaction atomicity, revision ordering и minimal `changedNodeIds`;
- undo/redo grouping и selection restore;
- random command sequences никогда не commit invalid document;
- deterministic equality всех common fixtures между targets.

## 3. IME/input matrix

Для v0.2 матрица разделяется на два surface-а:

- `MethodeBasicTextField`: marks, chips, bullet/ordered lists, выход из пустого item, запрет code/custom block и отсутствие cross-block selection;
- `MethodeTextField`: paragraph → code → ordered list, cross-block Enter/Backspace/Delete/стрелки, code newline, block renderer registry и focus restoration.

Оба surface-а проверяются на одной core model, но с отдельными capability policies.

Android: Gboard, Samsung Keyboard, CJK, emoji, autocorrect, voice and hardware keyboard.

iOS: marked text, autocorrection, dictation, emoji, software/hardware keyboard.

Desktop: Windows/macOS/Linux shortcuts, dead keys, key repeat, clipboard and pointer selection.

Web/Wasm: Chromium, Firefox and Safari where supported by the published target baseline; composition, browser shortcuts, clipboard permission/fallback and focus restoration.

Общие scenarios: composition across marks, Enter/Backspace at block boundaries, focus loss, undo during/after composition, lazy disposal/re-entry and constraint rejection.

## 4. Selection

- forward/backward within block and across blocks;
- keyboard and touch/pointer extension;
- selection across headings/list items;
- split/merge/delete mapping;
- lazy offscreen anchor survival;
- node/block/all selection in supported phases;
- bidi text and surrogate pairs;
- accessibility focus does not corrupt editor selection.

## 5. Clipboard and formats

v0.2 tests internal JSON fragment/plain text, atomic chip payloads and code blocks on every target. Later adapters add Markdown/HTML source corpus, sanitization, losses, unknown nodes and source ranges.

Canonical/clipboard inputs enforce depth/size limits. Unsafe URL, executable HTML/SVG, host command или malformed internal fragment не достигают committed document.

## 6. Compose performance budgets

Reference hardware/runtime is recorded per platform. Initial v0.x budgets:

| Scenario | Budget |
|---|---|
| core edit of active text block in document ≤1 000 blocks | p95 ≤ 5 ms |
| input → visible result | p95 ≤ один 60 Hz frame |
| isolated block edit | без recomposition неизменённых sibling blocks |
| open 10 000 simple blocks | первый viewport без compose/layout всех blocks |
| 100 mount/unmount cycles | no linear retained subscriptions/buffers |
| JSON export | не выполняется неявно на каждый keystroke |

Budgets may change only from measured evidence and an ADR. A benchmark failure is profiled before adding caches or custom layout.

## 7. Accessibility

Каждый renderer проверяет keyboard operation, semantics role/name/state, focus order, screen-reader announcement, contrast и reduced motion. Ручные TalkBack/VoiceOver и desktop screen-reader scenarios входят в milestone gates.

Atomic/custom node всегда имеет text fallback и способ покинуть его keyboard navigation.

## 8. Collaboration quality

Multi-peer harness проверяет concurrent insert/delete/move, offline peers, local-only undo, unknown nodes, schema mismatch, crash before/after ACK и deterministic canonical export. Network tests не заменяют in-memory convergence suite.

## 9. Главные риски

| Риск | Gate/решение |
|---|---|
| IME buffer reset | composition-safe reconciliation tests |
| cross-block cursor drift | stable positions + mapping fixtures |
| focus loss при lazy disposal | viewport/focus restoration tests |
| recomposition storm | changed-node instrumentation and trace |
| O(n) document copy per key | profiler + structural sharing behind API |
| platform behavior divergence | shared contracts + per-platform input suites |
| unknown node corruption | opaque round-trip fixtures |
| unsafe import/clipboard | validation, limits and sanitizer adapters |
| over-generalized extension API | add contract only with first feature |

## 10. Severity

- P0: data loss/leak, executable unsafe input, unrecoverable corruption — release stop.
- P1: supported input/selection/history/accessibility flow broken — release blocked.
- P2: feature-specific defect with safe workaround — only as documented limitation.
- P3: cosmetic issue — backlog.
