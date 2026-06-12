# Правила реализации редактора с поддержкой Markdown, JSON, БД и пользовательских форматов

## 1. Цель архитектуры

Редактор должен работать не только с `.md`-файлами, но и с:

- JSON;
- пользовательскими DTO;
- SQLite;
- PostgreSQL;
- REST API;
- protobuf;
- собственным текстовым DSL;
- CRDT-документами;
- комбинированными моделями хранения.

Главный принцип:

> Редактор не должен знать, где и в каком формате хранится документ.  
> UI работает с канонической моделью документа.  
> Форматы и физическое хранилище подключаются через отдельные адаптеры.

---

# 2. Разделение ответственности

Нужно разделить три уровня.

| Уровень | Пример | Ответственность |
|---|---|---|
| Каноническая модель редактора | заголовки, абзацы, списки, chip, inline-ссылки | с чем работает UI |
| Формат документа | Markdown, JSON, XML, DSL, DTO | как документ преобразуется во внешние данные |
| Хранилище | файл, SQLite, PostgreSQL, REST API | где физически сохраняются данные |

Правильная схема:

```text
UI редактора
      ↓
Каноническая модель документа
      ↓
DocumentFormatAdapter
      ↓
Сериализованное представление
      ↓
DocumentStorageAdapter
      ↓
Файл / JSON / SQLite / PostgreSQL / API
```

Не нужно создавать единый интерфейс, который одновременно:

- парсит Markdown;
- пишет JSON;
- сохраняет данные в БД;
- управляет сетью;
- обновляет UI.

---

# 3. Каноническая модель документа

## 3.1. Базовый документ

```kotlin
@Immutable
data class EditorDocument(
    val id: DocumentId,
    val schemaId: String,
    val schemaVersion: Int,
    val fields: PersistentMap<FieldKey, DocumentField>,
    val metadata: PersistentMap<String, JsonElement> = persistentMapOf(),
)
```

## 3.2. Поля документа

```kotlin
sealed interface DocumentField {
    val key: FieldKey
}

data class RichTextField(
    override val key: FieldKey,
    val document: RichTextDocument,
) : DocumentField

data class PlainTextField(
    override val key: FieldKey,
    val value: String,
) : DocumentField

data class ScalarField(
    override val key: FieldKey,
    val value: JsonElement,
) : DocumentField

data class CollectionField(
    override val key: FieldKey,
    val items: PersistentList<DocumentField>,
) : DocumentField

data class CustomField(
    override val key: FieldKey,
    val type: String,
    val payload: JsonElement,
) : DocumentField
```

## 3.3. Rich-text документ

```kotlin
@Immutable
data class RichTextDocument(
    val id: DocumentId,
    val blocks: PersistentList<BlockNode>,
    val metadata: PersistentMap<String, JsonElement> = persistentMapOf(),
)
```

## 3.4. Block nodes

```kotlin
sealed interface BlockNode {
    val id: NodeId
    val attributes: PersistentMap<String, JsonElement>
}

data class ParagraphNode(
    override val id: NodeId,
    val content: PersistentList<InlineNode>,
    override val attributes: PersistentMap<String, JsonElement> =
        persistentMapOf(),
) : BlockNode

data class HeadingNode(
    override val id: NodeId,
    val level: Int,
    val content: PersistentList<InlineNode>,
    override val attributes: PersistentMap<String, JsonElement> =
        persistentMapOf(),
) : BlockNode

data class CodeBlockNode(
    override val id: NodeId,
    val language: String?,
    val text: String,
    override val attributes: PersistentMap<String, JsonElement> =
        persistentMapOf(),
) : BlockNode

data class CustomBlockNode(
    override val id: NodeId,
    val type: String,
    val payload: JsonElement,
    override val attributes: PersistentMap<String, JsonElement> =
        persistentMapOf(),
) : BlockNode
```

## 3.5. Inline nodes

```kotlin
sealed interface InlineNode {
    val id: NodeId
}

data class TextRunNode(
    override val id: NodeId,
    val text: String,
    val marks: PersistentSet<TextMark> = persistentSetOf(),
) : InlineNode

data class InlineTokenNode(
    override val id: NodeId,
    val token: InlineToken,
) : InlineNode

data class InlineEmbedNode(
    override val id: NodeId,
    val type: String,
    val payload: JsonElement,
) : InlineNode
```

---

# 4. Почему нужна каноническая модель

Редактор не должен использовать Markdown-строку как единственный внутренний state.

