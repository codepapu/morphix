package com.morphix.web.execute;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Tracks one Morphix execute job (create / migrate / createAndMigrate).
 */
public class MorphixJob implements Serializable {

	public enum Status {
		PENDING, RUNNING, COMPLETED, FAILED
	}

	/**
	 * Morphix v2.0: records one successfully migrated Object entry so
	 * {@link RollbackService} can undo a job later by deleting Object
	 * entries — Service Builder tables are never touched.
	 */
	public static class MigratedEntry implements Serializable {

		public MigratedEntry(
			String entityName, String erc, long objectDefinitionId) {

			this(entityName, erc, objectDefinitionId, Instant.now());
		}

		public MigratedEntry(
			String entityName, String erc, long objectDefinitionId,
			Instant timestamp) {

			_entityName = entityName;
			_erc = erc;
			_objectDefinitionId = objectDefinitionId;
			_timestamp = timestamp;
		}

		public String getEntityName() {
			return _entityName;
		}

		public String getErc() {
			return _erc;
		}

		public long getObjectDefinitionId() {
			return _objectDefinitionId;
		}

		public Instant getTimestamp() {
			return _timestamp;
		}

		private final String _entityName;
		private final String _erc;
		private final long _objectDefinitionId;
		private final Instant _timestamp;

	}

	public static class QuarantineEntry implements Serializable {

		public QuarantineEntry(String entity, String pk, String message) {
			_entity = entity;
			_pk = pk;
			_message = message;
			_timestamp = Instant.now();
		}

		public String getEntity() {
			return _entity;
		}

		public String getMessage() {
			return _message;
		}

		public String getPk() {
			return _pk;
		}

		public Instant getTimestamp() {
			return _timestamp;
		}

		private final String _entity;
		private final String _message;
		private final String _pk;
		private final Instant _timestamp;

	}

	public MorphixJob(String action, String namespace) {
		this(UUID.randomUUID().toString(), action, namespace);
	}

	public MorphixJob(String jobId, String action, String namespace) {
		_jobId = jobId;
		_action = action;
		_namespace = namespace;
		_status = Status.PENDING;
		_createdAt = Instant.now();
	}

	public String getAction() {
		return _action;
	}

	public Instant getCreatedAt() {
		return _createdAt;
	}

	public int getCompletedCount() {
		return _completedCount;
	}

	public String getErrorMessage() {
		return _errorMessage;
	}

	public int getFailedCount() {
		return _failedCount;
	}

	public Instant getFinishedAt() {
		return _finishedAt;
	}

	public String getJobId() {
		return _jobId;
	}

	public String getNamespace() {
		return _namespace;
	}

	public int getPendingCount() {
		return _pendingCount;
	}

	public List<QuarantineEntry> getQuarantine() {
		return Collections.unmodifiableList(_quarantine);
	}

	public Instant getStartedAt() {
		return _startedAt;
	}

	public Status getStatus() {
		return _status;
	}

	public boolean isTerminal() {
		return (_status == Status.COMPLETED) || (_status == Status.FAILED);
	}

	public void addQuarantineEntry(String entity, String pk, String message) {
		if (_quarantine.size() < _MAX_QUARANTINE) {
			_quarantine.add(new QuarantineEntry(entity, pk, message));
			MorphixJobStore.persist();
		}
	}

	/**
	 * Morphix v2.0: tracks a successfully migrated Object entry for
	 * {@link RollbackService}. Capped at {@code _MAX_MIGRATED_ENTRIES} —
	 * jobs migrating more rows than that cannot be fully rolled back
	 * through Morphix and must be cleaned up manually (documented in the
	 * runbook / promote package).
	 */
	public void addMigratedEntry(
		String entityName, String erc, long objectDefinitionId) {

		if (_migratedEntries.size() < _MAX_MIGRATED_ENTRIES) {
			_migratedEntries.add(
				new MigratedEntry(entityName, erc, objectDefinitionId));
			MorphixJobStore.persist();
		}
	}

	/**
	 * Morphix v2.0: restores one migrated entry from persisted JSON
	 * without triggering a re-persist (used only while loading).
	 */
	public void restoreMigratedEntry(
		String entityName, String erc, long objectDefinitionId,
		Instant timestamp) {

		if (_migratedEntries.size() < _MAX_MIGRATED_ENTRIES) {
			_migratedEntries.add(
				new MigratedEntry(
					entityName, erc, objectDefinitionId, timestamp));
		}
	}

	public List<MigratedEntry> getMigratedEntries() {
		return Collections.unmodifiableList(_migratedEntries);
	}

	public void markCompleted() {
		_status = Status.COMPLETED;
		_finishedAt = Instant.now();
		MorphixJobStore.persist();
	}

	public void markFailed(String errorMessage) {
		_status = Status.FAILED;
		_errorMessage = errorMessage;
		_finishedAt = Instant.now();
		MorphixJobStore.persist();
	}

	public void markRunning() {
		_status = Status.RUNNING;
		_startedAt = Instant.now();
		MorphixJobStore.persist();
	}

	public void restoreTerminal(Status status, String errorMessage) {
		_status = status;
		_errorMessage = errorMessage;

		if ((_finishedAt == null) &&
			((status == Status.COMPLETED) || (status == Status.FAILED))) {

			_finishedAt = Instant.now();
		}
	}

	public void setCompletedCount(int completedCount) {
		_completedCount = completedCount;
	}

	public void setCreatedAt(Instant createdAt) {
		_createdAt = createdAt;
	}

	public void setFailedCount(int failedCount) {
		_failedCount = failedCount;
	}

	public void setFinishedAt(Instant finishedAt) {
		_finishedAt = finishedAt;
	}

	public void setPendingCount(int pendingCount) {
		_pendingCount = pendingCount;
	}

	public void setStartedAt(Instant startedAt) {
		_startedAt = startedAt;
	}

	public void incrementCompleted() {
		_completedCount++;
		MorphixJobStore.persist();
	}

	public void incrementFailed() {
		_failedCount++;
		MorphixJobStore.persist();
	}

	private static final int _MAX_MIGRATED_ENTRIES = 5000;

	private static final int _MAX_QUARANTINE = 200;

	private final String _action;
	private int _completedCount;
	private Instant _createdAt;
	private String _errorMessage;
	private int _failedCount;
	private Instant _finishedAt;
	private final String _jobId;
	private final List<MigratedEntry> _migratedEntries = new ArrayList<>();
	private final String _namespace;
	private int _pendingCount;
	private final List<QuarantineEntry> _quarantine = new ArrayList<>();
	private Instant _startedAt;
	private volatile Status _status;

}
