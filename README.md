# Methode Compose Editor

Methode Compose Editor is a Kotlin Multiplatform library for building document and rich-text editors with Compose Multiplatform. It combines a UI-independent Kotlin editing core with Compose surfaces, platform input adapters, and document formats.

The library is a prototype undergoing a rewrite. Code exists for Android, iOS, Desktop/JVM, and Web/Wasm, but production readiness and the full platform acceptance matrix have not been established. See the dated [implementation status](docs/implementation-status.md) and [release gates](docs/stage-9-release-gates.md).

## Documentation

- [Documentation index](docs/README.md)
- [Business objectives](docs/business-objectives.md)
- [Functional scope](docs/functional-scope.md)
- [Plans, stages, versions and release records](docs/planning/README.md)
- [API documentation and Dokka](docs/api-documentation.md)
- [Changelog](CHANGELOG.md)

The detailed architecture, model and platform documents contain target contracts; implementation and acceptance must be checked separately.

## Using the library in a Gradle project

The preview version is `0.1.0-preview`. Run `bash ./gradlew publicationSmoke --no-configuration-cache`
or `.\gradlew.bat publicationSmoke --no-configuration-cache` on Windows
to publish the preview to `build/release-smoke-repository`. Add that directory
as a Maven repository in your consumer's Gradle settings. The published JVM
and Android artifacts target Java 17. The repository's automated checks use
JDK 25 and Android SDK 37.

- `dev.methode:methode-editor-core:0.1.0-preview` provides the document model, editor session, and input controllers.
- `dev.methode:methode-editor-compose:0.1.0-preview` adds Compose surfaces and exports the core and the Compose dependencies used by its public API.
- `dev.methode:methode-editor-format-json:0.1.0-preview` adds canonical JSON import and export.
- `dev.methode:methode-editor-format-text:0.1.0-preview` adds lossy plain-text export.
- `dev.methode:methode-editor-format-markdown:0.1.0-preview` adds CommonMark and GFM table/task-list import and export.

The [Gradle consumer example](release/consumer/build.gradle.kts) compiles against the locally published coordinates.

## Compose entry point

Three surfaces are available: `MethodeBasicTextField` for label-based inline
editing, experimental `MethodeRichTextField` for real Compose chips in one text
stream, and `MethodeTextField` for documents. See the
[rich field API, size contract and verification status](docs/rich-text-field.md).

```kotlin
val state = rememberMethodeTextFieldState(document)
MethodeTextField(state)
```

### Editor state lifetime and restoration

The document and selection passed to `rememberMethodeTextFieldState` and
`rememberMethodeEditorState` are **initial values**. Likewise, `initialContent`
initializes `rememberMethodeBasicTextFieldState` and
`rememberMethodeRichTextFieldState`. Recomposition with different
initial values does not replace the current content, selection, or undo history.
The state belongs to its composition and is disposed when it leaves it.

To intentionally open or replace a document, change a host-owned identity or
version and put the factory inside a Compose `key`:

```kotlin
key(documentVersion) {
    val state = rememberMethodeTextFieldState(initialDocument = document)
    MethodeTextField(state)
}
```

Changing the key creates a new session from the supplied initial values and
discards the previous session's undo/redo history. Increment the version only
for an intentional replacement, not for each editor change. This is a reset,
not an undoable edit or a merge with local changes. The overload taking an
`EditorSession` instead adapts the session owned by the caller; passing a new
session replaces the adapter. Changing the schema recreates the text-field
session. For `rememberMethodeEditorState(initialDocument, ...)`, changing
capabilities or the clipboard codec also recreates the session. Changing the
text-field clipboard codec recreates its adapter but retains the session.

These factories use `remember`, not `rememberSaveable`: configuration change,
process death, or removing and recreating the composition does not automatically
restore the editor. There is currently no built-in `Saver`. To restore, the host
must persist `state.editor.session.snapshot.document`, and, if desired, its
`selection` and `activeMarks`, using a format that supports its document schema
(for example `CanonicalJsonFormat` from `methode-editor-format-json`). On
recreation, decode and validate the document, construct an `EditorSession` with
the restored document, selection, marks, schema and capabilities, then pass it
to `rememberMethodeEditorState(session)` and render `MethodeEditor`. Handle
missing, invalid, or incompatible saved data in the host. Restored sessions
start with empty undo/redo history and revision zero; transient IME composition,
focus, layout, and pending input are not restored. Persist large documents in
durable storage rather than relying on a platform's limited saved-state bundle.

For custom UI, `EditorTextController` in `methode-editor-core` provides a Compose-independent input bridge. Consult the source and generated API reference for its current contract.
