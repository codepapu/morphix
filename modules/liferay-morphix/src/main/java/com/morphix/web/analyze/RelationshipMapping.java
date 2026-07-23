package com.morphix.web.analyze;

import com.liferay.object.constants.ObjectRelationshipConstants;

import java.io.Serializable;

/**
 * Detected Service Builder relationship to morph into an Object relationship.
 */
public class RelationshipMapping implements Serializable {

	public static final String CARDINALITY_MANY_TO_MANY = "manyToMany";

	public static final String CARDINALITY_ONE_TO_MANY = "oneToMany";

	public static final String CARDINALITY_ONE_TO_ONE = "oneToOne";

	public RelationshipMapping(
		String fromEntity, String toEntity, String columnName,
		String mappingTable, String cardinality, String deletionType,
		String relationshipName) {

		_fromEntity = fromEntity;
		_toEntity = toEntity;
		_columnName = columnName;
		_mappingTable = mappingTable;
		_cardinality = cardinality;
		_deletionType = deletionType;
		_relationshipName = relationshipName;
		_status = TypeMappingEngine.STATUS_SUPPORTED;
		_skip = false;
	}

	public String getCardinality() {
		return _cardinality;
	}

	public String getColumnName() {
		return _columnName;
	}

	public String getDeletionType() {
		return _deletionType;
	}

	public String getFromEntity() {
		return _fromEntity;
	}

	public String getMappingTable() {
		return _mappingTable;
	}

	public long getObjectRelationshipId() {
		return _objectRelationshipId;
	}

	public String getObjectFieldName() {
		return _objectFieldName;
	}

	public String getReason() {
		return _reason;
	}

	public String getRelationshipName() {
		return _relationshipName;
	}

	public String getStatus() {
		return _status;
	}

	public String getToEntity() {
		return _toEntity;
	}

	public String getObjectType() {
		if (CARDINALITY_MANY_TO_MANY.equals(_cardinality)) {
			return ObjectRelationshipConstants.TYPE_MANY_TO_MANY;
		}

		if (CARDINALITY_ONE_TO_ONE.equals(_cardinality)) {
			return ObjectRelationshipConstants.TYPE_ONE_TO_ONE;
		}

		return ObjectRelationshipConstants.TYPE_ONE_TO_MANY;
	}

	public boolean isManyToMany() {
		return CARDINALITY_MANY_TO_MANY.equals(_cardinality);
	}

	public boolean isSkip() {
		return _skip;
	}

	public void setDeletionType(String deletionType) {
		_deletionType = deletionType;
	}

	public void setObjectFieldName(String objectFieldName) {
		_objectFieldName = objectFieldName;
	}

	public void setObjectRelationshipId(long objectRelationshipId) {
		_objectRelationshipId = objectRelationshipId;
	}

	public void setReason(String reason) {
		_reason = reason;
	}

	public void setSkip(boolean skip) {
		_skip = skip;
	}

	public void setStatus(String status) {
		_status = status;
	}

	private final String _cardinality;
	private final String _columnName;
	private String _deletionType;
	private final String _fromEntity;
	private final String _mappingTable;
	private String _objectFieldName;
	private long _objectRelationshipId;
	private String _reason;
	private final String _relationshipName;
	private boolean _skip;
	private String _status;
	private final String _toEntity;

}
