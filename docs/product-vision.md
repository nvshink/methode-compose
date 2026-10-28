# Methode Compose Editor product vision

## Product

Methode Compose Editor is a Kotlin Multiplatform library for assembling native Compose editors through schema, extensions, policies, formats and UI slots. Its target consists of a pure Kotlin model and editing core, Compose state and views, schemas and extensions, format adapters and optional collaboration.

One transaction engine is intended to serve the plain, inline, rich-text, block and document profiles.

## Audience and value

The library is intended for KMP teams that need rich text, domain entities, custom blocks or collaborative editing without implementing a separate editor for every Compose platform. The target offers shared document, schema and command contracts for Android, iOS, Desktop and Web; a replaceable Compose UI; canonical JSON and explicit format diagnostics; optional features; and a headless core for tests, import/export and Kotlin/JVM use.

## Planned profiles and delivery order

| Profile | Purpose | Planned delivery |
|---|---|---|
| rich-text | Paragraphs, headings, lists, marks and cross-block editing | v0.1 |
| plain | Constrained single- or multiline text | v0.2 preset over core |
| inline | Atomic chips, mentions and autocomplete | v0.2 |
| block | Custom blocks, slash menu, drag and drop, tables and files | v0.3 |
| document | Comments, suggestions, sections and collaboration workflows | After v0.4 |

A profile is a set of schema nodes, commands and defaults, rather than a separate engine. These versions are plans, not claims of availability.

## Decisions

1. Use Kotlin Multiplatform and Compose Multiplatform.
2. Treat Android, iOS, Desktop/JVM and Web/Wasm as first-class v0.1 targets.
3. Keep the model and editing core independent of Compose.
4. Use a block-based hybrid Compose surface, state-based input and granular invalidation.
5. Depend on Compose Foundation, UI and Runtime, without requiring Material 3 in the base UI.
6. Target basic rich text, cross-block selection, canonical JSON and plain text for v0.1.
7. Rewrite the prototype without compatibility with its Kotlin API or legacy JSON.
8. Change documents through commands and transactions.
9. Keep collaboration and heavyweight formats in separate modules.
10. Preserve unknown extension nodes without allowing editing when their codec or renderer is unavailable.

## Outside the original v0.1 scope

Chips, mentions and arbitrary inline composables; tables, images, files, drag and drop and slash menus; Markdown, HTML and DOCX adapters; collaboration, comments and suggestions; a Material UI kit; interchangeable engine adapters; compatibility wrappers; and spreadsheet, canvas, PDF or code-editor model families.

This is a planning boundary, not a statement that no experimental implementation exists.

## Success criteria

The v0.1 target is met when one public KMP artifact graph supports basic rich-text editing across all four target families, core contract results agree, platform IME and selection suites pass, and a single-block edit does not trigger document-wide recomposition or serialization. See the [release gates](stage-9-release-gates.md) and [dated implementation status](implementation-status.md) for recorded evidence.
