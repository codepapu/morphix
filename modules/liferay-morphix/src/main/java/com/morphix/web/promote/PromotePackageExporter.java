package com.morphix.web.promote;

import com.morphix.web.analyze.DryRunReport;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.execute.MorphixJob;
import com.morphix.web.util.MorphixRunbookExporter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import java.nio.charset.StandardCharsets;

import java.time.Instant;

import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Morphix v2.0: bundles everything needed to promote a migration plan to
 * another environment into a single downloadable ZIP:
 *
 * <ul>
 *   <li>{@code batch-client-extension/} — the {@link
 *       BatchClientExtensionExporter} output, nested as-is</li>
 *   <li>{@code runbook.md} — the existing Morphix runbook export</li>
 *   <li>{@code partition-preflight.json} / {@code .md} — {@link
 *       PartitionPreflightService} results for the <em>current</em>
 *       environment (re-run pre-flight again on the target before
 *       promoting)</li>
 *   <li>{@code ci/morphix-ci.sh} — curl examples against the Morphix REST
 *       API for CI pipelines</li>
 *   <li>{@code README.md} — multi-env promote steps</li>
 * </ul>
 */
public final class PromotePackageExporter {

	public static byte[] generateZip(
			MigrationPlan plan, DryRunReport dryRun, MorphixJob job)
		throws Exception {

		ByteArrayOutputStream byteArrayOutputStream =
			new ByteArrayOutputStream();

		PartitionPreflightReport preflightReport =
			PartitionPreflightService.run(plan);

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				byteArrayOutputStream)) {

			_copyNested(
				zipOutputStream, BatchClientExtensionExporter.generateZip(plan),
				"batch-client-extension/");

			_writeEntry(
				zipOutputStream, "runbook.md",
				MorphixRunbookExporter.toMarkdown(plan, dryRun, job));
			_writeEntry(
				zipOutputStream, "partition-preflight.json",
				preflightReport.toJson());
			_writeEntry(
				zipOutputStream, "partition-preflight.md",
				preflightReport.toMarkdown());
			_writeEntry(
				zipOutputStream, "ci/morphix-ci.sh", _buildCiScript(plan));
			_writeEntry(
				zipOutputStream, "README.md",
				_buildReadme(plan, preflightReport));
		}

		return byteArrayOutputStream.toByteArray();
	}

	private static void _copyNested(
			ZipOutputStream zipOutputStream, byte[] nestedZipBytes,
			String prefix)
		throws Exception {

		try (ZipInputStream zipInputStream = new ZipInputStream(
				new ByteArrayInputStream(nestedZipBytes))) {

			ZipEntry entry;

			while ((entry = zipInputStream.getNextEntry()) != null) {
				if (entry.isDirectory()) {
					continue;
				}

				zipOutputStream.putNextEntry(
					new ZipEntry(prefix + entry.getName()));

				byte[] buffer = new byte[8192];
				int read;

				while ((read = zipInputStream.read(buffer)) >= 0) {
					zipOutputStream.write(buffer, 0, read);
				}

				zipOutputStream.closeEntry();
			}
		}
	}

	private static String _buildCiScript(MigrationPlan plan) {
		StringBuilder sb = new StringBuilder();

		sb.append("#!/usr/bin/env bash\n");
		sb.append("#\n");
		sb.append(
			"# Morphix v2.0 CI helper for namespace \"");
		sb.append(plan.getNamespace());
		sb.append("\".\n");
		sb.append(
			"# Generated ");
		sb.append(Instant.now());
		sb.append(".\n");
		sb.append("#\n");
		sb.append(
			"# Requires: curl, jq. Set MORPHIX_HOST / MORPHIX_TOKEN " +
				"before running, e.g.:\n");
		sb.append("#   export MORPHIX_HOST=\"http://localhost:8080\"\n");
		sb.append(
			"#   export MORPHIX_TOKEN=\"<p_auth or OAuth2 bearer " +
				"token>\"\n");
		sb.append("set -euo pipefail\n\n");
		sb.append("HOST=\"${MORPHIX_HOST:-http://localhost:8080}\"\n");
		sb.append("AUTH=\"${MORPHIX_TOKEN:-}\"\n\n");
		sb.append("curl_json() {\n");
		sb.append(
			"\tcurl -sS -H \"Authorization: Bearer ${AUTH}\" " +
				"-H \"Accept: application/json\" \"$@\"\n");
		sb.append("}\n\n");
		sb.append("echo \"== Morphix readiness ==\"\n");
		sb.append("curl_json \"${HOST}/o/morphix/v1.0/ready\" | jq .\n\n");
		sb.append("echo \"== Morphix jobs ==\"\n");
		sb.append("curl_json \"${HOST}/o/morphix/v1.0/jobs\" | jq .\n\n");
		sb.append("echo \"== Dry-run a service.xml (CI gate) ==\"\n");
		sb.append("# SERVICE_XML_FILE=\"path/to/service.xml\"\n");
		sb.append("# jq -Rs '{serviceXml: ., useSessionPlan: false}' " +
			"\"$SERVICE_XML_FILE\" | \\\n");
		sb.append("#   curl -sS -X POST -H \"Authorization: Bearer " +
			"${AUTH}\" -H \"Content-Type: application/json\" \\\n");
		sb.append("#     \"${HOST}/o/morphix/v1.0/ci/dry-run-report\" " +
			"-d @- | jq .\n\n");
		sb.append(
			"echo \"== Rollback a job (destructive — Object entries " +
				"only, never Service Builder tables) ==\"\n");
		sb.append("# JOB_ID=\"<jobId from /v1.0/jobs>\"\n");
		sb.append(
			"# curl -sS -X POST -H \"Authorization: Bearer ${AUTH}\" \\\n");
		sb.append(
			"#   \"${HOST}/o/morphix/v1.0/jobs/${JOB_ID}/rollback\" | " +
				"jq .\n");

		return sb.toString();
	}

	private static String _buildReadme(
		MigrationPlan plan, PartitionPreflightReport preflightReport) {

		StringBuilder sb = new StringBuilder();

		sb.append("# Morphix Promote Package — ");
		sb.append(plan.getNamespace());
		sb.append("\n\n");
		sb.append(
			"Generated by Morphix v2.0. Everything needed to promote " +
				"this migration plan from this environment to another " +
					"(staging, prod) is in this ZIP.\n\n");
		sb.append("## Current environment pre-flight\n\n");
		sb.append("Overall status: **");
		sb.append(preflightReport.getOverallStatus());
		sb.append("**. See `partition-preflight.md` for the full check " +
			"list. **Re-run the Partition Pre-flight download against " +
				"the target environment too** — this snapshot only " +
					"covers where the ZIP was generated.\n\n");
		sb.append("## Promote steps\n\n");
		sb.append(
			"1. Run **Partition Pre-flight** on the target environment " +
				"and confirm no FAIL rows (WARN rows should be reviewed " +
					"by a human).\n");
		sb.append(
			"2. Deploy `batch-client-extension/` to the target " +
				"environment (`liferay-cx deploy` or `blade deploy` from " +
					"a Liferay workspace) — creates the Object folder + " +
						"definitions via the Batch Engine.\n");
		sb.append(
			"3. Confirm in Objects admin on the target that every " +
				"entity's Object definition is **Approved**.\n");
		sb.append(
			"4. If this plan has Object relationships or Picklist " +
				"fields, re-create them by hand on the target (see the " +
					"batch client extension `README.md` — v2.0 does not " +
						"export those yet).\n");
		sb.append(
			"5. Point this Morphix instance's `morphix.batch.size` / " +
				"JDBC datasource at the target's Service Builder tables " +
					"(or run Morphix directly on the target) and run " +
						"**Migrate data**.\n");
		sb.append(
			"6. Use `ci/morphix-ci.sh` (or the raw REST calls in " +
				"`runbook.md`) to gate promotion in CI — dry-run must " +
					"come back HTTP 200 (no BLOCKED fields), and Rollback " +
						"is available if the target run goes wrong.\n\n");
		sb.append("## Rollback\n\n");
		sb.append(
			"`RollbackService` (via the portlet **Rollback** button or " +
				"`POST /o/morphix/v1.0/jobs/{jobId}/rollback`) deletes " +
					"every Object entry a job created — Service Builder " +
						"tables are never touched. Object definitions " +
							"stay in place so you can re-run migrate.\n");

		return sb.toString();
	}

	private static void _writeEntry(
			ZipOutputStream zipOutputStream, String entryName,
			String content)
		throws Exception {

		zipOutputStream.putNextEntry(new ZipEntry(entryName));
		zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
		zipOutputStream.closeEntry();
	}

	private PromotePackageExporter() {
	}

}
