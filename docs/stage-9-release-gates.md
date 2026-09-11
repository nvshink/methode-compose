# Stage 9: release gates and publication

The preview release is `0.1.0-preview`. The automated entry point is:

```text
.\gradlew.bat releaseGates --no-configuration-cache
```

The gate defaults to version `0.1.0-preview`; `methodeVersion` may be overridden
for a local release rehearsal.

`releaseGates` runs:

- JVM common contract tests for core, JSON/text formats, Compose state, and test fixtures;
- Android, Desktop/JVM, Wasm, and iOS Arm64 sample compilation;
- publication of every production editor module to `build/release-smoke-repository`;
- an independent KMP consumer build against those publications on Android, JVM, Wasm, and iOS Arm64;
- the active-block p95 benchmark (`<= 5 ms`) in `methode-editor-core`.

Release rehearsal recorded on 2026-09-10: `releaseGates` completed successfully
for `0.1.0-preview`; the four production modules produced 27 POM files and 27
Gradle module metadata files in the disposable local repository.

The publication repository is disposable and contains no credentials. A real release
must provide a signed/credentialed repository separately; the smoke gate only proves
that metadata and target artifacts can be produced and consumed.

## Required manual/device gates

These are release-blocking checks and are intentionally not reported as green by a
headless Gradle build:

| Gate | Required matrix | Evidence |
|---|---|---|
| IME/input | Android Gboard/Samsung/CJK/emoji/voice/hardware; iOS marked text/autocorrection/dictation; Desktop dead keys/key repeat; Wasm composition and focus | recorded test run per target |
| Selection | forward/backward, cross-block, keyboard/pointer/touch, bidi, surrogate pairs, offscreen anchors | target test report |
| Clipboard | internal JSON fragment and plain-text fallback, permission/focus fallback | target test report |
| Accessibility | keyboard traversal, semantics role/name/state, focus order, TalkBack/VoiceOver/desktop screen reader, contrast and reduced motion | screen recording or accessibility report |
| Recomposition | isolated block edit leaves sibling blocks unchanged; 100 mount/unmount cycles retain no subscriptions/buffers | Compose trace/report |
| Performance | input-to-visible-result p95 <= one 60 Hz frame; first viewport of 10,000 blocks does not layout the whole document; no linear retained buffers/subscriptions | benchmark/trace report |

P0/P1 findings stop publication. A release record must link the automated Gradle
output and the manual evidence for every row above.