Markdown удобен для хранения и raw-режима, но неудобен как универсальная внутренняя модель:

- заголовки приходится постоянно распознавать по `#`;
- сложные chip трудно хранить без расширений;
- пользовательские JSON-поля сложно выразить в одном тексте;
- совместное редактирование дерева становится сложнее;
- при каждом изменении приходится пересчитывать диапазоны;
- разные хранилища требуют разной структуры данных.

Каноническая модель решает эти проблемы:

```text
Markdown
JSON
DTO
Database rows
CRDT
        ↓
DocumentFormatAdapter
        ↓
EditorDocument
        ↓
UI редактора
```

---

# 5. Адаптер формата документа

## 5.1. Общий интерфейс

```kotlin
interface DocumentFormatAdapter<Source> {
    val formatId: String

    val capabilities: DocumentFormatCapabilities

    fun decode(
        source: Source,
        previousDocument: EditorDocument? = null,
    ): DecodeResult

    fun encode(
        document: EditorDocument,
        options: EncodeOptions = EncodeOptions.Default,
    ): EncodeResult<Source>
}
```

## 5.2. Capabilities

```kotlin
data class DocumentFormatCapabilities(
    val hasRawSource: Boolean,
    val supportsSourceMap: Boolean,
    val supportsLosslessRoundTrip: Boolean,
    val supportsIncrementalDecode: Boolean,
    val supportsStructuredEditing: Boolean,
    val supportedNodeTypes: Set<String>,
)
```

## 5.3. Результат декодирования

```kotlin
data class DecodeResult(
    val document: EditorDocument?,
    val diagnostics: List<DocumentDiagnostic>,
    val sourceMap: DocumentSourceMap? = null,
    val status: DecodeStatus,
)

enum class DecodeStatus {
    Success,
    PartiallyDecoded,
    InvalidSource,
}
```

## 5.4. Примеры адаптеров

### Markdown

```kotlin
class MarkdownDocumentAdapter(
    private val tokenCodecs: List<InlineTokenCodec>,
    private val extensions: List<MarkdownExtension>,
) : DocumentFormatAdapter<String>
```

### JSON

```kotlin
class JsonDocumentAdapter(
    private val schema: DocumentSchema,
    private val nodeCodecs: DocumentNodeCodecRegistry,
    private val json: Json,
) : DocumentFormatAdapter<JsonElement>
```

### Пользовательский DTO

```kotlin
class ArticleDocumentAdapter :
    DocumentFormatAdapter<ArticleDto> {

    override val formatId: String = "article-dto"

    override fun decode(
        source: ArticleDto,
        previousDocument: EditorDocument?,
    ): DecodeResult {
        // DTO → EditorDocument
    }

    override fun encode(
        document: EditorDocument,
        options: EncodeOptions,
    ): EncodeResult<ArticleDto> {
        // EditorDocument → DTO
    }
}
```

### Protobuf

```kotlin
class ProtobufDocumentAdapter :
    DocumentFormatAdapter<ByteArray>
```

---

# 6. Адаптер физического хранилища

## 6.1. Общий интерфейс

```kotlin
interface DocumentStorageAdapter<Key, Stored> {
    suspend fun load(
        key: Key,
    ): StoredDocument<Stored>

    suspend fun save(
        key: Key,
        expectedRevision: Revision?,
        value: Stored,
    ): SaveResult
}
```

```kotlin
data class StoredDocument<T>(
    val value: T,
    val revision: Revision?,
    val metadata: Map<String, String> = emptyMap(),
)
```

## 6.2. Примеры

### Markdown-файл

```kotlin
class MarkdownFileStorageAdapter :
    DocumentStorageAdapter<Path, String>
```

### JSON-файл

```kotlin
class JsonFileStorageAdapter :
    DocumentStorageAdapter<Path, JsonElement>
```

### SQLite

```kotlin
class SqliteJsonStorageAdapter(
    private val queries: DocumentQueries,
) : DocumentStorageAdapter<DocumentId, JsonElement>
```

### PostgreSQL

```kotlin
class PostgresArticleStorageAdapter :
    DocumentStorageAdapter<ArticleId, ArticleDto>
```

## 6.3. Поток данных

### Загрузка

```text
DocumentStorageAdapter.load()
        ↓
DocumentFormatAdapter.decode()
        ↓
EditorDocument
        ↓
UI
```

### Сохранение

