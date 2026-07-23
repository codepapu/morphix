# Morphix — Full Product Story

**Morphix morphs Service Builder models into Liferay Objects** — structure and data — with measurable accuracy, ops safety, and promote paths across environments.

| | |
|--|--|
| **Product** | Morphix (morph = transform shape or form) |
| **Module** | `modules/liferay-morphix` (`com.morphix.web` **2.0.0**) |
| **Where** | Control Panel → **Objects** → **Morphix** |
| **Target** | Liferay DXP 2026.Q2.x |
| **UI** | Native Liferay Clay / Lexicon only — no custom design system |
| **Status** | ✅ v1.0 → v2.0 complete |

Related: [`SERVICE-BUILDER-TO-OBJECTS-FEATURES.md`](./SERVICE-BUILDER-TO-OBJECTS-FEATURES.md) · [`MARKETPLACE.md`](./MARKETPLACE.md)

---

## 1. The story in one paragraph

Teams still run custom Service Builder modules with tables, PKs, and relationships. Liferay Objects are the modern, headless-friendly model. Morphix is a Control Panel workbench that **discovers** a `service.xml`, **analyzes** what can migrate safely, **creates** Object folders/definitions/fields/relationships/picklists, **copies** rows with external reference = legacy PK, **reconciles** counts, optionally **syncs** or **integrates** as system objects via stubs, and finally **exports** a batch client extension (or rolls back) so you can promote or undo without ever dropping Service Builder tables.

---

## 2. Release story (what each version unlocked)

| Version | Story chapter | Status |
|---------|---------------|--------|
| **v1.0** | Core path: Discover → Analyze → Execute → Reconcile → Audit | ✅ |
| **v1.1** | Relationships, picklists, layouts/views, scope, deletion policy | ✅ |
| **v1.2** | Hybrid classifier, Integrate stubs, Object↔SB sync artifacts, notify, smoke, runbook | ✅ |
| **v2.0** | Rollback, batch client extension, promote package, partition pre-flight, REST/CI | ✅ |

---

## 3. Control Panel journey (every tab)

Morphix is a guided wizard. Later tabs stay locked until earlier steps succeed, so you cannot accidentally migrate without a plan and dry-run.

### 3.1 Overview — “Are we ready?”

**What:** Readiness dashboard.

**How it works:**
- Shows DXP/build context, database connectivity, and whether the Liferay Objects API is available.
- Surfaces read-only mode (`morphix.read.only=true`) so create/migrate stay blocked while discover/analyze remain usable.
- Summarizes open / current Morphix jobs.

**You use it to:** Confirm the portal can create Objects before you upload a model.

---

### 3.2 Discover — “What are we morphing?”

**What:** Load a Service Builder model into Morphix.

**How it works:**
1. Download a sample **Low / Medium / High** `service.xml`, or upload your own.
2. Morphix parses `<service-builder>`: package-path, namespace, entities, columns (including `entity` / `mapping-table` relationship hints).
3. Blocks dangerous portal-core namespaces (`com.liferay.*`).
4. Builds an Analyze plan automatically and jumps to **Analyze**.

**Templates (learning path):**

| Template | Story |
|----------|--------|
| **Low** | One company-scoped entity — simplest create + migrate |
| **Medium** | Department → Employee **1-N** — parent before child, FK remap |
| **High** | Site `groupId`, localization, **N-N** mapping table, status columns |

**Important:**  
- **Create Objects** needs only `service.xml`.  
- **Migrate data** needs the Service Builder tables present in the portal DB (SB module deployed and tables populated).

---

### 3.3 Analyze — “What is safe, and how should it map?”

**What:** Support matrix, field editor, relationships, classifier, dry-run.

**How it works:**

#### Field mapping
- Each column is **Supported**, **Partial**, or **Blocked**.
- You can **skip**, **rename** (Object field name), and review business type.
- Primary keys and Liferay system columns default to skipped (PK still used as **ERC** at migrate time).
- Type engine examples:
  - String → Text  
  - boolean → Boolean  
  - int/long/double/Date → Integer / LongInteger / Decimal / Date  
  - Blob → **Blocked**  
  - Localized String → **Partial** Text (localizations not fully migrated)  
  - Status/enum-like → **Picklist** (v1.1)

#### Relationships (v1.1)
- Detected from `entity="..."` and `mapping-table="..."`.
- Shown in a Relationships table: parent → child, cardinality (1-N / N-N), deletion policy (`prevent` / `disassociate` / `cascade`).
- You can skip a relationship explicitly (audited — no silent drop).

#### Scope (v1.1)
- Entities with `groupId` default to Object scope **site**.
- Others default to **company**.
- You can override to company / site / depot per entity.

