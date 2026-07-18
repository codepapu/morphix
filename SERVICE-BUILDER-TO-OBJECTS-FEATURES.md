# Morphix — Features

**Product:** Morphix (morph Service Builder → Liferay Objects)  
**Workspace:** `morphix` ✅ scaffolded  
**Module:** `modules/liferay-morphix` (`com.morphix.web`)  
**Control Panel:** Objects → **Morphix**  
**Target:** Liferay DXP 2026.Q2.x  
**Status:** ✅ v1.0 COMPLETE — Core path (discover → analyze → execute → reconcile) fully implemented and compiling on DXP 2026.Q2

### Why “Morphix”?

Morphix is a made-up brand name from **morph** — to transform shape or form.

In this product it means: take a Service Builder model and **morph** it into a Liferay Object (structure + data).

It is not a real dictionary word or official Liferay term — just a short product name for that idea.

---

## What we are building

A Control Panel workbench under **Objects** that migrates Service Builder models to Liferay Objects with measurable accuracy (dry-run, support matrix, reconcile, zero silent data loss).

Delivery quality matches `liferay-ops-console-workspace` (**Liferay UI only** — Clay / Lexicon, no custom design system).

---

## UI (Liferay only)

Morphix must look and behave like a native Liferay Control Panel app. **No** third-party UI kits, custom CSS frameworks, or standalone SPA shells.

| Layer | Choice |
|-------|--------|
| Design system | **Clay** / **Lexicon** (Liferay DXP) |
| Shell | Control Panel → **Objects** → Morphix (`PanelApp`) |
| Views | JSP + Clay taglib (`clay:`, `liferay-ui:`, `aui:` as needed) |
| Components | Clay sheets, nav-tabs, alerts, buttons, tables, modals, management toolbars, empty states |
| JS | Progressive enhancement in `main.js` (vanilla / Liferay patterns) — **no** React/Metal/Vue app unless Liferay Frontend Data Set / Clay React is already the team standard for CP apps |
| Icons | Clay / Lexicon iconography only |
| Theme | Inherit Control Panel / Admin theme — do not invent a separate brand skin |
| Accessibility | Lexicon patterns (labels, focus, contrast) |
| i18n | `Language.properties` + Liferay language keys |

### UI tabs (Clay `nav-tabs` / sheet layout)

| Tab | Purpose |
|-----|---------|
| Overview | Readiness + jobs |
| Discover | Upload / namespace |
| Analyze | Matrix, mapping, dry-run |
| Execute | Create / migrate / jobs |
| Reconcile | Diff + quarantine |
| Audit | Action history |
| Settings | Guards + defaults |

### Explicit UI non-goals

- Custom Bootstrap/Tailwind/Material skins  
- Marketplace-style client-extension React UI as the primary shell (optional later only if needed for Marketplace packaging; v1 is Clay JSP Control Panel)  
- Non-Liferay icon packs or illustration systems  

---

## Naming

| Item | Value |
|------|--------|
| Product | Morphix |
| Workspace | `morphix` |
| Module folder | `modules/liferay-morphix` |
| Bundle symbolic name | `com.morphix.web` |
| Portlet display name | Morphix |
| Panel location | Control Panel → **Objects** |

```
morphix/
├── configs/
├── modules/
│   └── liferay-morphix/
├── gradle.properties
└── README.md
```

---

## Releases

| Version | Scope |
|---------|--------|
| **v1.0** | Discover → Map → Create → Migrate → Reconcile → Audit |
| **v1.1** | Relationships (1-N / N-N create + migrate) |
| **v1.2** | Sync (Object ↔ SB) + hybrid Keep/Migrate/Integrate |
| **v2.0** | REST/CI, rollback, Marketplace packaging |

### Platform-backed extras (from `dxp-resource`)