```text
UI transaction
        ↓
EditorDocument
        ↓
DocumentFormatAdapter.encode()
        ↓
DocumentStorageAdapter.save()
```

---

# 7. Не связывать UI напрямую с БД

Плохой вариант:

```kotlin
HeadingTextField(
    value = articleEntity.title,
    onValueChange = {
        database.articleQueries.updateTitle(it)
    },
)
```

Проблемы:

- UI зависит от структуры БД;
- сложно сделать undo/redo;
- сложно реализовать optimistic update;
- сложно группировать изменения в транзакции;
- сложно подключить collaboration;
- изменение схемы БД затрагивает UI;
- невозможно переиспользовать редактор.

Правильный вариант:

```text
UI
 ↓
EditorTransaction
 ↓
EditorDocument
 ↓
Debounced save pipeline
 ↓
DocumentFormatAdapter
 ↓
DocumentStorageAdapter
```

---

# 8. Schema registry

## 8.1. Назначение

Schema определяет:

- какие блоки разрешены;
- какие inline-узлы разрешены;
- какие вложения разрешены;
- какие атрибуты обязательны;
- какие команды доступны;
- как нормализовать документ;
- как валидировать структуру.

```kotlin
interface DocumentSchema {
    val schemaId: String

    val currentVersion: Int

    fun validate(
        document: EditorDocument,
    ): List<DocumentDiagnostic>

    fun normalize(
        document: EditorDocument,
    ): EditorDocument

    fun isAllowed(
        parent: DocumentNode?,
        child: DocumentNode,
    ): Boolean

    fun availableCommands(
        context: EditorContext,
    ): List<EditorCommand>
}
```

## 8.2. Ограничение toolbar

Если формат не умеет сохранять таблицы, toolbar не должен позволять вставить таблицу.

Иначе возникнет потеря данных:

```text
Пользователь добавил таблицу
        ↓
Serializer не поддерживает таблицы
        ↓
После сохранения таблица исчезла
```

---

# 9. Registry для пользовательских узлов

## 9.1. JSON-структура

Пример пользовательского блока:

```json
{
  "type": "callout",
  "version": 1,
  "id": "block-7d2a",
  "attributes": {
    "style": "warning"
  },
  "content": [
    {
      "type": "text",
      "text": "Проверь параметры подключения"
    }
  ]
}
```

Пример inline-token:

```json
{
  "type": "inline-token",
  "version": 1,
  "id": "token-a31f",
  "attributes": {
    "tokenType": "issue",
    "label": "DEV-142",
    "payload": "issue://DEV-142"
  }
}
```

## 9.2. Codec

```kotlin
interface DocumentNodeCodec<T : DocumentNode> {
    val type: String

    val version: Int

    fun decode(
        json: JsonObject,
    ): T

    fun encode(
        node: T,
    ): JsonObject

    fun migrate(
        fromVersion: Int,
        json: JsonObject,
    ): JsonObject
}
```

```kotlin
class DocumentNodeCodecRegistry(
    codecs: List<DocumentNodeCodec<*>>,
) {
    fun decode(json: JsonObject): DocumentNode

    fun encode(node: DocumentNode): JsonObject
}
```

---

# 10. Сохранение неизвестных типов и полей

## 10.1. Unknown nodes

Старая версия приложения не должна удалять новые неизвестные блоки.

```kotlin
data class UnknownBlockNode(
    override val id: NodeId,
    val originalType: String,
    val rawPayload: JsonObject,
    override val attributes: PersistentMap<String, JsonElement> =
        persistentMapOf(),
) : BlockNode
```

```kotlin
data class UnknownInlineNode(
    override val id: NodeId,
    val originalType: String,
    val rawPayload: JsonObject,
) : InlineNode
```

UI может показать placeholder:

```text
[ Unsupported block: diagram ]
```

При сохранении serializer обязан вернуть исходный `rawPayload`.

## 10.2. Правило

> Неизвестный тип нельзя молча удалить.  
> Его нужно сохранить и вернуть обратно при сериализации.

---

# 11. Версионирование и миграции

## 11.1. Версия документа

```json
{
  "schemaId": "article",
  "schemaVersion": 3,
  "documentId": "doc-42",
  "fields": {}
}
```

## 11.2. Версия узла

```json
{
  "type": "callout",
  "version": 2,
  "attributes": {}
}
```

## 11.3. Migration API

