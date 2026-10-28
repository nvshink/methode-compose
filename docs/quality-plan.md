# Quality, testing and risks

## 1. Release gates

Every release requires common core unit/property tests on Android host, JVM and iOS/Wasm-compatible runners; target compilation, publication and external consumer smoke; canonical JSON/schema/migration fixtures; headless command/transaction tests; Compose input/selection/clipboard suites for each platform family; accessibility checks for new renderers; dependency graph and binary-size comparisons; and macro/micro performance comparisons against a recorded baseline. Screenshot tests do not replace editing behavior tests.

### Automated checks recorded on 2026-10-02

- Core JVM: 93/93 passed, including both p95 5 ms performance assertions and atomic finalSelection rollback/undo/redo.
- Compose JVM: 48/48 passed, including stale Enter callback, cross-range echo, rich-paste edge splice/marks/single undo, toggle descendants and insertion after atom.
- JSON: 12/12 passed; plain text: 5/5 passed.
- Desktop/JVM library/sample and Android library/debug APK compiled; Wasm library/sample compile/link and webpack passed.
- Kotlin/Native iOS Arm64 library and sample klib cross-compilation passed; Apple final linking and runtime were not verified.
- The 10,000-block lazy text-buffer lifecycle test improved from 98.394 s to 0.372 s after linearizing EditorTextController.hosts and holder projection. Unchanged assertions check zero retained buffers before host request and one active-host buffer afterward; this is not a full 10,000-block editing workload.

Wasm IAB smoke on 2026-10-02 passed render, exactly one textarea, pointer caret, WEB → Enter → NEXT in a new suffix block, boundary Backspace merge, Ctrl+Z/Ctrl+Shift+Z, plain-text and internal JSON copy/cut, table TSV/structured copy, grid-preserving delete/undo, row-major Tab, cross-block Shift+Right and UTF-16 emoji editing. A repeat browser check confirmed two-paragraph rich paste with one undo/redo and focus restoration after repeated drag through a table. Copying that range preserves the complete table in JSON and TSV.

Pixel 7 Pro passed Gboard typing, Enter, boundary Backspace, undo/redo, touch long-press/drag across two paragraphs with handles and range deletion. Windows Desktop passed native typing, Enter/Backspace, mouse range across three blocks, cut/paste and one undo/redo after paste. See [runtime evidence](evidence/README.md).

Android also passed caret visibility when the IME opens, manual scrolling without snap-back, touch edge-autoscroll with an offscreen anchor, native hardware cut/paste/undo/redo and Gboard candidate replacement.

These checks do not cover CJK IME, screen readers, offscreen drag/autoscroll on other platforms, the full lifecycle matrix or cross-application clipboard. An iOS environment was unavailable; Apple final linking and real input remain mandatory gates. Full target and runtime acceptance remains a release gate.

## 2. Core model

Test valid/invalid grammar and duplicate IDs; normalization idempotence and bounded passes; selection mapping after insert/delete/split/merge/wrap/lift/move; transaction atomicity, revision order and minimal changedNodeIds; undo/redo grouping and selection restoration; random command sequences that never commit invalid documents; and deterministic equality of common fixtures across targets.

## 3. IME/input matrix

For v0.2, test the two surfaces separately:

- MethodeBasicTextField: marks, chips, bullet/ordered lists, exit from an empty item, prohibition of code/custom blocks and no cross-block selection.
- MethodeTextField: paragraph → code → ordered list, cross-block Enter/Backspace/Delete/arrows, code newline, block renderer registry, one persistent native input backend and focus restoration.

Both surfaces use the same core model with distinct capability policies.

Android: Gboard, Samsung Keyboard, CJK, emoji, autocorrect, voice and hardware keyboard.

iOS: marked text, autocorrection, dictation, emoji, software/hardware keyboard.

Desktop: Windows/macOS/Linux shortcuts, dead keys, key repeat, clipboard and pointer selection.

Web/Wasm: Chromium, Firefox and Safari where supported by the published target baseline; composition, browser shortcuts, clipboard permission/fallback and focus restoration.

Common scenarios: composition across marks, Enter/Backspace at block boundaries, focus loss, undo during/after composition, lazy disposal/re-entry and constraint rejection.

## 4. Selection

- Forward/backward within and across blocks.
- Row-major selection across table cells; the entire table when crossing its outer boundary.
- Atomic divider or unknown extension within a mixed range.
- Keyboard and touch/pointer extension; selection across headings and list items.
- Split/merge/delete mapping and offscreen anchor survival.
- Drag with auto-scroll beyond the viewport.
- Node/block/all selection in supported phases.
- Bidi text and surrogate pairs; accessibility focus does not corrupt editor selection.

## 5. Clipboard and formats

v0.2 tests internal JSON fragments, plain text, atomic chip payloads and code blocks on every target. Later adapters add a Markdown/HTML corpus, sanitization, losses, unknown nodes and source ranges.

Canonical and clipboard inputs enforce depth and size limits. Unsafe URLs, executable HTML/SVG, host commands and malformed internal fragments must not reach the committed document.

## 6. Compose performance budgets

Record reference hardware and runtime per platform. Initial v0.x budgets:

| Scenario | Budget |
|---|---|
| Core edit of active text block in document of at most 1,000 blocks | p95 ≤ 5 ms |
| Input to visible result | p95 ≤ one 60 Hz frame |
| Isolated block edit | No recomposition of unchanged siblings |
| Open 10,000 simple blocks | First viewport without composing or laying out every block |
| 100 mount/unmount cycles | No linear retained subscriptions/buffers |
| JSON export | No implicit export on every keystroke |

Budgets change only on measured evidence and an ADR. Profile benchmark failures before adding caches or custom layout.

## 7. Accessibility

Check each renderer for keyboard operation, semantics role/name/state, focus order, screen-reader announcements, contrast and reduced motion. Manual TalkBack/VoiceOver and desktop screen-reader scenarios are milestone gates. Atomic and custom nodes always have a text fallback and a way to leave using keyboard navigation.

## 8. Collaboration quality

The multi-peer harness tests concurrent insert/delete/move, offline peers, local-only undo, unknown nodes, schema mismatch, crashes before/after ACK and deterministic canonical export. Network tests do not replace the in-memory convergence suite.

## 9. Principal risks

| Risk | Gate or mitigation |
|---|---|
| IME buffer reset | Composition-safe reconciliation tests |
| Cross-block cursor drift | Stable positions and mapping fixtures |
| Focus loss during lazy disposal | Viewport and focus restoration tests |
| Recomposition storm | Changed-node instrumentation and tracing |
| O(n) document copy per key | Profiler and structural sharing behind the API |
| Platform behavior divergence | Shared contracts and platform input suites |
| Unknown-node corruption | Opaque round-trip fixtures |
| Unsafe import or clipboard | Validation, limits and sanitizer adapters |
| Over-generalized extension API | Add contracts with the first feature |

## 10. Severity

- P0: data loss/leak, executable unsafe input or unrecoverable corruption — stop release.
- P1: broken supported input, selection, history or accessibility flow — block release.
- P2: feature-specific defect with a safe workaround — only as a documented limitation.
- P3: cosmetic issue — backlog.
