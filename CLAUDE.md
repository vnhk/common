# common - Project Notes

> **IMPORTANT**: Keep this file updated when making significant changes to the codebase. This file serves as persistent memory between Claude Code sessions.

## Overview
Shared library used by all modules. Contains base infrastructure: services, repositories, security, search, async tasks, logging, entity config API, and shared utilities. No UI framework.

## Key Packages

### `com.bervan.common`
- `BervanBaseRepositoryImpl` — auto-generates UUID on save if `id == null`
- `BaseService<ID, Entity>` — shared service with owner and soft-delete criteria for scoped searches
- `BaseOwnedController<Entity, ID>` — protected CRUD helpers for owned entities (`BervanOwnedBaseEntity`)
- `BervanDTOMapper` — automatic DTO ↔ Model mapping via reflection; supports `@FieldMapperConfig`, `@PreCustomMappers`, `@PostCustomMappers`
- `SearchService` — full-text search infrastructure

### `com.bervan.common.user`
- `User` — the user entity; `UserRepository`, `UserService`

### `com.bervan.asynctask`
- `AsyncTask`, `HistoryAsyncTask` — async task tracking entities
- `AsyncTaskService`, `HistoryAsyncTaskService`
- `AsyncTaskRestController` — `GET /api/async/async-tasks` (paginated), `GET /api/async/async-tasks/{id}`, `GET /api/async/async-tasks/{id}/history`

### `com.bervan.logging`
- `LogEntity`, `LogListener`, `QueueAppender` — logback-based log capture to DB
- `LogRestController` — `GET /api/logs`, `/api/logs/trackers`, `/api/logs/app-names` etc.

### `com.bervan.lowcode`
- `LowCodeClass`, `LowCodeClassDetails` — low-code generator entities

### `com.bervan.encryption`
- `EncryptionService` — AES encryption for pocket items and other sensitive data
- `DataCipherException`

### `com.bervan.entityconfig` (entity config API)
- Reads `src/main/resources/autoconfig/*.yml` files and serves them via `GET /api/config`
- React `DynamicForm` and `buildColumnsFromConfig` consume this API
- YML fields: `name`, `displayName`, `type`, `required`, `inSaveForm`, `inEditForm`, `strValues`, `extension`

## Entity Config YML (`autoconfig/*.yml`)
Each module defines column/field metadata used by both the entity config API and React DynamicForm:
```yaml
fields:
  - name: fieldName
    displayName: "Display Name"
    type: STRING          # STRING | NUMBER | DATE | BOOLEAN
    required: true
    inSaveForm: true
    inEditForm: true
    strValues: ["A", "B"] # for dropdowns
```

## Important Notes
1. `BervanBaseRepositoryImpl.save()` auto-generates UUID — entities persisted via JPA CASCADE must set `id` manually
2. Use scoped service reads for owned records. `BervanBaseRepositoryImpl.findAll()` has `@PostFilter`, but direct `findById` does not apply the same filter. An inherited controller helper alone cannot protect a custom repository lookup.
3. `spring-boot-starter-parent` version: 3.2.8
4. Dependencies: spring-security, spring-data-jpa, spring-amqp, poi-ooxml, logback, jackson-dataformat-yaml, spring-validation

Search criteria on joined relations keep entity results and counts unique. An OR group uses a left join so other criteria in the group can match entities without a related row.

### OpenAI search
`OpenAIService.WebSearch` defaults to one tool call. Keep higher limits explicit at the caller,
since additional searches can incur fees. Text and image requests without web search do not
include tools or a search budget.

### Browser diagnostics
- Authenticated `POST /api/client-logs` accepts up to 10 validated WARN/ERROR entries and publishes `LogMessage` to the existing `LOGS_DIRECT_EXCHANGE` / `LOGS_ROUTING_KEY` / `LOGS_QUEUE` pipeline.
- Browser entries use application/module `frontend`, source as class name, device ID as process name, and include user agent plus occurrence time in JSON. Tokens and authorization values are redacted; routes omit query parameters.
- The endpoint limits each user to 60 entries per minute. The frontend deduplicates errors, keeps at most 50 pending entries in session storage, and retries delivery with backoff. Certificate/network failures cannot be delivered until connectivity returns.
- `LogListener` is disabled in test/it/debug profiles; queue processing must be enabled in production as for backend logs.

### Shared reads and updates
`BaseService` builds the same scoped request for row and count queries. Preserve the owner opt-out flag, soft-delete criteria and caller filters when adding overloads. `BaseController` shares validation and field copying for full and partial updates. Full updates may clear optional fields. Partial updates skip null fields. Both preserve the original ID and fields absent from the DTO. Aggregates that own child collections still require explicit updates.

`BaseService` uses Spring's `ResolvableType` to resolve the concrete entity through intermediate generic services and proxy subclasses. Concrete services must bind the entity type so owner and deleted predicates use the correct entity.

Controllers opt in to routes explicitly. `BaseOwnedController` provides helpers without adding mappings. `OwnedImportExportController` exposes the existing multipart import and filtered JSON export routes. `OwnedResourceController` adds standard detail and soft-delete operations. Use a separate detail DTO where the list or transfer representation differs. Keep custom deletion, version checks and partial writes in their specific controllers.

### Scheduled repository operations

Use `SystemUserExecutor.run` at scheduled entry points that write managed data.
It scopes the locked COMMON_USER identity to synchronous work and restores the
caller even on failure. Keep manual entry points outside this boundary. Copy
business owners from the source record explicitly. Never fall back to another
account, propagate the identity to unrelated threads or disable method security.
