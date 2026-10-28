# Phased implementation plan

This is a delivery plan, not a claim that the listed versions have been released. Consult the [dated status](implementation-status.md) and [release gates](stage-9-release-gates.md) for evidence.

## 1. Execution rules

- The implementation is new; the legacy Kotlin API and model are not extended or turned into a compatibility layer.
- A phase starts only after the previous phase's exit gate is green.
- A module is created with its first behavior, test suite and public entry point.
- Android, iOS, Desktop/JVM and Web/Wasm complete the same phase; deferring a target does not count as completion.
- Verify the Compose performance contract from the first editable vertical slice.
- Reduce feature scope before compromising data safety, IME, selection, accessibility or deterministic core behavior.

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

## Phase 0. Documentation reset and legacy baseline

**Goal:** make the Compose/KMP direction the only active decision.

Work: accept ADR-004 and the agreed documentation; record a green legacy build, tests and semantic fixtures; determine whether production legacy documents exist; create the `legacy-kmp-prototype-final` tag; and freeze new features in existing modules.

Exit gate: no active web-first requirements in docs; reproducible baseline; documented data decision and fixtures.

## Phase 1. New KMP workspace and pure core model

**Modules:** `methode-editor-core`, `methode-editor-format-json`, `methode-editor-format-text`, `methode-editor-testing`.

Work: create new modules alongside legacy code without package or API reuse; configure Android, iOS, JVM/Desktop and Wasm browser targets; implement the immutable document model, namespaced schema and stable IDs; add v0.1 doc, paragraph, heading, bullet/ordered list, list item and text nodes; add bold, italic, inline code and link marks; implement structural validation, deterministic normalization, canonical JSON v1 and plain-text adapter; and run shared contract tests on all targets.

Exit gate: golden JSON round-trip, invalid-schema diagnostics, normalization idempotence and identical common contract results across the target matrix; no Compose dependency in core.

## Phase 2. Transactions, selection and history

**Goal:** a complete headless editing pipeline.

Work: implement EditorSession, immutable snapshots and subscription lifecycle; text, block, mark and list commands; text/node/block/all selection with cross-block mapping; applied/rejected results and EditorChange.changedNodeIds; history grouping, inverse operations and undo/redo selection restoration; constraints, policy hooks and extension-aware plain-text projection; and property/fuzz command sequences.

Exit gate: every command works headless; rejection leaves state unchanged; undo/redo restores document and selection; random accepted sequences never create a schema-invalid document; single-block transactions report the minimal changed-node set.

## Phase 3. Compose read-only renderer and state adapter

**Module:** `methode-editor-compose`.

Work: implement stable MethodeEditorState and subscription lifecycle; the UI-neutral EditorTextController and public text-host state contract; per-node observable holders keyed by NodeId; a lazy viewport with stable keys and content types; Foundation-only theme and renderer slots; read-only paragraph, heading, list and mark rendering; semantics and selection-visualization foundations; and a common sample shell for all four platform families.

Exit gate: a 10,000-block fixture composes only the viewport; isolated changes do not recompose unchanged visible blocks; mount/unmount leaves no subscriptions; screenshot and semantics fixtures pass target-appropriate tests.

## Phase 4. Editable blocks and input pipeline — v0.1

**Goal:** production-testable basic rich text on all targets.

Work:

- Thin MethodeEditorState adapter over EditorTextController.
- State-based Compose input per editable block; committed text deltas become minimal core transactions through the controller.
- IME-composition-safe reconciliation in the core controller.
- Enter/Backspace split and merge, focus handoff and cross-block keyboard/touch selection and deletion.
- Bold, italic, inline-code and link commands; list wrap, lift and continuation.
- Internal JSON fragments and plain-text clipboard.
- State save/reset contract, Material sample UI and custom UI integration without the default renderer.
- Android, iOS, Desktop and Web platform suites.

Exit gate: the [IME/input matrix](quality-plan.md) is green; forward/backward cross-block selection, copy, delete and undo work; one-block edits do not recompose siblings; local input p95 meets the frame budget; the base artifact excludes Material, Markdown/HTML and collaboration dependencies; and published consumer smoke passes on every target.

Planned release: `0.1.0` preview.

## Phase 5. Two Compose editing surfaces — v0.2

Work:

- Shared EditorSession pipeline: input → input rules → command → transaction → normalization → selection mapping.
- CodeBlockNode, ChipNode, public TextHost and block-type command.
- MethodeBasicTextField as one logical surface with marks, chips and bullet/ordered lists.
- MethodeTextField as a document surface with paragraph, heading, code and list blocks, cross-block selection and focus handoff.
- Realtime rules for `**`, `*`, backticks, list prefixes, `# ` and code fences.
- Atomic chip deletion, copy and paste, and canonical JSON payload round-trip.
- Extensible Compose renderer registry with custom-block fallback.
- Seamless Enter, Backspace, Delete and arrow navigation across text hosts and the lazy viewport.

Exit gate: an atomic entity cannot be split by the caret; internal copy/paste preserves payload; the paragraph/code/list scenario preserves selection and history; the basic surface rejects unsupported blocks; and the Compose registry and lazy focus work without text loss.

Planned release: `0.2.0` preview. Markdown and HTML adapters move to the next stage.

## Phase 6. Advanced entities and rich formats — v0.3

Work: mentions, autocomplete and remote entity resolution; rich clipboard, a Markdown subset and sanitized HTML import/export; format diagnostics, losses and source ranges; block selection, slash-command discovery and drag and drop; nested custom blocks, images/files and renderer isolation; tables only after a separate schema and selection spike.

Exit gate: drag and drop and history preserve IDs; lazy disposal does not lose focus or selection; custom nodes have keyboard and screen-reader fallbacks; large-document budgets are green.

Planned release: `0.3.0` preview.

## Phase 7. Collaboration spike and implementation — v0.4

Work: compare at least two KMP-safe merge approaches; accept an ADR selecting one first implementation; implement transaction mapping, origins and local-only undo; provider status, presence, offline outbox and reconnect/ACK; schema handshake, generation migration and a multi-peer harness.

Exit gate: mandatory [collaboration scenarios](collaboration.md) converge across the target matrix; crashes and reconnects do not lose acknowledged or pending local work.

Planned release: `0.4.0` preview.

## Phase 8. Document workflows and format platform — v0.5

Work: comments, suggestions and restricted/form-fill policies; a public third-party adapter conformance suite; source maps and preservation containers; a synchronized Markdown decision gate; a DOCX spike with explicit losses; and sections/print view without changing canonical content.

Exit gate: third-party adapters and extensions work without internal imports; anchors survive edits; no false lossless claims; print and pagination remain view-only.

Planned release: `0.5.0` preview.

## Phase 9. 1.0 hardening

Freeze public exports and canonical JSON v1; establish semver and migration policy for the new API; perform accessibility, security and recovery review; maintain performance baselines in CI for all targets; provide telemetry hooks without document content; and deliver end-to-end samples and publication provenance.

Exit gate: no open P0/P1; target/support matrix published; consumer and migration suites green; every released schema version has migration fixtures.
