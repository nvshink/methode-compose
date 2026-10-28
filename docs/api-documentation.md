# API documentation

Document public Kotlin APIs in English with KDoc next to their declarations. Explain the contract, parameters, return values, failure behavior, lifecycle and platform limitations when relevant; document examples only when they help a caller use the API correctly. Keep KDoc synchronized with behavior and avoid repeating declarations without adding meaning.

Dokka generates a reference for each library module, including the testing module. From the repository root run:

```powershell
.\gradlew.bat :library:methode-editor-core:dokkaGeneratePublicationHtml :library:methode-editor-compose:dokkaGeneratePublicationHtml :library:methode-editor-format-json:dokkaGeneratePublicationHtml :library:methode-editor-format-text:dokkaGeneratePublicationHtml :library:methode-editor-testing:dokkaGeneratePublicationHtml
```

Each module writes its reference to `build/dokka/html/index.html` within that module. Dokka extracts existing KDoc; it does not guarantee that every public declaration is documented. Add or improve KDoc as APIs are reviewed, and verify generated links and examples against the current implementation.
