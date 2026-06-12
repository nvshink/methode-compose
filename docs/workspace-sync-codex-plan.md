# План-аудит для Codex: миграция документов на local-first workspace sync

## Роль Codex

Ты работаешь как архитектор и технический аналитик существующего проекта.  
Твоя задача — **не реализовывать изменения сразу**, а сначала изучить реальный репозиторий, зафиксировать текущую архитектуру и подготовить конкретный план миграции.

Не считай описание ниже доказательством того, что соответствующие классы, таблицы или модули уже существуют. Проверяй каждый вывод по коду, конфигурации, миграциям и тестам.

Для каждого существенного утверждения используй один из статусов:

- `CONFIRMED` — подтверждено кодом; укажи путь к файлу и символ;
- `INFERRED` — логичный вывод, но прямого подтверждения нет;
- `NOT FOUND` — ожидаемый компонент не найден;
- `DECISION REQUIRED` — необходимо архитектурное решение до реализации.

Не вноси изменения в production-код на этапе аудита. Допускается создать только документы с результатами анализа.

---

## Исходный контекст

Сейчас на Ktor-сервере реализована работа с документами через WebSocket и периодические снапшоты с сохранением в базу данных.

Концепция изменилась:

1. Приложение должно стать `local-first`.
2. Пользовательские документы должны храниться локально в воркспейсах как обычные `.md`-файлы.
3. Локальные файлы должны быть доступны без сети и оставаться пригодными для чтения, резервного копирования и редактирования внешними инструментами.
4. Нужно сохранить синхронизацию:
   - между устройствами одного пользователя;
   - между разными пользователями, которым выдан доступ к воркспейсу;
   - для совместного редактирования документов.
5. Сервер **не обязан** хранить документы как физические `.md`-файлы.
6. Клиент обязан корректно восстанавливать пользовательский воркспейс и `.md`-файлы из синхронизируемого состояния.
7. Существующие WebSocket-механизмы, снапшоты и база данных должны быть переиспользованы там, где это рационально.
8. Не добавляй отдельный новый backend-сервис без доказанной необходимости: сначала оцени возможность эволюционно расширить текущий Ktor-сервер.

---

## Главный архитектурный принцип

Проверь возможность перейти от модели:

```text
серверный документ -> клиентское представление
```

к модели:

```text
локальный workspace с .md-файлами
        <->
локальный sync-state и outbox
        <->
Ktor sync backend: durable replica + relay + access control
        <->
локальные workspace-реплики других устройств и пользователей
```

Локальный workspace должен стать первичным пользовательским представлением данных. Сервер должен помогать обмениваться изменениями, восстанавливать состояние на новом устройстве и обеспечивать совместную работу, но не должен быть обязательным участником локального редактирования.

---

## Рабочая гипотеза целевой архитектуры

Это не готовое решение. Проверь применимость гипотезы по фактическому коду и укажи необходимые корректировки.

### 1. Стабильная идентичность вместо привязки к пути

Не используй относительный путь файла как единственный идентификатор документа.

Предусмотри:

```text
workspaceId
entryId
documentId
assetId
deviceId
operationId
```

`documentId` и `entryId` должны оставаться стабильными при переименовании и перемещении файла.

Отдельно опиши, нужен ли один идентификатор для markdown-записи или два:

- `entryId` — позиция и имя внутри дерева workspace;
- `documentId` — синхронизируемое содержимое документа.

Проверь, нужны ли ссылки, дубликаты или несколько путей к одному логическому документу. Если нет — оцени, можно ли безопасно упростить модель до одного идентификатора.

### 2. Workspace manifest

Спроектируй синхронизируемый manifest воркспейса. Он должен описывать дерево файлов и папок отдельно от содержимого документов.

Минимально оцени поля:

```text
workspaceId
entryId
parentEntryId
documentId?
type: directory | markdown | asset
name
relativePathProjection?
createdAt
updatedAt
deletedAt?
version / logicalClock
```

Операции manifest:

```text
CREATE_ENTRY
RENAME_ENTRY
MOVE_ENTRY
DELETE_ENTRY
RESTORE_ENTRY
```

Для удаления используй tombstone, а не немедленное физическое удаление.  
Для конфликтов путей зафиксируй детерминированное правило разрешения: например, временное конфликтное имя с последующим отображением пользователю.