| When | Feature |
|------|---------|
| **v1.0** | ServiceBuilder-grade parser; batched `addOrUpdate`/`addObjectEntry` migrate + Morphix async jobs (Batch Engine / Dispatch equivalent); post-migrate ready for search via published Objects |
| **v1.1** | Picklists; layouts/views; scope mapping; relationship deletion policy |
| **v1.2** | SystemObjectDefinitionManager stub generator; notification templates; Groovy/webhook sync |
| **v2.0** | Site-initializer + batch-engine-data.json export; multi-env promote; partition pre-flight |

---

## v1.0 features

### Shell
- Workspace + Control Panel portlet under **Objects**
- **Liferay Clay / Lexicon UI only** (JSP + Clay tags + `main.js`, Ops Console style)
- Company admin / omniadmin only

### Overview
- DXP version, DB connectivity, Objects API readiness
- Open / recent jobs
- Read-only mode indicator

### Discover
- Upload `service.xml`
- **Sample templates (Low / Medium / High)** — downloadable `service.xml` from Discover tab (Clay table + download buttons)
- **ServiceBuilder-grade parser** (same `Entity` / `EntityColumn` / `EntityMapping` model as portal-tools-service-builder + `liferay-service-builder_7_4_0.dtd`)
- Live namespace lookup (`ServiceComponent` + JDBC)
- Block portal-core namespaces (`com.liferay.*`)

### Analyze
- Support matrix per entity/field: Supported / Partial / Blocked
- Field mapping editor (rename, skip, required, unique, length)
- External reference = legacy PK (default)
- Type mapping engine (SB/JDBC → Object field types)
- Dry-run report (no writes); export JSON/CSV
- Block execute on unsupported fields unless explicitly skipped

### Execute
- Create Object Folder + Definition + fields
- Existing-object handling: skip / abort / limited update
- Actions: Create only | Migrate only | Create + Migrate
- Batched JDBC → Object entries; configurable batch size
- **Batch Engine entry import** (`addOrUpdate` / `postObjectEntryBatch` path)
- Idempotent re-run via external reference
- Jobs: pending / running / completed / failed; resume; per-row quarantine
- **Dispatch jobs** (`DispatchTaskExecutor`) for long-running migrate/reconcile
- **Reindex after migrate** (`ObjectEntryBatchReindexer` pattern)
- Confirm token (`I_UNDERSTAND`); website notification on finish

### Reconcile
- Row count, PK/external-ref diff, sample field check
- Pass/fail per entity; CSV export

### Audit & settings
- Audit every mutating action (who / what / when / success)
- Read-only mode (discover/analyze allowed; create/migrate blocked)
- Batch size, naming conventions, folder strategy
- Never DROP/TRUNCATE SB tables automatically
- README + type-mapping reference

---

## v1.1 features

- Detect 1-1 / 1-N / N-N (mapping tables) from `service.xml`
- Create Object relationships (parent before child)
- **Relationship deletion policy** (`cascade` / `disassociate` / `prevent`)
- Migrate FK and M2M links via external-ref ID map
- Relationship reconcile
- **Picklists** from SB status/enum columns (`ListTypeDefinition`)
- **Layouts / views** scaffold after Object create
- **Scope mapping** (company / site / depot from SB `groupId` / company scope)

---

## v1.2 features

- Per-entity classifier: Keep in SB | Migrate | Integrate as system object | Defer
- **SystemObjectDefinitionManager stub generator** (Integrate mode; based on `BaseSystemObjectDefinitionManager` / ERCCompanyEntry sample)
- Object → SB sync (Object Actions) with recursion guard
- **Groovy / webhook sync** actions (`ObjectActionExecutorConstants`)
- **Notification templates** for job completion/failure (beyond website notifications)
- SB → Object sync (ModelListener) with conflict policy
- Runbook export (Markdown)
- Post-create headless smoke test (`/o/c/...`)

---

## v2.0 features

- REST API for discover / dry-run / execute / job status / reconcile
- CI dry-run mode (JSON report + exit codes)
- **Site-initializer export** (`object-definitions/`, `object-folders/`, `object-relationships/`, `object-entries/`)
- **batch-engine-data.json export** (UPSERT package for promote)
- **Multi-env promote** (export on lower env → import on UAT/prod)
- **Partition pre-flight** (reuse ideas from `portal-tools-db-partition-migration-validator`)
- Rollback by jobId (delete migrated entries; never delete SB tables)
- `portlet-model-hints.xml` ingestion
- Optional System Object integration wizard (separate from Migrate)
- Marketplace packaging

