package com.morphix.web.analyze;

import com.liferay.object.constants.ObjectDefinitionConstants;

import com.morphix.web.sync.ConflictPolicy;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-entity migration plan. Mutable: objectDefinitionId set after creation.
 */
public class EntityMigrationPlan implements Serializable {

	public EntityMigrationPlan(
		String entityName, String table, String objectDefinitionName,
		String objectDefinitionErc, String scope,
		List<FieldMapping> fieldMappings, List<String> warnings) {

		_entityName = entityName;
		_table = table;
		_objectDefinitionName = objectDefinitionName;
		_objectDefinitionErc = objectDefinitionErc;
		_scope = scope;
		_fieldMappings = new ArrayList<>(fieldMappings);
		_warnings = new ArrayList<>(warnings);
	}

	public ConflictPolicy getConflictPolicy() {
		return _conflictPolicy;
	}

	public String getEntityName() {
		return _entityName;
	}

	public List<FieldMapping> getFieldMappings() {
		return Collections.unmodifiableList(_fieldMappings);
	}

	public EntityMigrationMode getMode() {
		return _mode;
	}

	public List<FieldMapping> getMutableFieldMappings() {
		return _fieldMappings;
	}

	public String getObjectDefinitionErc() {
		return _objectDefinitionErc;
	}

	public long getObjectDefinitionId() {
		return _objectDefinitionId;
	}

	public String getObjectDefinitionName() {
		return _objectDefinitionName;
	}

	public String getRestContextPath() {
		return _restContextPath;
	}

	public String getScope() {
		return _scope;
	}

	/**
	 * Post-create/migrate headless smoke test result (Morphix v1.2), e.g.
	 * {@code "PASS count=42"} or {@code "FAIL: <message>"}. {@code null}
	 * until {@link com.morphix.web.execute.HeadlessSmokeTestService} runs.
	 */
	public String getSmokeResult() {
		return _smokeResult;
	}

	/**
	 * Returns the PK column field mapping, used as the ERC source during data migration.
	 */
	public FieldMapping getPkFieldMapping() {
		for (FieldMapping fieldMapping : _fieldMappings) {
			if (fieldMapping.isPrimaryKey()) {
				return fieldMapping;
			}
		}

		return null;
	}

	public String getTable() {
		return _table;
	}

	public List<String> getWarnings() {
		return Collections.unmodifiableList(_warnings);
	}

	public boolean isSiteScoped() {
		return ObjectDefinitionConstants.SCOPE_SITE.equals(_scope) ||
			ObjectDefinitionConstants.SCOPE_DEPOT.equals(_scope);
	}

	/**
	 * Whether SB &#8596; Object sync (ModelListener / Object Action) is
	 * enabled for this entity (Morphix v1.2), independent of the plan-wide
	 * {@link MigrationPlan#isEnableObjectToSbSync()} toggle.
	 */
	public boolean isSyncEnabled() {
		return _syncEnabled;
	}

	public int blockedCount() {
		int count = 0;

		for (FieldMapping fm : _fieldMappings) {
			if (TypeMappingEngine.STATUS_BLOCKED.equals(fm.getStatus())) {
				count++;
			}
		}

		return count;
	}

	public int partialCount() {
		int count = 0;

		for (FieldMapping fm : _fieldMappings) {
			if (TypeMappingEngine.STATUS_PARTIAL.equals(fm.getStatus())) {
				count++;
			}
		}

		return count;
	}

	public int skippedCount() {
		int count = 0;

		for (FieldMapping fm : _fieldMappings) {
			if (fm.isSkip()) {
				count++;
			}
		}

		return count;
	}

	public int supportedCount() {
		int count = 0;

		for (FieldMapping fm : _fieldMappings) {
			if (TypeMappingEngine.STATUS_SUPPORTED.equals(fm.getStatus()) &&
				!fm.isSkip() && !fm.isRelationship()) {

				count++;
			}
		}

		return count;
	}

	/**
	 * Fields that will actually be created on the Object definition.
	 */
	public int creatableFieldCount() {
		int count = 0;

		for (FieldMapping fm : _fieldMappings) {
			if (!fm.isSkip() && fm.isObjectFieldCandidate()) {
				count++;
			}
		}

		return count;
	}

	/**
	 * Supported/partial columns that could be Object fields but are currently
	 * skipped (used in error messages when Execute finds none to create).
	 */
	public List<String> getSkippedObjectFieldCandidateNames() {
		List<String> names = new ArrayList<>();

		for (FieldMapping fm : _fieldMappings) {
			if (fm.isSkip() && fm.isObjectFieldCandidate()) {
				names.add(fm.getColumnName());
			}
		}

		return names;
	}

	public void setConflictPolicy(ConflictPolicy conflictPolicy) {
		_conflictPolicy = (conflictPolicy != null)
			? conflictPolicy : ConflictPolicy.OBJECT_WINS;
	}

	public void setMode(EntityMigrationMode mode) {
		_mode = (mode != null) ? mode : EntityMigrationMode.MIGRATE;
	}

	public void setObjectDefinitionId(long objectDefinitionId) {
		_objectDefinitionId = objectDefinitionId;
	}

	public void setRestContextPath(String restContextPath) {
		_restContextPath = restContextPath;
	}

	public void setScope(String scope) {
		_scope = scope;
	}

	public void setSmokeResult(String smokeResult) {
		_smokeResult = smokeResult;
	}

	public void setSyncEnabled(boolean syncEnabled) {
		_syncEnabled = syncEnabled;
	}

	private ConflictPolicy _conflictPolicy = ConflictPolicy.OBJECT_WINS;
	private final String _entityName;
	private final List<FieldMapping> _fieldMappings;
	private EntityMigrationMode _mode = EntityMigrationMode.MIGRATE;
	private long _objectDefinitionId;
	private final String _objectDefinitionErc;
	private final String _objectDefinitionName;
	private String _restContextPath;
	private String _scope;
	private String _smokeResult;
	private boolean _syncEnabled;
	private final String _table;
	private final List<String> _warnings;

}