```kotlin
interface DocumentMigration {
    val schemaId: String

    val fromVersion: Int

    val toVersion: Int

    fun migrate(
        source: JsonElement,
    ): JsonElement
}
```

## 11.4. Правила миграций

1. Миграции выполняются последовательно.
2. Исходные данные не перезаписываются до успешного завершения.
3. Каждая миграция покрывается unit-тестами.
4. Миграции должны быть детерминированными.
5. Downgrade либо поддерживается явно, либо запрещается.
6. Unknown nodes сохраняются после миграции.

---

# 12. Semantic и byte-perfect round-trip

## 12.1. Semantic round-trip

После цикла:

```text
parse → document model → serialize → parse
```

структура остаётся эквивалентной.

Например:

```md
# Heading

Text
```

может быть преобразовано в:

```md
# Heading
Text
```

Смысл сохранился, но форматирование изменилось.

## 12.2. Byte-perfect round-trip

После цикла строка остаётся полностью идентичной:

```text
parse → edit unrelated block → serialize
```

Для этого потребуются:

- concrete syntax tree;
- trivia: пробелы, переносы строк и комментарии;
- source slices;
- source map;
- opaque ranges;
- частичная пересборка только изменённых областей.

## 12.3. Правило MVP

На первом этапе допустимо:

```kotlin
supportsLosslessRoundTrip = false
```

Serializer может нормализовать форматирование, если это явно задокументировано.

---

# 13. Raw-режим

## 13.1. Когда он доступен

Raw-режим нужен только для текстовых форматов.

### Markdown

```text
Raw Markdown ↔ Rendered Editor
```

### JSON

```text
Raw JSON ↔ Structured Editor
```

### БД

Для таблиц БД raw-режим обычно отсутствует.

```kotlin
data class DocumentFormatCapabilities(
    val hasRawSource: Boolean,
)
```

```kotlin
if (adapter.capabilities.hasRawSource) {
    ModeSwitcher(
        modes = listOf(
            Source,
            Rendered,
            SplitPreview,
        ),
    )
} else {
    ModeSwitcher(
        modes = listOf(
            Rendered,
            ReadOnly,
        ),
    )
}
```

## 13.2. Невалидный raw source

Пользователь может временно написать некорректный JSON или DSL.

```json
{
  "title": "Документ",
  "body":
}
```

Нельзя:

1. получить ошибку;
2. взять последнюю валидную модель;
3. сериализовать её;
4. затереть пользовательский ввод.

Правильная модель:

```kotlin
sealed interface SourceEditorState {
    data class Valid(
        val rawSource: String,
        val document: EditorDocument,
        val sourceMap: DocumentSourceMap?,
    ) : SourceEditorState

    data class Invalid(
        val rawSource: String,
        val lastValidDocument: EditorDocument?,
        val diagnostics: List<DocumentDiagnostic>,
    ) : SourceEditorState
}
```

Пока source невалиден:

- raw-текст сохраняется;
- diagnostics отображаются;
- preview показывает последнюю валидную версию;
- переход в visual mode можно временно заблокировать;
- autosave raw source допустим как draft.

---

# 14. Стабильные ID

Нельзя использовать позицию блока как identity:

```text
block[0]
block[1]
block[2]
```

После вставки нового блока индексы изменятся.

Правильно:

```json
{
  "id": "block-01JX...",
  "type": "paragraph"
}
```

Stable IDs нужны для:

- точечного обновления UI;
- `LazyColumn`;
- undo/redo;
- source map;
- сложных chips;
- collaboration;
- миграций;
- ссылок;
- восстановления selection;
- сопоставления узлов после повторного parse.

## 14.1. Повторное использование ID при parse

```kotlin
fun decode(
    source: String,
    previousDocument: EditorDocument?,
): DecodeResult
```

Сопоставлять узлы можно по:

- source range;
- типу;
- содержимому;
- соседям;
- embedded ID.

---

# 15. Collaboration

## 15.1. Главный принцип

Совместное редактирование должно работать поверх канонической модели, а не поверх DTO БД.

```text
UI
 ↓
EditorTransaction
 ↓
EditorDocument
 ↓
CollaborationAdapter
 ↓
CRDT / OT / custom sync
```

## 15.2. Структура shared state

```text
document fields      → map
block order          → sequence
blocks by stable ID  → map
text inside block    → collaborative text
node attributes      → map
inline nodes         → sequence
presence             → отдельный ephemeral-канал
```

## 15.3. Source of truth

Нельзя одновременно держать два независимых источника истины:

