package com.morphix.web.execute;

import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Morphix v2.0: result of {@link RollbackService#rollback(String, long)} —
 * how many migrated Object entries were deleted, skipped (already gone), or
 * failed, per {@link MorphixJob.MigratedEntry}.
 */
public class RollbackReport implements Serializable {

	public static class RollbackEntry implements Serializable {

		public RollbackEntry(String entityName, String erc, String message) {
			_entityName = entityName;
			_erc = erc;
			_message = message;
		}

		public String getEntityName() {
			return _entityName;
		}

		public String getErc() {
			return _erc;
		}

		public String getMessage() {
			return _message;
		}

		private final String _entityName;
		private final String _erc;
		private final String _message;

	}

	public RollbackReport(String jobId) {
		_jobId = jobId;
		_generatedAt = Instant.now();
	}

	public void addDeleted(String entityName, String erc) {
		_deleted.add(new RollbackEntry(entityName, erc, null));
	}

	public void addFailed(String entityName, String erc, String message) {
		_failed.add(new RollbackEntry(entityName, erc, message));
	}

	public void addSkipped(String entityName, String erc, String message) {
		_skipped.add(new RollbackEntry(entityName, erc, message));
	}

	public int getDeletedCount() {
		return _deleted.size();
	}

	public List<RollbackEntry> getDeleted() {
		return Collections.unmodifiableList(_deleted);
	}

	public List<RollbackEntry> getFailed() {
		return Collections.unmodifiableList(_failed);
	}

	public Instant getGeneratedAt() {
		return _generatedAt;
	}

	public String getJobId() {
		return _jobId;
	}

	public List<RollbackEntry> getSkipped() {
		return Collections.unmodifiableList(_skipped);
	}

	public int getTotalCount() {
		return _deleted.size() + _skipped.size() + _failed.size();
	}

	public boolean isAllSucceeded() {
		return _failed.isEmpty();
	}

	public JSONObject toJSONObject() {
		JSONObject root = JSONFactoryUtil.createJSONObject();

		root.put("jobId", _safeString(_jobId));
		root.put("generatedAt", _generatedAt.toString());
		root.put("total", getTotalCount());
		root.put("deletedCount", _deleted.size());
		root.put("skippedCount", _skipped.size());
		root.put("failedCount", _failed.size());
		root.put("allSucceeded", isAllSucceeded());
		root.put("deleted", _toJSONArray(_deleted));
		root.put("skipped", _toJSONArray(_skipped));
		root.put("failed", _toJSONArray(_failed));

		return root;
	}

	private JSONArray _toJSONArray(List<RollbackEntry> entries) {
		JSONArray array = JSONFactoryUtil.createJSONArray();

		for (RollbackEntry entry : entries) {
			JSONObject json = JSONFactoryUtil.createJSONObject();

			json.put("entityName", _safeString(entry.getEntityName()));
			json.put("erc", _safeString(entry.getErc()));

			if (entry.getMessage() != null) {
				json.put("message", entry.getMessage());
			}

			array.put(json);
		}

		return array;
	}

	private static String _safeString(String value) {
		return (value == null) ? "" : value;
	}

	private final List<RollbackEntry> _deleted = new ArrayList<>();
	private final List<RollbackEntry> _failed = new ArrayList<>();
	private final Instant _generatedAt;
	private final String _jobId;
	private final List<RollbackEntry> _skipped = new ArrayList<>();

}