Сравни два варианта:

1. manifest как отдельный CRDT-документ;
2. manifest как идемпотентный журнал metadata-операций с серверной последовательностью и клиентским outbox.

Выбери вариант после анализа реального проекта. Обоснуй выбор.

### 3. Содержимое markdown-документа

Для каждого `.md`-документа оцени модель:

```text
documentId -> collaborative text state
```

Предпочтительная гипотеза: содержимое документа синхронизируется как текстовый CRDT, а `.md` является локальной материализацией этого состояния.

Клиентский pipeline:

```text
editor / external file change
        ->
local document state
        ->
local durable outbox
        ->
sync transport
        ->
remote replicas
```

Обратный pipeline:

```text
remote update
        ->
local document state
        ->
atomic materialization
        ->
workspace/path/to/file.md
```

Проверь текущую интеграцию Yjs. Установи:

- где создаётся CRDT-документ;
- где формируются incremental updates;
- где применяются updates;
- где хранятся снапшоты;
- где происходит compaction;
- как устроены WebSocket rooms;
- как выполняются authentication и authorization;
- есть ли зависимость редактора от серверного состояния;
- можно ли сохранить текущий бинарный формат updates и snapshots.

### 4. Markdown materialization contract

Определи единый контракт восстановления `.md`-файлов, чтобы одинаковое состояние давало одинаковый результат на разных устройствах.

Зафиксируй:

- кодировку: UTF-8;
- политику `LF` / `CRLF`;
- наличие завершающего перевода строки;
- правила YAML front matter, если он используется;
- правила относительных ссылок на вложения;
- допустимые имена файлов;
- нормализацию путей для Windows, macOS и Linux;
- атомарную запись через временный файл и rename;
- обработку частично записанных файлов после аварийного завершения;
- защиту от цикла `remote update -> write file -> watcher -> duplicate local update`.

Сделай round-trip критерием:

```text
sync state -> materialize .md -> import .md -> equivalent sync state
```

Для простого markdown-текста допустима проверка эквивалентности содержимого, а не побайтового совпадения внутреннего CRDT-состояния.

### 5. Локальный sync-state

Проверь, где лучше хранить локальную служебную информацию. Она не должна подменять пользовательские `.md`-файлы, но должна обеспечивать offline-работу и корректное возобновление синхронизации.

Оцени локальную SQLite-базу или эквивалентное служебное хранилище со следующими сущностями:

```text
local_workspaces
local_entries
local_documents
document_sync_state
manifest_sync_state
outbox_operations
applied_remote_operations
device_sync_cursors
file_hashes
watcher_suppression
asset_upload_state
```

Проверь необходимость хранить локальный CRDT snapshot отдельно от `.md`.  
Предпочтительная гипотеза: хранить, чтобы не восстанавливать служебную историю только из плоского текста после каждого запуска.

### 6. Сервер как durable replica и relay

Переиспользуй текущий Ktor-сервер как основу sync backend.

Проверь применимость следующего разделения:

#### PostgreSQL

```text
workspaces
workspace_members
workspace_entries / workspace_manifest_ops
documents
document_update_batches
document_snapshots
device_sync_cursors
assets
asset_refs
```

#### Объектное хранилище

```text
attachments
images
large binary assets
exports, если они нужны
```

Не помещай бинарные вложения или base64-данные в markdown-содержимое и CRDT updates.  
Markdown должен хранить относительные ссылки или устойчивые ссылки через `assetId`, которые клиент способен материализовать в структуру workspace.

### 7. Sync protocol

Подготовь протокол как минимум для следующих потоков:

#### Initial bootstrap нового устройства

```text
authenticate
-> request accessible workspaces
-> fetch workspace manifest snapshot + missing manifest ops
-> fetch required document snapshots / deltas
-> fetch asset metadata
-> materialize workspace locally
-> continue lazy/background sync
```

#### Локальное изменение открытого документа

```text
apply locally immediately
-> persist local outbox
-> send binary update over WebSocket
-> server validates access
-> server durably accepts update
-> server broadcasts update
-> sender receives durable ACK
-> compact updates into snapshot later
```

#### Восстановление после offline-режима