```text
Markdown string
и
structured document tree
```

Нужно выбрать один режим.

### Raw-first

```text
Raw source = source of truth
       ↓
parse
       ↓
visual preview
```

### Structured-first

```text
Document tree = source of truth
       ↓
serialize
       ↓
Markdown / JSON / DB
```

### Hybrid

Допустим только при правилах:

1. Перед переходом из raw в rendered source валидируется.
2. После успешного parse дерево становится canonical state.
3. В rendered mode source обновляется serializer-ом.
4. Если raw source невалиден, rendered mode не получает управление.
5. Переключение режима оформляется как контролируемая транзакция.

---

# 16. Хранение в БД

## 16.1. Базовый вариант

Для первой версии лучше хранить весь документ как JSON blob.

```sql
documents
---------
id
schema_id
schema_version
content_json
revision
created_at
updated_at
```

Дополнительно:

```sql
document_search_index
---------------------
document_id
plain_text
title
tags
updated_at
```

Для ссылок:

```sql
document_links
--------------
source_document_id
target_type
target_id
```

## 16.2. Преимущества

- атомарное сохранение;
- простые миграции;
- удобный offline-кеш;
- удобный экспорт;
- snapshots;
- collaboration;
- независимость UI от SQL;
- возможность добавить отдельные индексы.

## 16.3. Когда нормализовать блоки

Хранить блоки отдельно стоит, если:

- нужен частичный запрос блоков;
- документы очень большие;
- нужна частичная загрузка;
- блоки имеют отдельные ACL;
- сервер анализирует блоки;
- блоки используются в разных документах;
- sync требует block-level snapshots.

```sql
document_blocks
---------------
id
document_id
position
type
payload_json
revision
```

Даже при этом SQL скрывается за `DocumentStorageAdapter`.

---

# 17. Предлагаемая структура модулей

```text
library/
├── document-core/
├── document-compose/
├── document-format-markdown/
├── document-format-json/
├── document-storage-file/
├── document-storage-sqlite/
├── document-storage-postgres/
├── document-collaboration-core/
├── document-collaboration-testkit/
└── document-collaboration-yjs-js/
```

## 17.1. `document-core`

Не зависит от:

- Markdown;
- Compose;
- JSON parser implementation;
- SQL;
- CRDT;
- сети.

Содержит:

- `EditorDocument`;
- `DocumentField`;
- block nodes;
- inline nodes;
- schema;
- transactions;
- selection;
- undo/redo;
- diagnostics;
- stable IDs.

## 17.2. `document-format-markdown`

Содержит:

- parse;
- serialize;
- source map;
- diagnostics;
- raw mode bridge;
- Markdown extensions;
- inline-token support.

## 17.3. `document-format-json`

Содержит:

- JSON adapter;
- registry;
- polymorphic node codecs;
- unknown node preservation;
- migrations;
- semantic round-trip tests.

## 17.4. `document-storage-*`

Отдельные physical storage adapters.

---

# 18. Порядок реализации

## Этап 1. Каноническая модель

Реализовать:

- `EditorDocument`;
- `DocumentField`;
- `RichTextDocument`;
- block nodes;
- inline nodes;
- stable IDs;
- schema;
- diagnostics.

## Этап 2. Транзакции

Реализовать:

- insert text;
- delete text;
- insert block;
- delete block;
- split block;
- merge blocks;
- insert inline token;
- delete inline token;
- update attributes;
- undo/redo.

## Этап 3. JSON adapter

Начинать лучше с JSON:

- registry;
- discriminated node objects;
- unknown nodes;
- versions;
- migrations;
- semantic round-trip tests.

## Этап 4. Markdown adapter

Добавить:

- parse;
- serialize;
- source map;
- diagnostics;
- raw mode;
- rendered mode;
- invalid raw source;
- controlled mode switching.

## Этап 5. Storage adapters

Добавить:

- file;
- SQLite JSON blob;
- revision;
- optimistic save;
- debounce;
- autosave pipeline.

## Этап 6. Пользовательские adapters

Создать sample:

```kotlin
ArticleDto ↔ EditorDocument
```

Поля:

```text
title
body
status
tags
```

## Этап 7. Collaboration

После стабилизации транзакций:

- локальные операции;
- remote patches;
- offline queue;
- reconnect;
- convergence tests;
- presence.

---

# 19. Обязательные правила для Codex

