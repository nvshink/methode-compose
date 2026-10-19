# Форматы, версии и сохранность данных

## 1. Представления

1. **Canonical JSON** — versioned portable snapshot.
2. **Runtime editor snapshot** — selection, revision и history state; не storage format.
3. **Compose view state** — buffers, focus, composition и layout; не сериализуется.
4. **Collaboration state** — mergeable updates; не заменяет canonical export.

Operation log и UI event stream также не являются форматом документа.

## 2. Format adapter

```kotlin
interface DocumentFormatAdapter<Source> {
    val id: FormatId
    val capabilities: FormatCapabilities
    fun decode(source: Source, context: DecodeContext): DecodeResult
    fun encode(document: RichTextDocument, context: EncodeContext): EncodeResult<Source>
}
```

Capabilities фиксируют import/export, source maps, unknown preservation, incremental updates и доказанный round-trip level. Наличие метода само по себе не означает lossless.

## 3. Conversion results

Decode/encode result содержит value, `success/partial/failed`, diagnostics, losses, optional source map и preserved raw data. Каждая loss имеет code, severity, node/source location, reason и fallback.

Default policy для unsupported user data — `error`. `flatten`, `fallback`, `preserve` или `drop` выбираются явно; silent drop запрещён.

## 4. Canonical JSON v1

Envelope содержит:

- `format: "methode-compose-editor"`;
- `formatVersion`;
- `schema` и `schemaVersion`;
- `documentId`;
- canonical `root`;
- schema-defined JSON-safe metadata.

Parser проверяет envelope, применяет deterministic migrations и extension codecs, затем schema validation. JSON Schema и golden fixtures публикуются вместе с adapter.

Для `0.1.0-preview` current version зафиксирована как `formatVersion: 1`:
encoder пишет только v1, а decoder отклоняет неподдержанную версию.

## 5. Unknown nodes

Валидный namespaced node без установленного extension декодируется как opaque `UnknownNode` с сохранённым raw JSON. Он:

- доступен read-only/limited edit;
- отображается safe placeholder;
- копируется internal clipboard и повторно сериализуется без изменения raw payload;
- не повреждается операциями родителя;
- вызывает loss/error при экспорте в формат без preservation.

Malformed core node является invalid document, а не unknown extension.

Schema-declared `ExtensionTextNode` values use an explicit `editorRole: "text-block"`
marker in canonical JSON. The envelope retains the extension type and id, editable
inline `content`, string `attributes`, and split/merge policy names. Omitted
split and merge policies default to `REJECT`, matching the core model. Decoding
requires the caller's compiled schema to declare the extension block and its
allowed children; unknown types are not silently promoted to editable blocks.
Extension marks use their namespaced type and a nested string-valued `attributes`
object. Attribute keys are emitted in sorted order for deterministic output. Plain-text projection
includes an editable extension block's inline text and drops its formatting and
attributes.

## 6. Migrations

Migration registry строит непрерывный путь к current version. Migration pure, deterministic, bounded, KMP-safe и имеет old→new fixture. Новая версия читает поддержанные старые versions и пишет только current version.

Legacy JSON текущего прототипа не читается public runtime. Если существуют production documents, для них создаётся отдельный offline converter по [migration-plan.md](migration-plan.md).

## 7. Built-in adapters и порядок поставки

### v0.1

- `format-json`: canonical parse/serialize, migrations, unknown preservation;
- `format-text`: plain-text import/export и atomic fallback contract;
- internal clipboard fragment использует versioned canonical subset.

Plain-text projection выполняется только явно: каждый block разделяется
одним `LF` без trailing newline; headings получают `#` по level; bullet lists —
`- `, ordered lists — `${start}. `; вложенный content получает два пробела
отступа, marks не сериализуются. Quote использует `> ` для каждого блока,
таблица — pipe-строки; символ `|` в содержимом ячейки экранируется как `\|`.
Schema-declared editable extension blocks contribute their inline text to this
projection; their attributes and custom marks are omitted.

Полный Markdown parser/exporter не входит в этот контракт. Старый JSON quote с
полем `content` намеренно отклоняется; миграция для него не добавляется.

### v0.2

- AST-based Markdown с документированным compatible subset;
- sanitized HTML import/export;
- source ranges и explicit losses.

### Поздние этапы

- synchronized Markdown source только после bidirectional mapping fixtures;
- DOCX как lossy adapter с granular capabilities;
- PDF как render/import target, но не editable model.

## 8. Clipboard pipeline

Чтение:

1. internal Methode JSON fragment;
2. installed rich format adapter;
3. plain text;
4. files/images через host policy.

Запись v0.1 отдаёт internal fragment и plain-text fallback. Каждый вход проходит size/depth limits, parse, schema filter, normalize и transaction insertion. Platform MIME/flavor access реализуется Compose platform adapter.

## 9. Source maps

Source map адресует node/field к format-specific range. Он нужен для diagnostics, source highlighting и будущего synchronized source, но не входит в v0.1 JSON/text scope.

## 10. Native model mode

JSON AST, Markdown source, spreadsheet или canvas не маскируются под rich-text paragraphs. Отдельная model family получает собственные operations/selection/view. Общий workspace layer извлекается только после второй работающей family.
