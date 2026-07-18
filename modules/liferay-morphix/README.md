# Morphix — liferay-morphix module

Control Panel portlet under **Objects → Morphix**.

BSN: `com.morphix.web`  
Portlet: `com_morphix_web_portlet_MorphixPortlet`  
Version: **1.0.0**  
Target: DXP 2026.Q2 / Jakarta EE

---

## v1.0 Feature Status

| Tab | Status | Notes |
|-----|--------|-------|
| Overview | ✅ Live | Readiness snapshot, DB check, Objects API check, open jobs |
| Discover | ✅ Live | service.xml upload/parse, template downloads, live namespace list |
| Analyze | ✅ Live | Type mapping, field mappings editor, dry-run (JDBC row counts), CSV/JSON export |
| Execute | ✅ Live | Create Object definitions + migrate data, background job tracking, quarantine |
| Reconcile | ✅ Live | SB row count vs Object entry count, sample ERCs, CSV export |
| Audit | ✅ Live | JSONL-backed ring buffer, clear action |
| Settings | ✅ Live | Read-only mode, batch size, confirm token, Objects API status |

---

## Architecture

### Packages

| Package | Purpose |
|---------|---------|
| `com.morphix.web.analyze` | TypeMappingEngine, FieldMapping, EntityMigrationPlan, MigrationPlan, AnalyzeService, DryRunReport |
| `com.morphix.web.discover` | ServiceXmlParser, ServiceXmlDiscovery, NamespaceDiscovery |
| `com.morphix.web.execute` | ObjectMigrationService (OSGi), MorphixJob, MorphixJobStore, MorphixObjectServices |
| `com.morphix.web.reconcile` | ReconcileService (OSGi), ReconcileReport |
| `com.morphix.web.portlet` | MorphixPortlet (MVCPortlet), MorphixControlPanelEntry |
| `com.morphix.web.util` | AdminGuard, MorphixAuditLog, MorphixReadiness, MorphixSettings, ServiceXmlTemplates |

### Session Keys

| Key | Value |
|-----|-------|
| `SESSION_DISCOVERY` | `MORPHIX_SERVICE_XML_DISCOVERY` |
| `SESSION_PLAN` | `MORPHIX_MIGRATION_PLAN` |
| `SESSION_DRY_RUN` | `MORPHIX_DRY_RUN` |
| `SESSION_LAST_JOB_ID` | `MORPHIX_LAST_JOB_ID` |
| `SESSION_RECONCILE` | `MORPHIX_RECONCILE` |

---

## Configuration

In `portal-ext.properties`:

```properties
# Block Execute actions (Discover/Analyze still allowed)
morphix.read.only=false

# JDBC batch size for data migration
morphix.batch.size=100
```

---

## Portlet Actions

| Action | Description |
|--------|-------------|
| `uploadServiceXml` | Parse uploaded service.xml into ServiceXmlDiscovery |
| `clearServiceXmlDiscovery` | Remove discovery from session |
| `buildAnalyzePlan` | Build MigrationPlan from discovery |
| `saveFieldMappings` | Update skip/rename from Analyze form |
| `runDryRun` | Build DryRunReport with JDBC row counts |
| `executeMigration` | Start background job (requires `I_UNDERSTAND` token) |
| `runReconcile` | Compare SB rows vs Object entries |
| `clearAudit` | Clear audit log |

### Resource IDs

| ID | Description |
|----|-------------|
| `downloadServiceXmlTemplate` | Download sample service.xml (low/medium/high) |
| `downloadDryRunCsv` | Export dry-run report as CSV |
| `downloadDryRunJson` | Export dry-run report as JSON |
| `downloadReconcileCsv` | Export reconcile report as CSV |

---

## Type Mapping (v1.0)

| SB Type | Object Business Type | Status |
|---------|---------------------|--------|
| `String` | Text | SUPPORTED |
| `boolean`/`Boolean` | Boolean | SUPPORTED |
| `int`/`Integer` | Integer | SUPPORTED |
| `long`/`Long` | LongInteger | SUPPORTED |
| `double`/`Double` | Decimal | SUPPORTED |
| `Date` | Date | SUPPORTED |
| `String` (localized) | Text | PARTIAL — localizations not migrated |
| `Blob` | — | BLOCKED |
| `Collection` / entity ref | — | PARTIAL/SKIP — relationships are v1.1 |

---

## v1.1 Roadmap

- Relationship column migration (ObjectRelationship API)
- DispatchTaskExecutor / Batch Engine integration
- Site-scoped Object definitions
- Localization field migration
