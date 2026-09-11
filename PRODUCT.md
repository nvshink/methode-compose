# Product

## Register

product

## Users

Kotlin Multiplatform teams building native Compose editors on Android, iOS,
Desktop/JVM and Web/Wasm. They need one rich-text editing model and command
contract instead of separate platform implementations.

## Product Purpose

Methode Compose Editor is a configurable KMP rich-text editor library with a
pure Kotlin editing core, Compose Multiplatform UI, canonical JSON and explicit
format diagnostics. Success means predictable editing behavior across targets,
including keyboard, IME, selection, clipboard and accessibility workflows.

## Brand Personality

Precise, calm, capable. The product should make editing feel direct and
trustworthy, with controls that are familiar to experienced tool users.

## Anti-references

Do not present the editor as a Notion clone, a WebView wrapper, or a collection
of unrelated platform editors. Avoid decorative UI, hidden mutations, and
toolbars that sacrifice discoverability for novelty.

## Design Principles

- Keep the editing surface focused on the document.
- Make every mutation an explicit, reversible command.
- Prefer familiar platform affordances and clear feedback.
- Keep platform differences at the input and accessibility boundaries.
- Preserve document data and selection state through every edit.

## Accessibility & Inclusion

Support keyboard navigation, visible focus, semantic names and states, logical
focus order, screen-reader announcements, sufficient contrast and reduced-motion
behavior. Editing must work with IME composition, CJK text, emoji, surrogate
pairs and hardware keyboards.
