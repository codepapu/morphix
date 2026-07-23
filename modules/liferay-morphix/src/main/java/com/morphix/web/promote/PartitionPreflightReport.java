package com.morphix.web.promote;

import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.util.Validator;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Morphix v2.0: partition / target-environment pre-flight report — one
 * {@link CheckResult} per JDBC connectivity, table-existence, and
 * scope-column check. Each check is PASS, WARN, or FAIL; the report's
 * overall status is the worst of all checks.
 */
public class PartitionPreflightReport implements Serializable {

	public static final String STATUS_FAIL = "FAIL";

	public static final String STATUS_PASS = "PASS";

	public static final String STATUS_WARN = "WARN";

	public static class CheckResult implements Serializable {

		public CheckResult(
			String entityName, String checkName, String status,
			String message) {

			_entityName = entityName;
			_checkName = checkName;
			_status = status;
			_message = message;
		}

		public String getCheckName() {
			return _checkName;
		}

		public String getEntityName() {
			return _entityName;
		}

		public String getMessage() {
			return _message;
		}

		public String getStatus() {
			return _status;
		}

		private final String _checkName;
		private final String _entityName;
		private final String _message;
		private final String _status;

	}

	public PartitionPreflightReport(
		String namespace, List<CheckResult> checks) {

		_namespace = namespace;
		_checks = new ArrayList<>(checks);
		_generatedAt = Instant.now();
	}

	public List<CheckResult> getChecks() {
		return Collections.unmodifiableList(_checks);
	}

	public Instant getGeneratedAt() {
		return _generatedAt;
	}

	public String getNamespace() {
		return _namespace;
	}

	public String getOverallStatus() {
		String worst = STATUS_PASS;

		for (CheckResult check : _checks) {
			if (STATUS_FAIL.equals(check.getStatus())) {
				return STATUS_FAIL;
			}

			if (STATUS_WARN.equals(check.getStatus())) {
				worst = STATUS_WARN;
			}
		}

		return worst;
	}

	public String toJson() {
		return toJSONObject().toString();
	}

	public JSONObject toJSONObject() {
		JSONObject root = JSONFactoryUtil.createJSONObject();

		root.put("namespace", _safe(_namespace));
		root.put("generatedAt", _generatedAt.toString());
		root.put("overallStatus", getOverallStatus());

		JSONArray checksArray = JSONFactoryUtil.createJSONArray();

		for (CheckResult check : _checks) {
			JSONObject checkJson = JSONFactoryUtil.createJSONObject();

			checkJson.put(
				"entity",
				Validator.isNotNull(check.getEntityName()) ?
					check.getEntityName() : "");
			checkJson.put("check", _safe(check.getCheckName()));
			checkJson.put("status", _safe(check.getStatus()));
			checkJson.put("message", _safe(check.getMessage()));

			checksArray.put(checkJson);
		}

		root.put("checks", checksArray);

		return root;
	}

	public String toMarkdown() {
		StringBuilder sb = new StringBuilder();

		sb.append("# Morphix Partition Pre-flight — ");
		sb.append(_namespace);
		sb.append("\n\n");
		sb.append("- **Generated:** ");
		sb.append(_generatedAt);
		sb.append("\n");
		sb.append("- **Overall status:** ");
		sb.append(getOverallStatus());
		sb.append("\n\n");
		sb.append("| Entity | Check | Status | Message |\n");
		sb.append("|---|---|---|---|\n");

		for (CheckResult check : _checks) {
			sb.append("| ");
			sb.append(
				Validator.isNotNull(check.getEntityName()) ?
					_escape(check.getEntityName()) : "_(global)_");
			sb.append(" | ");
			sb.append(_escape(check.getCheckName()));
			sb.append(" | ");
			sb.append(check.getStatus());
			sb.append(" | ");
			sb.append(_escape(check.getMessage()));
			sb.append(" |\n");
		}

		return sb.toString();
	}

	private static String _escape(String value) {
		if (value == null) {
			return "";
		}

		return value.replace("|", "\\|").replace("\n", " ").replace("\r", "");
	}

	private static String _safe(String value) {
		return (value == null) ? "" : value;
	}

	private final List<CheckResult> _checks;
	private final Instant _generatedAt;
	private final String _namespace;

}
