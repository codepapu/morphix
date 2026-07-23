package com.morphix.web.util;

import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.DryRunReport;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.analyze.RelationshipMapping;
import com.morphix.web.execute.MorphixJob;

import java.time.Instant;

import java.util.List;

/**
 * Morphix v1.2: exports a single Markdown runbook summarizing a migration
 * plan, its dry-run estimates, its last execute job, and the follow-up
 * steps for the INTEGRATE stub / sync listener ZIPs. Meant to be handed to
 * whoever owns the customer's Service Builder module after Morphix has
 * done its part.
 */
public final class MorphixRunbookExporter {

	public static String toMarkdown(
		MigrationPlan plan, DryRunReport dryRun, MorphixJob lastJob) {

		StringBuilder sb = new StringBuilder();

		_appendHeader(sb, plan);
		_appendEntities(sb, plan, dryRun);
		_appendRelationships(sb, plan);
		_appendJobSummary(sb, lastJob);
		_appendNextSteps(sb, plan);

		return sb.toString();
	}

	private static void _appendHeader(StringBuilder sb, MigrationPlan plan) {
		sb.append("# Morphix Runbook — ");
		sb.append(plan.getNamespace());
		sb.append("\n\n");
		sb.append("- **Generated:** ");
		sb.append(Instant.now());
		sb.append("\n");
		sb.append("- **Namespace:** `");
		sb.append(plan.getNamespace());
		sb.append("`\n");
		sb.append("- **Package:** `");
		sb.append(plan.getPackagePath());
		sb.append("`\n");
		sb.append("- **Entities:** ");
		sb.append(plan.getEntityPlans().size());
		sb.append("\n");
		sb.append("- **Object \u2194 SB sync enabled:** ");
		sb.append(plan.isEnableObjectToSbSync());
		sb.append("\n");
		sb.append("- **Sync webhook URL:** ");
		sb.append(
			Validator.isNotNull(plan.getSyncWebhookUrl())
				? ("`" + plan.getSyncWebhookUrl() + "`") : "_(none configured)_");
		sb.append("\n\n");
	}

