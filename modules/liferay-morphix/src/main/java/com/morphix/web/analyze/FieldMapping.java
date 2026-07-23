package com.morphix.web.analyze;

import java.io.Serializable;

/**
 * Per-column migration mapping. Mutable so the user can adjust skip/rename.
 */
public class FieldMapping implements Serializable {

	public String getBusinessType() {
		return _businessType;
	}

	public String getColumnName() {
		return _columnName;
	}

	public String getDbType() {
		return _dbType;
	}

	public long getListTypeDefinitionId() {
		return _listTypeDefinitionId;
	}

	public String getObjectFieldName() {
		return _objectFieldName;
	}

	public String getReason() {
		return _reason;
	}

	public String getRelatedEntity() {
		return _relatedEntity;
	}

	public String getSbType() {
		return _sbType;
	}

	public String getStatus() {
		return _status;
	}

	public boolean isPicklist() {
		return _picklist;
	}

	public boolean isPrimaryKey() {
		return _primaryKey;
	}

	public boolean isRelationship() {
		return _relationship;
	}

	public boolean isRequired() {
		return _required;
	}

	public boolean isSkip() {
		return _skip;
	}

	public boolean isSystem() {
		return _system;
	}

	public boolean isUnique() {
		return _unique;
	}

	/**
	 * Whether this column can become a custom Object field (scalar/picklist).
	 * PK, system, relationship, and BLOCKED columns never qualify — even if
	 * the Analyze skip checkbox was cleared.
	 */
	public boolean isObjectFieldCandidate() {
		if (_primaryKey || _system || _relationship) {
			return false;
		}

		if (TypeMappingEngine.STATUS_BLOCKED.equals(_status)) {
			return false;
		}

		return (_businessType != null) && !_businessType.isEmpty() &&
			(_dbType != null) && !_dbType.isEmpty() &&
			(_objectFieldName != null) && !_objectFieldName.isEmpty();
	}

	public void setListTypeDefinitionId(long listTypeDefinitionId) {
		_listTypeDefinitionId = listTypeDefinitionId;
	}

	public void setObjectFieldName(String objectFieldName) {
		_objectFieldName = objectFieldName;
	}

	public void setSkip(boolean skip) {
		_skip = skip;
	}

	public static Builder builder(String columnName) {
		return new Builder(columnName);
	}

	public static class Builder {

		public Builder(String columnName) {
			_fieldMapping = new FieldMapping();
			_fieldMapping._columnName = columnName;
			_fieldMapping._objectFieldName = columnName;
		}

		public Builder businessType(String businessType) {
			_fieldMapping._businessType = businessType;
			return this;
		}

		public Builder dbType(String dbType) {
			_fieldMapping._dbType = dbType;
			return this;
		}

		public Builder objectFieldName(String objectFieldName) {
			_fieldMapping._objectFieldName = objectFieldName;
			return this;
		}

		public Builder picklist(boolean picklist) {
			_fieldMapping._picklist = picklist;
			return this;
		}

		public Builder primaryKey(boolean primaryKey) {
			_fieldMapping._primaryKey = primaryKey;
			return this;
		}

		public Builder reason(String reason) {
			_fieldMapping._reason = reason;
			return this;
		}

		public Builder relatedEntity(String relatedEntity) {
			_fieldMapping._relatedEntity = relatedEntity;
			return this;
		}

		public Builder relationship(boolean relationship) {
			_fieldMapping._relationship = relationship;
			return this;
		}

		public Builder required(boolean required) {
			_fieldMapping._required = required;
			return this;
		}

		public Builder skip(boolean skip) {
			_fieldMapping._skip = skip;
			return this;
		}

		public Builder sbType(String sbType) {
			_fieldMapping._sbType = sbType;
			return this;
		}

		public Builder status(String status) {
			_fieldMapping._status = status;
			return this;
		}

		public Builder system(boolean system) {
			_fieldMapping._system = system;
			return this;
		}

		public Builder unique(boolean unique) {
			_fieldMapping._unique = unique;
			return this;
		}

		public FieldMapping build() {
			return _fieldMapping;
		}

		private final FieldMapping _fieldMapping;

	}

	private String _businessType;
	private String _columnName;
	private String _dbType;
	private long _listTypeDefinitionId;
	private String _objectFieldName;
	private boolean _picklist;
	private boolean _primaryKey;
	private String _reason;
	private String _relatedEntity;
	private boolean _relationship;
	private boolean _required;
	private String _sbType;
	private boolean _skip;
	private String _status = TypeMappingEngine.STATUS_SUPPORTED;
	private boolean _system;
	private boolean _unique;

}
