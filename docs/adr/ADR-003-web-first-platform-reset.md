# ADR-003: Web-first platform reset

## Status

Superseded by [ADR-004](ADR-004-compose-multiplatform-reset.md). This document records the abandoned web-first decision.

## Context

The KMP implementation combined a canonical Kotlin model with a Compose editing surface. IME, composition, selection, clipboard and interoperability with external rich-text sources were identified as principal risks for a complete document editor. Reimplementing them natively on every platform was judged too expensive for the first working version.

The proposed product was broader than a Compose component: a configurable editor platform with profiles, schemas, extensions, formats and optional collaboration.

## Decision

1. Restart the main implementation as a TypeScript monorepo.
2. Use ProseMirror as the single internal v0.x rich-text engine.
3. Deliver a DOM view and React bindings first.
4. Use the same web engine in Android WebView for complex documents.
5. Do not retain compatibility with Kotlin APIs, modules or the serialized model.
6. Do not introduce an engine adapter until a second working backend exists.
7. Retain the ideas of canonical JSON, diagnostics, unknown nodes and optional collaboration, but redefine their contracts in TypeScript.
8. Consider native Compose only as a separate plain/inline adapter after the web MVP.

## Consequences

- Existing Gradle modules would be removed under the migration plan.
- Prototype users would rewrite their integration without compatibility shims.
- Complex editing would gain mature web input/selection and consistent desktop web and Android behavior.
- The public API would not promise extension portability between nonexistent engines.
- Git history would remain the only archive of the old implementation.