#### Classifier (v1.2) — hybrid strategy per entity
| Mode | Meaning |
|------|---------|
| **Migrate** | Create Object definition + migrate rows (default) |
| **Keep** | Leave in Service Builder — Morphix does not create or copy |
| **Defer** | Skip for now |
| **Integrate** | Do not copy into custom Objects; download a **SystemObjectDefinitionManager** stub ZIP to wire SB as a system Object (you compile & deploy) |

#### Conflict policy (v1.2)
- For sync stubs: `objectWins` / `sbWins` / `lastWriteWins` / `fail` — recorded on the plan and embedded in generated listener stubs.

#### Dry-run
- **Run Dry-Run** counts JDBC rows per entity and summarizes supported/partial/blocked/skipped fields.
- **No writes.** Export CSV/JSON.
- Unlock **Execute** only after dry-run.

---

### 3.4 Execute — “Create Objects and move the data”

**What:** The mutating step — gated by confirm token `I_UNDERSTAND`.

**How it works:**

1. Choose action:
   - **Create only** — folder + definitions + fields (+ relationships/picklists/layouts as configured)
   - **Migrate only** — copy rows into already-created Objects
   - **Create + Migrate** — full path
2. Choose or create an **Object folder**.
3. Optional switches:
   - Scaffold default **layouts / views**
   - Enable **Object → SB webhook** sync + URL
   - **Headless smoke test** after job
   - **Notify** on complete/fail
4. Type `I_UNDERSTAND` → job runs in the background.
5. Job tracks: status, completed/failed counts, quarantine rows, and (v2.0) a **migrated-entry ledger** for rollback.
6. Page can refresh; job state persists (history keeps last **20** jobs).

**Under the hood (v1.0–v1.1 create/migrate):**
- Creates/reuses Object folder by ERC/name.
- Creates picklists for picklist fields.
- Creates Object definitions with fields, publishes them.
- Creates Object relationships (parent before child).
- Migrates rows in topological order; ERC = legacy PK string.
- Resolves FKs via ERC→Object entry ID map; M2M via mapping-table JDBC + relationship mapping API.
- Site-scoped migrate passes row `groupId` when applicable.
- Per-row failures go to **quarantine** (zero silent drops for failed rows).

**After a successful job you can download:**
- SystemObject stubs (Integrate)
- Sync ModelListener stubs
- Runbook (Markdown)
- **Batch client extension** ZIP (v2.0)
- **Promote package** ZIP (v2.0)
- Partition pre-flight report (v2.0)

---

### 3.5 Reconcile — “Did we get 100% of what we claimed?”

**What:** Measurable accuracy check.

**How it works:**
- Per entity: SB `COUNT(*)` vs Object entry count.
- Samples external reference codes.
- Relationship checks: non-null FK counts vs Object relationship field values; M2M mapping-table counts.
- PASS/FAIL table + CSV export.
- API Details section shows headless REST links and smoke PASS/FAIL badges.

---

### 3.6 Audit — “Who did what?”

**What:** Action history for ops and compliance.

**How it works:**
- Mutating and important actions append to `data/morphix/audit.jsonl`.
- Ring buffer in UI (recent entries); clear action available for admins.

---

### 3.7 Settings — “Guards and defaults”

**What:** Operational configuration (read from portal properties).

```properties
morphix.read.only=false
morphix.batch.size=100
morphix.notify.on.job=true
# morphix.sync.webhook.url=https://your-sync-endpoint.example/hook
```

Confirm token for Execute is always **`I_UNDERSTAND`**.

---

## 4. Cross-cutting feature stories

### 4.1 Accuracy rules (always)

1. Support matrix before execute  
2. No silent column/relationship drop  
3. Explicit skip is audited  
4. External reference = legacy PK  
5. Post-migrate reconcile with pass/fail  
6. Per-row failure quarantine  
7. Dry-run required before Execute (wizard lock)

### 4.2 Sync story (v1.2)

**Object → Service Builder:**  
If you enable sync and provide a webhook URL, Morphix attaches Liferay Object Actions (`onAfterAdd` / `onAfterUpdate`) that POST to your endpoint. Sample Groovy (with recursion-guard notes) is generated for documentation — not executed blindly.

**Service Builder → Object:**  
Morphix does **not** register live ModelListeners for arbitrary SB classes (they are not on Morphix’s classpath). Instead it downloads a **ModelListener stub module ZIP**. You implement LocalService calls, deploy the module, and use conflict policy constants Morphix wrote into the stub.

### 4.3 Integrate story (v1.2)

For entities marked **Integrate**, Morphix generates a **SystemObjectDefinitionManager** scaffold ZIP (Bnd + Gradle + stub class extending the platform base pattern). You wire it to your `*LocalService`, deploy, and Liferay registers a system Object — data stays in SB tables, Objects surface them.

### 4.4 Rollback story (v2.0)