```text
connect
-> exchange workspace cursor and document sync state
-> send unsent outbox operations
-> receive missing metadata operations and document deltas
-> apply idempotently
-> materialize changed files
-> update cursor
```

#### Фоновая синхронизация закрытых документов

Определи, нужно ли держать WebSocket-подписку на весь workspace или использовать гибрид:

- WebSocket для открытых документов, presence и быстрых событий;
- HTTP/batch sync или workspace-level WebSocket для фонового catch-up.

Выбери вариант на основании фактического масштаба workspace и текущей реализации.

#### ACK-модель

Раздели понятия:

```text
received
durablyAccepted
broadcasted
compacted
```

Не удаляй локальную outbox-запись до подтверждения `durablyAccepted`.

### 8. Совместная работа и конфликты

Проверь и запланируй сценарии:

```text
edit + edit
rename + edit
rename + rename
move + delete
delete + edit
external editor change + in-app edit
same path created independently on two devices
asset removed while document still references it
```

Для текста предпочти автоматическое CRDT-слияние.  
Для конфликтов структуры workspace зафиксируй детерминированные metadata-правила и пользовательское уведомление.  
Не допускай молчаливой потери локальных изменений. Если автоматическое разрешение невозможно, создавай конфликтную копию файла и записывай причину.

### 9. File watcher и импорт внешних изменений

Так как `.md`-файлы являются обычными файлами, пользователь может изменить их вне приложения.

Найди существующую абстракцию filesystem и проверь необходимость добавить:

```text
WorkspaceFileWatcher
WorkspaceScanner
MarkdownMaterializer
ExternalChangeImporter
FileFingerprintService
WatcherSuppressionRegistry
```

Определи:

- как отслеживать создание, изменение, переименование и удаление;
- как отличать внешний edit от собственной материализации;
- как импортировать изменение в CRDT;
- что делать при массовых изменениях, например после `git checkout`;
- как выполнять full rescan после пропущенных событий watcher;
- как исключить служебные директории, временные файлы и локальную sync-базу.

### 10. Cross-platform CRDT decision gate

Проект включает Kotlin Multiplatform-клиенты и Electron desktop. Не оставляй CRDT-логику только на Ktor-сервере: это нарушит local-first модель.

Проверь:

- используется ли Yjs только в Electron/TypeScript;
- нужен ли совместимый CRDT runtime на Android и iOS;
- можно ли изолировать CRDT за интерфейсом в shared domain layer;
- какие части допустимо реализовать platform-specific;
- сохраняется ли бинарная совместимость updates между платформами;
- доступны ли необходимые возможности: text updates, state vectors, snapshots, awareness, undo/redo, subdocuments.

Сравни минимум:

1. сохранить Yjs на Electron и использовать совместимый native runtime / bindings для KMP;
2. вынести совместимое CRDT-ядро в отдельный cross-platform модуль;
3. временно ограничить первый релиз desktop-клиентом, не ломая будущую переносимость протокола.

Не выбирай библиотеку по README. До принятия решения запланируй небольшой interoperability PoC:

```text
Electron creates document
-> native client receives snapshot/update
-> native client edits offline
-> Electron applies native update
-> Ktor stores and replays updates
-> all replicas produce identical markdown
```

### 11. Доступ между пользователями

Проверь текущую модель пользователей и прав доступа.

Минимальная модель:

```text
workspace owner
workspace member
role: owner | editor | viewer
membership status
invitation
revocation
```

Authorization должна выполняться для:

```text
manifest read/write
document read/write
asset read/write
WebSocket subscription
snapshot bootstrap
outbox replay
```

Отдельно опиши:

- как закрывается доступ после revoke;
- что происходит с локальной копией уже скачанного workspace;
- как синхронизируются изменения участника, который был offline во время revoke;
- какие metadata доступны серверу.

### 12. E2EE как отдельный архитектурный слой

Не смешивай обычную серверную ACL-модель и end-to-end encryption.

Даже если E2EE не входит в ближайший этап реализации, оцени extension points:

```text
WorkspaceKeyProvider
EncryptedUpdateCodec
EncryptedSnapshotCodec
EncryptedAssetCodec
DeviceKeyRegistry
WorkspaceKeyEnvelope
KeyRotationService
```