	private static void _appendEntities(
		StringBuilder sb, MigrationPlan plan, DryRunReport dryRun) {

		sb.append("## Entities\n\n");

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			sb.append("### ");
			sb.append(entityPlan.getEntityName());
			sb.append("\n\n");
			sb.append("| Attribute | Value |\n");
			sb.append("|---|---|\n");
			sb.append("| Mode | ");
			sb.append(entityPlan.getMode().getKey());
			sb.append(" |\n");
			sb.append("| Scope | ");
			sb.append(
				Validator.isNotNull(entityPlan.getScope())
					? entityPlan.getScope() : "company");
			sb.append(" |\n");
			sb.append("| Conflict policy | ");
			sb.append(entityPlan.getConflictPolicy().getKey());
			sb.append(" |\n");
			sb.append("| Sync enabled | ");
			sb.append(entityPlan.isSyncEnabled());
			sb.append(" |\n");
			sb.append("| Object definition | ");
			sb.append(
				_escape(entityPlan.getObjectDefinitionName()) + " (`" +
					_escape(entityPlan.getObjectDefinitionErc()) + "`)");
			sb.append(" |\n");
			sb.append("| Object definition id | ");
			sb.append(entityPlan.getObjectDefinitionId());
			sb.append(" |\n");
			sb.append("| Estimated rows | ");
			sb.append(_rowCount(dryRun, entityPlan.getEntityName()));
			sb.append(" |\n");
			sb.append("| Smoke result | ");
			sb.append(
				Validator.isNotNull(entityPlan.getSmokeResult())
					? _escape(entityPlan.getSmokeResult()) : "_(not run)_");
			sb.append(" |\n\n");

			_appendFieldMappings(sb, entityPlan);
			_appendWarnings(sb, entityPlan);
		}
	}

	private static void _appendFieldMappings(
		StringBuilder sb, EntityMigrationPlan entityPlan) {

		List<FieldMapping> fieldMappings = entityPlan.getFieldMappings();

		if (fieldMappings.isEmpty()) {
			return;
		}

		sb.append("| Column | Object field | Status | Skip |\n");
		sb.append("|---|---|---|---|\n");

		for (FieldMapping fieldMapping : fieldMappings) {
			sb.append("| ");
			sb.append(_escape(fieldMapping.getColumnName()));
			sb.append(" | ");
			sb.append(_escape(fieldMapping.getObjectFieldName()));
			sb.append(" | ");
			sb.append(_escape(fieldMapping.getStatus()));
			sb.append(" | ");
			sb.append(fieldMapping.isSkip());
			sb.append(" |\n");
		}

		sb.append("\n");
	}

	private static void _appendWarnings(
		StringBuilder sb, EntityMigrationPlan entityPlan) {

		List<String> warnings = entityPlan.getWarnings();

		if (warnings.isEmpty()) {
			return;
		}

		sb.append("**Warnings:**\n\n");

		for (String warning : warnings) {
			sb.append("- ");
			sb.append(_escape(warning));
			sb.append("\n");
		}

		sb.append("\n");
	}

	private static void _appendRelationships(
		StringBuilder sb, MigrationPlan plan) {

		List<RelationshipMapping> relationshipMappings =
			plan.getRelationshipMappings();

		sb.append("## Relationships\n\n");

		if (relationshipMappings.isEmpty()) {
			sb.append("_No relationships detected._\n\n");

			return;
		}

		sb.append("| Relationship | From | To | Cardinality | Skip |\n");
		sb.append("|---|---|---|---|---|\n");

		for (RelationshipMapping relationshipMapping : relationshipMappings) {
			sb.append("| ");
			sb.append(_escape(relationshipMapping.getRelationshipName()));
			sb.append(" | ");
			sb.append(_escape(relationshipMapping.getFromEntity()));
			sb.append(" | ");
			sb.append(_escape(relationshipMapping.getToEntity()));
			sb.append(" | ");
			sb.append(_escape(relationshipMapping.getCardinality()));
			sb.append(" | ");
			sb.append(relationshipMapping.isSkip());
			sb.append(" |\n");
		}

		sb.append("\n");
	}

	private static void _appendJobSummary(
		StringBuilder sb, MorphixJob lastJob) {

		sb.append("## Last job\n\n");

		if (lastJob == null) {
			sb.append("_No Morphix execute job has been run yet._\n\n");

			return;
		}

		sb.append("| Attribute | Value |\n");
		sb.append("|---|---|\n");
		sb.append("| Job id | `" + lastJob.getJobId() + "` |\n");
		sb.append("| Action | " + _escape(lastJob.getAction()) + " |\n");
		sb.append("| Status | " + lastJob.getStatus() + " |\n");
		sb.append("| Completed | " + lastJob.getCompletedCount() + " |\n");
		sb.append("| Failed | " + lastJob.getFailedCount() + " |\n");
		sb.append(
			"| Quarantine entries | " + lastJob.getQuarantine().size() +
				" |\n\n");

		List<MorphixJob.QuarantineEntry> quarantine =
			lastJob.getQuarantine();

		if (quarantine.isEmpty()) {
			return;
		}

		sb.append("### Quarantine\n\n");
		sb.append("| Entity | Key | Message |\n");
		sb.append("|---|---|---|\n");

		int shown = 0;

		for (MorphixJob.QuarantineEntry entry : quarantine) {
			if (shown >= _MAX_QUARANTINE_ROWS) {
				sb.append(
					"| _(" + (quarantine.size() - shown) +
						" more, see Audit)_ | | |\n");

				break;
			}

			sb.append("| ");
			sb.append(_escape(entry.getEntity()));
			sb.append(" | ");
			sb.append(_escape(entry.getPk()));
			sb.append(" | ");
			sb.append(_escape(entry.getMessage()));
			sb.append(" |\n");

			shown++;
		}

		sb.append("\n");
	}

	private static void _appendNextSteps(
		StringBuilder sb, MigrationPlan plan) {

		sb.append("## Next steps\n\n");
		sb.append("### INTEGRATE stubs\n\n");
		sb.append(
			"For every entity classified as **Integrate as system " +
				"object**, download the `SystemObjectDefinitionManager` " +
					"stub ZIP from Execute, add a `compileOnly` " +
						"dependency on this customer's own `*-api` / " +
							"`*-service` modules, replace the " +
								"`UnsupportedOperationException` TODOs, " +
									"and deploy.\n\n");
		sb.append("### Sync listeners\n\n");
		sb.append(
			"For entities with sync enabled or classified as **Migrate**, " +
				"download the `ModelListener` sync stub ZIP to push " +
					"Service Builder writes into Objects, and — if " +
						"`" + plan.getNamespace() +
							"` has a sync webhook URL configured — the " +
								"matching Object \u2192 SB webhook Object " +
									"Actions are wired up automatically by " +
										"`ObjectSyncActionService` on " +
											"Execute.\n\n");
		sb.append(
			"Keep the `ObjectActionThreadLocal." +
				"setSkipObjectActionExecution` recursion guard in both " +
					"directions — it is what stops SB \u2192 Object and " +
						"Object \u2192 SB sync from looping forever.\n");
	}

	private static long _rowCount(DryRunReport dryRun, String entityName) {
		if (dryRun == null) {
			return -1L;
		}

		return dryRun.getRowCount(entityName);
	}

	private static String _escape(String value) {
		if (value == null) {
			return "";
		}

		return value.replace(
			"|", "\\|"
		).replace(
			"\n", " "
		).replace(
			"\r", ""
		);
	}

	private static final int _MAX_QUARANTINE_ROWS = 50;

	private MorphixRunbookExporter() {
	}

}
