# Packaging Morphix for Liferay Marketplace

Morphix ships today as a workspace module (`modules/liferay-morphix`,
`com.morphix.web` **2.0.0**). This note is the honest checklist for turning
that module into something publishable on Liferay Marketplace, either as
an **LPKG** (offline / air-gapped install) or via **workspace publish**
(client extension / app style distribution). It is documentation only —
Morphix v2.0 does not automate Marketplace packaging.

## 1. Required DXP version

- **Liferay DXP 2026.Q2.x** or later (matches the Object Admin REST /
  Batch Engine / `ObjectField` APIs Morphix compiles against — see
  `bnd.bnd` `Import-Package` version ranges).
- **Liferay Objects** (`com.liferay.object.api`) must be installed —
  Morphix's Execute/Reconcile/Rollback/REST features all degrade to
  read-only (Discover/Analyze only) when it is absent
  (`MorphixObjectServices.isObjectsAvailable()`).
- Java 11 runtime (module is compiled with `-source 11 -target 11`, same
  as the rest of this workspace).
- Optional: JAX-RS whiteboard (`com.liferay.portal.remote.jaxrs.whiteboard`)
  for the v2.0 REST API. If it is not deployed, `MorphixRestApplication`
  simply never activates — the portlet keeps working normally.

## 2. Two packaging paths

### Path A — LPKG (offline bundle install)

1. Build the module: `./gradlew :modules:liferay-morphix:jar`.
2. Wrap the resulting `.jar` in an LPKG manifest per Liferay's
   [App Development Framework](https://learn.liferay.com) "Deploying an
   App as an LPKG File" guide — this is a zip with `liferay-marketplace.properties`
   describing the app id, version, and OSGi bundle(s) it contains.
3. LPKG installs go through `Control Panel → Apps → App Manager` (or the
   `deploy/` hot-deploy folder for dev). No network access to Marketplace
   is required — this is the right path for regulated / air-gapped
   customers.

### Path B — Workspace publish (Marketplace listing)

1. Register a Liferay Marketplace developer/publisher account.
2. Follow Liferay's "Publish an App" flow to create a Marketplace listing
   (app name, description, screenshots, supported DXP versions, pricing
   tier if any).
3. Upload the built `.jar` (or an LPKG containing it) as the app artifact.
   Marketplace re-signs and re-hosts the artifact for customer downloads.
4. Every Bundle-Version bump (see `bnd.bnd`) needs a corresponding
   Marketplace release entry so App Manager can detect and offer updates.

## 3. Permissions the app needs at install time

Morphix does not define custom permissions/resource actions beyond what
already ships (`resource-actions/default.xml`) — access to the Morphix
control panel entry itself is gated by the portlet's own
`jakarta.portlet.security-role-ref` (administrator / power-user / user)
plus the runtime `AdminGuard` check (company admin or omniadmin only).
When packaging for Marketplace, call out to the installer:

- **Company Administrator or Omniadmin** — required to open the Morphix
  control panel entry and to call any Morphix REST endpoint
  (`AdminGuard.requireCompanyAdmin()`); there is no lower-privilege mode.
- **Liferay Objects** create/manage permissions — Morphix creates Object
  folders, definitions, fields, relationships, and entries on the
  installing admin's behalf via `*LocalService` calls, so the deploying
  user's account needs standing Objects admin rights in the target
  company.
- **Batch Engine + Object Admin REST OAuth scopes** — only needed if the
  customer also deploys the **batch client extension** Morphix exports
  (`Liferay.Headless.Batch.Engine.everything`,
  `Liferay.Object.Admin.REST.everything`) to promote Object definitions to
  another environment.
- **JDBC access to the Service Builder tables being migrated** — Morphix
  reads (and, on Execute, only reads) the source tables directly via
  `DataAccess.getConnection()`; no destructive SB table operations are
  ever issued (enforced by design — see "Out of scope" in
  `SERVICE-BUILDER-TO-OBJECTS-FEATURES.md`).

## 4. What is NOT automated

- LPKG manifest generation.
- Marketplace listing creation / screenshots / pricing.
- Code signing.
- Multi-DXP-version compatibility matrix testing.

Treat this document as the packaging runbook a release engineer follows
by hand; a future Morphix release may add a `./gradlew buildLPKG` task if
there is demand.
