package com.morphix.web.reconcile;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reconciliation report comparing SB row counts vs Object entry counts.
 */
public class ReconcileReport implements Serializable {

	public static class EntityReconcileResult implements Serializable {

		public EntityReconcileResult(
			String entityName, String table, long sbRowCount,
			long objectEntryCount, boolean pass, List<String> sampleErcs,
			String errorMessage) {

			_entityName = entityName;
			_table = table;
			_sbRowCount = sbRowCount;
			_objectEntryCount = objectEntryCount;
			_pass = pass;
			_sampleErcs = new ArrayList<>(sampleErcs);
			_errorMessage = errorMessage;
		}

		public String getEntityName() {
			return _entityName;
		}

		public String getErrorMessage() {
			return _errorMessage;
		}

		public long getObjectEntryCount() {
			return _objectEntryCount;
		}

		public long getSbRowCount() {
			return _sbRowCount;
		}

		public List<String> getSampleErcs() {
			return Collections.unmodifiableList(_sampleErcs);
		}

		public String getTable() {
			return _table;
		}

		public boolean isPass() {
			return _pass;
		}

		private final String _entityName;
		private final String _errorMessage;
		private final long _objectEntryCount;
		private final boolean _pass;
		private final long _sbRowCount;
		private final List<String> _sampleErcs;
		private final String _table;

	}

	public ReconcileReport(List<EntityReconcileResult> results) {
		_results = new ArrayList<>(results);
		_generatedAt = Instant.now();
	}

	public Instant getGeneratedAt() {
		return _generatedAt;
	}

	public List<EntityReconcileResult> getResults() {
		return Collections.unmodifiableList(_results);
	}

	public boolean isAllPass() {
		for (EntityReconcileResult result : _results) {
			if (!result.isPass()) {
				return false;
			}
		}

		return true;
	}

	public String toCsv() {
		StringBuilder sb = new StringBuilder();

		sb.append("entity,table,sbRows,objectEntries,pass,sampleErcs,error\n");

		for (EntityReconcileResult result : _results) {
			sb.append(_csvEscape(result.getEntityName()));
			sb.append(',');
			sb.append(_csvEscape(result.getTable()));
			sb.append(',');
			sb.append(result.getSbRowCount());
			sb.append(',');
			sb.append(result.getObjectEntryCount());
			sb.append(',');
			sb.append(result.isPass() ? "PASS" : "FAIL");
			sb.append(',');
			sb.append(_csvEscape(String.join("|", result.getSampleErcs())));
			sb.append(',');
			sb.append(_csvEscape(result.getErrorMessage()));
			sb.append('\n');
		}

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

	private final Instant _generatedAt;
	private final List<EntityReconcileResult> _results;

}
