package com.morphix.web.reconcile;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reconciliation report comparing SB row counts vs Object entry counts,
 * plus relationship link checks (v1.1).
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

	public static class RelationshipReconcileResult implements Serializable {

		public RelationshipReconcileResult(
			String relationshipName, String cardinality, long sbLinkCount,
			long objectLinkCount, boolean pass, String errorMessage) {

			_relationshipName = relationshipName;
			_cardinality = cardinality;
			_sbLinkCount = sbLinkCount;
			_objectLinkCount = objectLinkCount;
			_pass = pass;
			_errorMessage = errorMessage;
		}

		public String getCardinality() {
			return _cardinality;
		}

		public String getErrorMessage() {
			return _errorMessage;
		}

		public long getObjectLinkCount() {
			return _objectLinkCount;
		}

		public String getRelationshipName() {
			return _relationshipName;
		}

		public long getSbLinkCount() {
			return _sbLinkCount;
		}

		public boolean isPass() {
			return _pass;
		}

		private final String _cardinality;
		private final String _errorMessage;
		private final long _objectLinkCount;
		private final boolean _pass;
		private final String _relationshipName;
		private final long _sbLinkCount;

	}

	public ReconcileReport(
		List<EntityReconcileResult> results,
		List<RelationshipReconcileResult> relationshipResults) {

		_results = new ArrayList<>(results);
		_relationshipResults = new ArrayList<>(relationshipResults);
		_generatedAt = Instant.now();
	}

	public Instant getGeneratedAt() {
		return _generatedAt;
	}

	public List<RelationshipReconcileResult> getRelationshipResults() {
		return Collections.unmodifiableList(_relationshipResults);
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

		for (RelationshipReconcileResult result : _relationshipResults) {
			if (!result.isPass()) {
				return false;
			}
		}

		return true;
	}

	public String toCsv() {
		StringBuilder sb = new StringBuilder();

		sb.append("type,name,detail,sbCount,objectCount,pass,error\n");

		for (EntityReconcileResult result : _results) {
			sb.append("entity,");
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
			sb.append(_csvEscape(result.getErrorMessage()));
			sb.append('\n');
		}

		for (RelationshipReconcileResult result : _relationshipResults) {
			sb.append("relationship,");
			sb.append(_csvEscape(result.getRelationshipName()));
			sb.append(',');
			sb.append(_csvEscape(result.getCardinality()));
			sb.append(',');
			sb.append(result.getSbLinkCount());
			sb.append(',');
			sb.append(result.getObjectLinkCount());
			sb.append(',');
			sb.append(result.isPass() ? "PASS" : "FAIL");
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
	private final List<RelationshipReconcileResult> _relationshipResults;
	private final List<EntityReconcileResult> _results;

}
