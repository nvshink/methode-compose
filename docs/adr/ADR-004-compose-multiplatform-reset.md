# ADR-004: Compose Multiplatform reset

## Status

Accepted. Supersedes [ADR-003](ADR-003-web-first-platform-reset.md) as the target architecture decision.

## Context

ADR-003 выбрал TypeScript, ProseMirror, DOM/React и Android WebView, хотя репозиторий, целевые consumers и способ поставки относятся к Kotlin Multiplatform и Compose. Новое продуктовое решение требует нативного Compose editing experience и одного Kotlin API на Android, iOS, Desktop и Web.

Текущий KMP prototype подтвердил полезность границ model/format/UI, но его API, module graph и document-wide Compose updates не подходят как foundation production editor.

## Decision

1. Полностью переписать библиотеку как Methode Compose Editor на Kotlin Multiplatform и Compose Multiplatform.
2. Сделать Android, iOS, Desktop/JVM и Web/Wasm first-class targets v0.1.
3. Держать model, schema, commands, transactions, selection, history и format contracts в pure Kotlin core без Compose dependency.
4. Реализовать один common Compose adapter с узкими platform-specific implementations для подтверждённых различий input, clipboard и accessibility.
5. Использовать block-based hybrid surface: lazy document viewport, отдельный state-based text buffer для редактируемого блока и composable renderers для atomic/custom nodes.
6. Сделать `EditorChange.changedNodeIds`, stable block state holders и отсутствие document-wide recomposition частью public/performance contract.
7. Не включать Material 3 в базовый Compose artifact.
8. Выпустить basic rich text первым: paragraphs, headings, lists, marks, cross-block selection, JSON и plain text.
9. Не сохранять runtime/API/JSON compatibility с текущим prototype; использовать его только как источник fixtures до cutover.
10. Не создавать engine или CRDT abstractions до второй работающей implementation либо отдельного подтверждающего spike.

## Consequences

- Web-first TypeScript migration отменяется; Gradle/KMP остаётся build foundation.
- DOM, React, ProseMirror и WebView не входят в target architecture.
- Сложность IME и cross-block selection решается и тестируется в native Compose surface на каждой platform family.
- Производительность требует granular change propagation с первой editable vertical slice.
- Текущие modules удаляются только после working all-target v0.1 replacement.
- Consumers переписывают integration и данные либо используют отдельный offline converter.