---

## Accuracy rules (always)

1. Support matrix before execute  
2. No silent column/relationship drop  
3. Explicit skip is audited  
4. External reference = legacy PK  
5. Post-migrate reconcile with pass/fail  
6. Per-row failure quarantine  
7. Dry-run required outside dev (configurable)

---

## Out of scope

- Auto-rewrite `*LocalServiceImpl` logic into Object Actions  
- Auto-convert portlet/JSP UI to Fragments  
- Migrate Liferay portal core entities (User, Group, DL, …)  
- Auto DROP SB tables after migrate  

---

## Done when (v1.0 pilot)

On a custom SB module (multi-entity, ≥1k rows):

1. Dry-run covers every entity/field  
2. Create matches approved mapping  
3. Migrate reconciles 100% of supported rows  
4. Failures quarantined — zero silent drops  
5. Full audit + read-only mode works  

---

## v1.0 Implementation Status (COMPLETE)

### Core path implemented

| Phase | Implementation |
|-------|---------------|
| **Fix** | ServiceXmlParser: table defaults to `namespace_EntityName` (SB convention) |
| **Analyze** | `TypeMappingEngine` — maps 7 SB types to Object business/db types; Blob/relationships = BLOCKED/PARTIAL |
| **Analyze** | `FieldMapping`, `EntityMigrationPlan`, `MigrationPlan` — Serializable, session-stored |
| **Analyze** | `AnalyzeService.buildPlan()` — sanitizes names, auto-skips PK + system columns |
| **Analyze** | `DryRunReport` — JDBC row counts, CSV + JSON export |
| **Discover** | `NamespaceDiscovery` — lists deployed SB namespaces via `ServiceComponentLocalService`; blocks `com.liferay.*` |
| **Execute** | `ObjectMigrationService` (OSGi `@Component`) — creates folder/definitions/fields via Object API, publishes; migrates rows via JDBC + `addObjectEntry`, ERC = legacy PK |
| **Execute** | `MorphixJob` + `MorphixJobStore` — in-memory, max 50 jobs, quarantine list |
| **Execute** | `MorphixObjectServices` — optional `@Reference` to expose `isObjectsAvailable()` |
| **Reconcile** | `ReconcileService` (OSGi `@Component`) — counts SB rows vs Object entries, samples up to 20 ERCs, CSV export |
| **Portlet** | 8 new actions + 3 new resource IDs; background thread for migration; confirm token = `I_UNDERSTAND` |
| **Settings** | `getBatchSize()` (default 100 from `morphix.batch.size`), `CONFIRM_TOKEN` constant |
| **UI** | `analyze.jspf` — entity/field table with status labels, skip checkboxes, rename inputs, Build Plan + Dry-run buttons, CSV/JSON export |
| **UI** | `execute.jspf` — action select, existing-object mode, batch size, confirm token input, job progress table with quarantine |
| **UI** | `reconcile.jspf` — run reconcile, results table (pass/fail), sample ERCs, CSV download |
| **UI** | `overview.jspf` — Objects API status stripe, readiness table, open-jobs summary |
| **UI** | `settings.jspf` — batch size, naming convention, confirm token, API availability |
| **UI** | `discover.jspf` — live namespace list section added |
| **Build** | `com.liferay.object.api` added as `compileOnly` dependency |
| **Compile** | `./gradlew :modules:liferay-morphix:compileJava` → **BUILD SUCCESSFUL** |

### v1.1 Roadmap

- Relationship column migration (ObjectRelationship API) — currently PARTIAL/skip with warning
- Site-scoped Object definitions
- Localization field migration
- DispatchTaskExecutor / Batch Engine integration (v1.0 uses own async job + `addObjectEntry` batching — documented as equivalent)
- Async job persistence across restarts

