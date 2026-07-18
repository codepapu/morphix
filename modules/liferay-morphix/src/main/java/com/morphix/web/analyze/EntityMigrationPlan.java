package com.morphix.web.analyze;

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
		String objectDefinitionErc, List<FieldMapping> fieldMappings,
		List<String> warnings) {

		_entityName = entityName;
		_table = table;
		_objectDefinitionName = objectDefinitionName;
		_objectDefinitionErc = objectDefinitionErc;
		_fieldMappings = new ArrayList<>(fieldMappings);
		_warnings = new ArrayList<>(warnings);
	}

	public String getEntityName() {
		return _entityName;
	}

	public List<FieldMapping> getFieldMappings() {
		return Collections.unmodifiableList(_fieldMappings);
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
				!fm.isSkip()) {

				count++;
			}
		}

		return count;
	}

	public void setObjectDefinitionId(long objectDefinitionId) {
		_objectDefinitionId = objectDefinitionId;
	}

	public void setRestContextPath(String restContextPath) {
		_restContextPath = restContextPath;
	}

	private final String _entityName;
	private final List<FieldMapping> _fieldMappings;
	private long _objectDefinitionId;
	private final String _objectDefinitionErc;
	private final String _objectDefinitionName;
	private String _restContextPath;
	private final String _table;
	private final List<String> _warnings;

}