Зафиксируй ограничение: сервер не сможет материализовать markdown или выполнять полнотекстовый поиск по содержимому, если updates, snapshots и assets зашифрованы только на клиентах.

Опиши отдельно:

1. базовый sync без E2EE;
2. изменения протокола для E2EE;
3. влияние E2EE на приглашения пользователей, новые устройства, revoke и ротацию ключей.

### 13. Миграция существующих документов

Найди существующую серверную модель документов и подготовь пошаговую миграцию.

Проверь возможность следующего процесса:

```text
read old document snapshot
-> reconstruct current document content
-> serialize to normalized markdown
-> assign workspaceId / entryId / documentId
-> initialize new collaborative state
-> write new snapshot
-> materialize .md on client
-> verify checksum / content equivalence
-> preserve old data read-only until migration is validated
```

Для миграции опиши:

- mapping старых идентификаторов;
- создание workspace для существующих пользователей;
- перенос permissions;
- перенос вложений;
- обратимость;
- dry-run;
- метрики ошибок;
- повторный запуск без дублей;
- поэтапное включение feature flag;
- стратегию отката.

Не предлагай необратимое удаление старых таблиц на первом этапе.

---

## Этап 1. Аудит реального проекта

Изучи репозиторий и составь карту текущего состояния.

Обязательно проверь:

### Backend

- Gradle-модули и зависимости Ktor;
- routing;
- WebSocket endpoints;
- WebSocket message schema;
- handlers и session lifecycle;
- document services;
- repositories;
- SQL migrations;
- ORM / SQL layer;
- snapshots;
- update batches;
- authentication;
- authorization;
- workspace-модель, если она уже есть;
- attachments и object storage, если они уже есть;
- фоновые задачи и compaction;
- тесты.

### Clients

- KMP shared-модули;
- Android;
- iOS;
- Electron main;
- Electron renderer;
- TypeScript-модули;
- editor integration;
- Yjs integration;
- filesystem access;
- workspace selection;
- local storage;
- file watchers;
- offline queues;
- synchronization UI;
- tests.

### Инфраструктура

- PostgreSQL;
- Redis / очереди, если они есть;
- S3-compatible storage, если оно есть;
- Docker Compose;
- конфигурация окружений;
- CI;
- observability.

---

## Этап 2. Документ с результатами аудита

Создай:

```text
docs/local-first-workspace-sync-audit.md
```

Структура:

```markdown
# Current Architecture Audit

## Executive summary
## Repository map
## Current document lifecycle
## Current WebSocket protocol
## Current snapshot model
## Current database schema
## Current client-side storage model
## Current filesystem model
## Current permissions model
## Current attachment model
## Confirmed reusable components
## Components that conflict with local-first
## Missing components
## Risks
## Open decisions
```

Для каждого пункта указывай конкретные пути к файлам и символы.

---

## Этап 3. Конкретный план миграции

После аудита создай:

```text
docs/local-first-workspace-sync-migration-plan.md
```

Структура:

```markdown
# Local-first Workspace Sync Migration Plan

## 1. Goals and non-goals
## 2. Confirmed baseline
## 3. Target architecture
## 4. Domain model
## 5. Client local storage
## 6. Markdown materialization contract
## 7. Workspace manifest
## 8. Document CRDT model
## 9. Sync protocol
## 10. WebSocket changes
## 11. HTTP/bootstrap endpoints
## 12. Database migrations
## 13. Attachment sync
## 14. Permissions
## 15. E2EE extension points
## 16. Existing data migration
## 17. Rollout strategy
## 18. Observability
## 19. Test strategy
## 20. Risks and alternatives
## 21. Ordered implementation backlog
```

В каждом разделе укажи:

- текущие подтверждённые файлы и символы;
- какие файлы будут изменяться;
- какие новые файлы или модули потребуются;
- зависимости между задачами;
- риски;
- критерии готовности;
- тесты;
- что нельзя делать до завершения предыдущего шага.

Если точный путь будущего файла зависит от решения, пометь его как `PROPOSED PATH`.

---

## Этап 4. Ordered implementation backlog

Разбей реализацию на небольшие проверяемые этапы.

Ожидаемый порядок:

### Phase 0. Characterization tests

Зафиксировать текущее поведение WebSocket, snapshots и восстановления документа.