Every successful migrate row records `{ entity, erc, objectDefinitionId }` on the job.  
**Rollback** deletes those Object entries only.  
SB tables are never dropped or truncated.  
Today rollback resolves **company-scoped** entries reliably; site/depot-scoped cleanup may need manual follow-up (groupId not yet stored per row).

### 4.5 Promote story (v2.0) — batch client extension

Morphix exports a ZIP shaped like PortalX batch client extensions:

```
morphix-batch-<namespace>/
  client-extension.yaml
  batch/00-object-folder.batch-engine-data.json
  batch/01-object-definition.batch-engine-data.json
  README.md
```

Deploy that CX on UAT/prod so Object folders/definitions UPSERT by ERC.  
**Promote package** adds runbook + partition pre-flight + CI script in one download.  
*(Site-initializer is intentionally not part of Morphix — batch CX only.)*

### 4.6 Partition pre-flight (v2.0)

Before multi-env or large migrates, run JDBC checks: DB reachable, tables exist, `companyId` present, site-scope vs `groupId` warnings. Results as JSON/Markdown for ops sign-off.

### 4.7 REST / CI story (v2.0)

Base: `/o/morphix/v1.0` (company admin).

| Method | Path | Story |
|--------|------|--------|
| GET | `/ready` | Is Morphix/Objects ready? |
| GET | `/jobs` | List recent jobs |
| GET | `/jobs/{jobId}` | Job detail / status |
| POST | `/jobs/{jobId}/rollback` | Undo that job’s Object entries |
| POST | `/ci/dry-run-report` | CI gate: POST `service.xml`, get JSON; non-2xx when blocked |

Example:

```bash
export MORPHIX_HOST="http://localhost:8080"
export MORPHIX_TOKEN="<admin auth>"
./scripts/morphix-ci-example.sh
```

---

## 5. End-to-end steps (follow this)

### Step 0 — Prerequisites

1. DXP 2026.Q2.x running with Objects.  
2. Deploy Morphix:

```bash
cd morphix
./gradlew :modules:liferay-morphix:deploy
```

3. Sign in as company admin / omniadmin.  
4. Open **Control Panel → Objects → Morphix**.

### Step 1 — Discover

Discover → download **Low** (or upload your `service.xml`) → **Upload and Discover**.

### Step 2 — Analyze

Review fields / relationships / scope / mode → **Save** if needed → **Run Dry-Run** → continue to Execute.

### Step 3 — Execute

Action **Create + Migrate** → folder → options → type `I_UNDERSTAND` → start → wait for COMPLETED.

### Step 4 — Reconcile

Reconcile → Run → confirm PASS → check API Details / smoke.

### Step 5 — Optional ops

- Rollback if the migrate was a test.  
- Download batch CX / promote package for another environment.  
- Download Integrate/sync stubs if classifier used those modes.  
- Download runbook for handoff.

### Recommended pilot ladder

| Order | Template | Prove |
|-------|----------|--------|
| 1 | Low | Single entity create + migrate + reconcile |
| 2 | Medium | 1-N relationship + FK migrate |
| 3 | High | Site scope + N-N |
| 4 | — | Rollback + batch CX download |

---

## 6. Security story

- Only **company admin / omniadmin** can use Morphix.  
- Execute requires explicit confirm token **`I_UNDERSTAND`**.  
- Read-only mode allows Discover/Analyze but blocks Create/Migrate.  
- Audit records mutating actions.  
- Rollback never deletes Service Builder tables.

---

## 7. What Morphix will never do (out of scope)

- Auto-rewrite `*LocalServiceImpl` business logic into Object Actions  
- Auto-convert portlet/JSP UI into Fragments  
- Migrate Liferay portal core entities (User, Group, DL, …)  
- Automatically DROP/TRUNCATE Service Builder tables after migrate  

---

## 8. Known limits (honest)

- Rollback: **company-scoped** Object entries first-class; site/depot may need manual cleanup.  
- Batch CX export: **scalar fields** today (relationships/picklists called out as follow-ups).  
- Integrate/sync: **artifact ZIPs** you deploy — Morphix does not hot-install generated OSGi modules.  
- Localization: Partial (base Text), not full localization migration.  
- Native Dispatch / Batch Engine *runtime* jobs and full email NotificationTemplate pipelines are deferred beyond v2.0.

---

## 9. Build & deploy

```bash
cd morphix
./gradlew :modules:liferay-morphix:deploy
```

`gradle.properties` → `liferay.workspace.home.dir` must point at your DXP home (default `../liferay-dxp`).

---

## 10. One-line takeaway

**Morphix is the guided story from Service Builder `service.xml` to published, reconciliable Liferay Objects — with dry-run honesty, relationship-aware migrate, hybrid Keep/Migrate/Integrate, and v2.0 rollback + batch-client-extension promote for real ops.**
