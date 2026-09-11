# ADR-001: Module Boundaries

## Status

Historical. Its prototype boundaries were superseded by ADR-003; the current architecture is defined by [ADR-004](ADR-004-compose-multiplatform-reset.md).

## Context

Plan requires 2 related but separate features:

- light inline-token support for standard Compose text fields
- heavier document editor with extensible model and collaboration hooks

If both live in one module, lightweight adoption path dies. Consumers would pull markdown, editor, and collaboration surface they may not need.

## Decision

Split project into independent verticals:

- token vertical: `token-core`, `token-compose`
- document vertical: `document-core`, `document-compose`, `document-markdown`
- collaboration vertical: `collaboration-core`, `collaboration-testkit`
- app/demo vertical: `samples/androidApp`

Android entry point stays outside shared KMP modules because AGP 9+ requires shared Android code to use `com.android.kotlin.multiplatform.library`, while app entry points stay in `com.android.application`.

## Consequences

- Better binary hygiene and clearer public API.
- Stage-by-stage delivery possible without fake coupling.
- Some placeholder modules exist before behavior lands. Acceptable for bootstrap stage.
