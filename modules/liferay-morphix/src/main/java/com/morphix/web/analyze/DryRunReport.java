package com.morphix.web.analyze;

import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Validator;

import java.io.Serializable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import java.time.Instant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dry-run report: per-entity row count estimates (via JDBC) + field mapping summary.
 * Exportable as CSV and JSON.
 */
public class DryRunReport implements Serializable {

	public DryRunReport(MigrationPlan migrationPlan) {
		_migrationPlan = migrationPlan;
		_generatedAt = Instant.now();
		_rowCounts = _estimateRowCounts(migrationPlan);
	}

	public Instant getGeneratedAt() {
		return _generatedAt;
	}

	public MigrationPlan getMigrationPlan() {
		return _migrationPlan;
	}

	public Map<String, Long> getRowCounts() {
		return _rowCounts;
	}

	public long getRowCount(String entityName) {
		Long count = _rowCounts.get(entityName);

		return (count != null) ? count : -1L;
	}

	public String toCsv() {
		StringBuilder sb = new StringBuilder();

		sb.append(
			"entity,table,objectName,status,totalFields,supported,partial," +
				"blocked,skipped,estimatedRows\n");

		for (EntityMigrationPlan entityPlan :
				_migrationPlan.getEntityPlans()) {

			List<FieldMapping> fields = entityPlan.getFieldMappings();

			int total = fields.size();
			int supported = entityPlan.supportedCount();
			int partial = entityPlan.partialCount();
			int blocked = entityPlan.blockedCount();
			int skipped = entityPlan.skippedCount();
			long rows = getRowCount(entityPlan.getEntityName());

			sb.append(_csvEscape(entityPlan.getEntityName()));
			sb.append(',');
			sb.append(_csvEscape(entityPlan.getTable()));
			sb.append(',');
			sb.append(_csvEscape(entityPlan.getObjectDefinitionName()));
			sb.append(',');
			sb.append(blocked > 0 ? "BLOCKED" : (partial > 0 ? "PARTIAL" : "OK"));
			sb.append(',');
			sb.append(total);
			sb.append(',');
			sb.append(supported);
			sb.append(',');
			sb.append(partial);
			sb.append(',');
			sb.append(blocked);
			sb.append(',');
			sb.append(skipped);
			sb.append(',');
			sb.append(rows >= 0 ? rows : "N/A");
			sb.append('\n');
		}

		return sb.toString();
	}

	public String toJson() {
		StringBuilder sb = new StringBuilder();

		sb.append("{\n");
		sb.append("  \"namespace\": \"");
		sb.append(_jsonEscape(_migrationPlan.getNamespace()));
		sb.append("\",\n");
		sb.append("  \"generatedAt\": \"");
		sb.append(_generatedAt.toString());
		sb.append("\",\n");
		sb.append("  \"entities\": [\n");

		List<EntityMigrationPlan> entityPlans = _migrationPlan.getEntityPlans();

		for (int i = 0; i < entityPlans.size(); i++) {
			EntityMigrationPlan entityPlan = entityPlans.get(i);

			sb.append("    {\n");
			sb.append("      \"entity\": \"");
			sb.append(_jsonEscape(entityPlan.getEntityName()));
			sb.append("\",\n");
			sb.append("      \"table\": \"");
			sb.append(_jsonEscape(entityPlan.getTable()));
			sb.append("\",\n");
			sb.append("      \"objectName\": \"");
			sb.append(_jsonEscape(entityPlan.getObjectDefinitionName()));
			sb.append("\",\n");
			sb.append("      \"estimatedRows\": ");
			sb.append(getRowCount(entityPlan.getEntityName()));
			sb.append(",\n");
			sb.append("      \"supported\": ");
			sb.append(entityPlan.supportedCount());
			sb.append(",\n");
			sb.append("      \"partial\": ");
			sb.append(entityPlan.partialCount());
			sb.append(",\n");
			sb.append("      \"blocked\": ");
			sb.append(entityPlan.blockedCount());
			sb.append(",\n");
			sb.append("      \"skipped\": ");
			sb.append(entityPlan.skippedCount());
			sb.append(",\n");
			sb.append("      \"fields\": [\n");

			List<FieldMapping> fields = entityPlan.getFieldMappings();

			for (int j = 0; j < fields.size(); j++) {
				FieldMapping fm = fields.get(j);

				sb.append("        {\n");
				sb.append("          \"column\": \"");
				sb.append(_jsonEscape(fm.getColumnName()));
				sb.append("\",\n");
				sb.append("          \"objectField\": \"");
				sb.append(_jsonEscape(fm.getObjectFieldName()));
				sb.append("\",\n");
				sb.append("          \"status\": \"");
				sb.append(_jsonEscape(fm.getStatus()));
				sb.append("\",\n");
				sb.append("          \"skip\": ");
				sb.append(fm.isSkip());

				if (Validator.isNotNull(fm.getReason())) {
					sb.append(",\n");
					sb.append("          \"reason\": \"");
					sb.append(_jsonEscape(fm.getReason()));
					sb.append("\"");
				}

				sb.append("\n        }");

				if (j < (fields.size() - 1)) {
					sb.append(',');
				}

				sb.append('\n');
			}

			sb.append("      ]\n");
			sb.append("    }");

			if (i < (entityPlans.size() - 1)) {
				sb.append(',');
			}

			sb.append('\n');
		}

		sb.append("  ]\n");
		sb.append("}\n");

		return sb.toString();
	}

	private static String _csvEscape(String value) {
		if (value == null) {
			return "";
		}

		if (value.contains(",") || value.contains("\"") ||
			value.contains("\n")) {

			return "\"" + value.replace("\"", "\"\"") + "\"";
		}

		return value;
	}

	private static Map<String, Long> _estimateRowCounts(
		MigrationPlan migrationPlan) {

		Map<String, Long> rowCounts = new LinkedHashMap<>();

		for (EntityMigrationPlan entityPlan : migrationPlan.getEntityPlans()) {
			String table = entityPlan.getTable();
			long count = _countRows(table);

			rowCounts.put(entityPlan.getEntityName(), count);
		}

		return rowCounts;
	}

	private static long _countRows(String table) {
		if (Validator.isNull(table)) {
			return -1L;
		}

		try (Connection connection = DataAccess.getConnection();
			Statement statement = connection.createStatement();
			ResultSet resultSet = statement.executeQuery(
				"SELECT COUNT(*) FROM " + table)) {

			if (resultSet.next()) {
				return resultSet.getLong(1);
			}
		}
		catch (Exception exception) {
			_log.debug("Unable to count rows in table " + table, exception);
		}

		return -1L;
	}

	private static String _jsonEscape(String value) {
		if (value == null) {
			return "";
		}

		return value.replace("\\", "\\\\").replace("\"", "\\\"").replace(
			"\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
	}

	private static final Log _log = LogFactoryUtil.getLog(DryRunReport.class);

	private final Instant _generatedAt;
	private final MigrationPlan _migrationPlan;
	private final Map<String, Long> _rowCounts;

}