```md
## Rules for custom document formats

1. The editor core MUST NOT depend on Markdown, JSON, SQL, file APIs, or a CRDT implementation.
2. The editor MUST operate on a canonical structured document model.
3. Document format conversion MUST be implemented through DocumentFormatAdapter<Source>.
4. Physical persistence MUST be implemented through DocumentStorageAdapter<Key, Stored>.
5. Markdown, JSON, DTO, and database storage MUST be separate adapters.
6. Raw editing MUST only be enabled for formats with textual source.
7. Invalid raw source MUST never be silently overwritten by the last valid serialized document.
8. Every node MUST have a stable ID.
9. Every serialized document MUST include schemaId and schemaVersion.
10. Custom node payloads MUST be JSON-serializable.
11. Unknown nodes and unknown fields MUST be preserved losslessly whenever possible.
12. Custom node codecs MUST be registered explicitly.
13. UI renderers MUST be separate from serializers.
14. Unsupported editor commands MUST be disabled according to schema and format capabilities.
15. Collaboration MUST operate on canonical transactions or shared structures, not on database DTOs.
16. The library MUST distinguish semantic round-trip from byte-perfect round-trip.
17. Storage adapters MUST support revisions or another optimistic-concurrency mechanism.
18. Database schemas MUST NOT leak into UI components.
19. Markdown parsing MUST NOT leak into document-core.
20. CRDT-specific classes MUST NOT leak into document-core.
```

---

# 20. Готовый prompt для Codex

```text
Проанализируй текущую реализацию редактора и адаптируй архитектуру так, чтобы
Markdown был только одним из подключаемых форматов, а не внутренней моделью
редактора.

Используй требования из файла custom-document-formats-plan.md.

Сначала выполни только архитектурный этап:
1. проанализируй существующие модули и зависимости;
2. найди места, где Markdown, JSON, SQL или DTO протекают в editor core;
3. предложи итоговую каноническую модель EditorDocument;
4. предложи структуру DocumentField, RichTextDocument, BlockNode и InlineNode;
5. добавь DocumentFormatAdapter<Source>;
6. добавь DocumentStorageAdapter<Key, Stored>;
7. добавь DocumentFormatCapabilities;
8. добавь schemaId, schemaVersion и stable NodeId;
9. добавь UnknownBlockNode и UnknownInlineNode;
10. создай docs/architecture-custom-formats.md;
11. создай docs/implementation-status.md;
12. добавь ADR о разделении editor core, format adapters и storage adapters;
13. перечисли изменённые файлы;
14. перечисли риски и технический долг;
15. запусти сборку и тесты.

Не начинай реализацию Markdown parser, collaboration или SQL storage до завершения
архитектурного этапа.
Не добавляй networking.
Не привязывай editor core к JSON parser implementation.
Не используй Markdown-строку как единственный state визуального редактора.
Не смешивай формат документа и физическое хранилище.
```

---

# 21. Итоговая архитектура

```text
                           ┌───────────────────────────┐
                           │       document-core       │
                           │ EditorDocument            │
                           │ fields                    │
                           │ nodes                     │
                           │ schema                    │
                           │ transactions              │
                           │ selection                 │
                           │ undo/redo                  │
                           └─────────────┬─────────────┘
                                         │
          ┌──────────────────────────────┼──────────────────────────────┐
          │                              │                              │
┌─────────▼────────────┐      ┌──────────▼──────────┐        ┌─────────▼────────────┐
│ format-markdown      │      │ format-json         │        │ custom DTO adapter   │
│ parse                │      │ registry            │        │ ArticleDto           │
│ serialize            │      │ migrations          │        │ protobuf             │
│ source map           │      │ unknown nodes       │        │ custom DSL           │
└─────────┬────────────┘      └──────────┬──────────┘        └─────────┬────────────┘
          │                              │                              │
          └──────────────────────────────┼──────────────────────────────┘
                                         │
                           ┌─────────────▼─────────────┐
                           │    storage adapters       │
                           │ file                      │
                           │ SQLite                    │
                           │ PostgreSQL                │
                           │ REST API                  │
                           └─────────────┬─────────────┘
                                         │
                           ┌─────────────▼─────────────┐
                           │ collaboration adapters    │
                           │ CRDT / OT / custom sync   │
                           │ presence                  │
                           └───────────────────────────┘
```

Главный принцип:

> Редактор должен быть редактором структурированных документов с подключаемыми форматами и хранилищами.  
> Markdown — важный, но необязательный plugin-модуль.
