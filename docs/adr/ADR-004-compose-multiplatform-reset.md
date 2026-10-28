# ADR-004: Compose Multiplatform reset

## Status

Accepted. Supersedes [ADR-003](ADR-003-web-first-platform-reset.md) as the target architecture decision.

## Context

ADR-003 selected TypeScript, ProseMirror, DOM/React and Android WebView even though the repository, intended consumers and distribution model are Kotlin Multiplatform and Compose. The new product decision requires a native Compose editing experience and one Kotlin API for Android, iOS, Desktop and Web.

The KMP prototype demonstrated useful model, format and UI boundaries, but its API, module graph and document-wide Compose updates were not suitable as the foundation of a production editor.

## Decision

1. Rewrite the library as Methode Compose Editor using Kotlin Multiplatform and Compose Multiplatform.
2. Treat Android, iOS, Desktop/JVM and Web/Wasm as first-class v0.1 targets.
3. Keep the model, schema, commands, transactions, selection, history and format contracts in a pure Kotlin core without a Compose dependency.
4. Implement one common Compose adapter with narrow platform implementations for demonstrated differences in input, clipboard and accessibility.
5. Use a block-based hybrid surface: a lazy document viewport, a separate state-based text buffer for an editable block, and composable renderers for atomic or custom nodes.
6. Make `EditorChange.changedNodeIds`, stable block state holders and the absence of document-wide recomposition part of the public and performance contract.
7. Exclude Material 3 from the base Compose artifact.
8. Deliver basic rich text first: paragraphs, headings, lists, marks, cross-block selection, JSON and plain text.
9. Do not retain runtime, API or JSON compatibility with the prototype; use it only as a source of fixtures until cutover.
10. Do not introduce engine or CRDT abstractions before a second working implementation or a separate validating spike.

## Consequences

- The web-first TypeScript migration is cancelled; Gradle and KMP remain the build foundation.
- DOM, React, ProseMirror and WebView are outside the target architecture.
- IME and cross-block selection complexity must be addressed and tested in the native Compose surface on every platform family.
- Performance requires granular change propagation from the first editable vertical slice.
- Existing modules are removed only after a working all-target v0.1 replacement exists.
- Consumers must rewrite integrations and migrate data or use a separate offline converter.