### Phase 1. Domain identities

Добавить стабильные `workspaceId`, `entryId`, `documentId`, `deviceId`, не ломая старый поток.

### Phase 2. Markdown materialization

Ввести нормализацию, атомарную запись, импорт и round-trip tests.

### Phase 3. Local sync-state and outbox

Добавить локальную durable-очередь и курсоры синхронизации.

### Phase 4. Workspace manifest sync

Добавить синхронизацию дерева workspace, rename/move/delete и tombstones.

### Phase 5. Document delta sync

Адаптировать существующие WebSocket updates и snapshots к local-first протоколу.

### Phase 6. Offline and reconnect

Добавить replay outbox, idempotency, missing deltas и bootstrap нового устройства.

### Phase 7. Collaboration and permissions

Добавить совместную работу между пользователями на уровне workspace ACL.

### Phase 8. Attachments

Добавить object storage sync, локальную материализацию и ссылки из markdown.

### Phase 9. Existing data migration

Добавить dry-run, feature flags, проверку эквивалентности и rollback.

### Phase 10. E2EE preparation or implementation

Добавить extension points либо отдельный согласованный этап реализации E2EE.

Для каждой фазы укажи:

```text
goal
preconditions
code areas
schema changes
protocol changes
tests
metrics
rollback
definition of done
```

---

## Обязательные тестовые сценарии

План должен включать автоматизированные тесты минимум для следующих сценариев:

1. Локальное редактирование `.md` при полностью отключённом сервере.
2. Перезапуск приложения до отправки outbox.
3. Два устройства одного пользователя редактируют один документ offline и затем подключаются.
4. Два пользователя одновременно редактируют одну строку.
5. Повторная доставка одного update.
6. Доставка updates не по порядку.
7. Обрыв WebSocket после отправки, но до ACK.
8. Rename на одном устройстве и edit на другом.
9. Delete на одном устройстве и edit на другом.
10. Независимое создание файлов с одинаковым путём.
11. Изменение `.md` внешним редактором.
12. Массовое изменение файлов после `git checkout`.
13. Восстановление workspace на новом устройстве только из серверной реплики.
14. Восстановление серверной реплики из локального клиента после потери серверного состояния, если это допускается политикой.
15. Синхронизация вложения и восстановление относительной ссылки.
16. Запрет записи viewer-пользователем.
17. Revoke editor-пользователя во время offline-режима.
18. Миграция старого серверного документа и проверка эквивалентности восстановленного `.md`.
19. Большой workspace с lazy/background sync.
20. Windows path edge cases и Unicode в именах файлов.

---

## Нефункциональные требования

В плане зафиксируй метрики:

```text
local edit latency
outbox size
pending updates
durable ACK latency
WebSocket reconnect count
bootstrap duration
bytes sent per sync
snapshot compaction duration
materialization failures
watcher loop suppressions
conflict copies created
migration failures
```

Укажи точки логирования и трассировки.

---

## Правила принятия решений

1. Не предлагай полную перепись системы, если текущие WebSocket handlers, snapshots или repositories можно адаптировать.
2. Не делай сервер обязательным для локального edit.
3. Не используй путь файла как единственный идентификатор.
4. Не синхронизируй весь workspace как один непрозрачный zip-архив для обычной работы.
5. Не храни изображения и вложения как base64 внутри markdown или CRDT.
6. Не удаляй локальные изменения до durable ACK.
7. Не считай presence частью durable state.
8. Не смешивай ACL и E2EE.
9. Не оставляй native-клиенты зависимыми от серверной CRDT-логики.
10. Не выбирай новую библиотеку без минимального interoperability PoC.
11. Не утверждай, что компонент существует, без ссылки на реальный путь и символ.
12. Не начинай production-реализацию до завершения аудита и согласования плана.

---

## Итоговый ответ Codex

После создания двух документов выведи краткий отчёт:

```markdown
## Audit completed

### Confirmed reusable components
- ...

### Main architectural gap
- ...

### Recommended target model
- ...

### Decisions required before implementation
1. ...
2. ...

### Created documents
- `docs/local-first-workspace-sync-audit.md`
- `docs/local-first-workspace-sync-migration-plan.md`

### First safe implementation step
- ...
```
