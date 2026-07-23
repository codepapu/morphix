package com.morphix.web.analyze;

import com.liferay.object.constants.ObjectFieldConstants;

import com.morphix.web.discover.ServiceXmlDiscovery.DiscoveredColumn;

/**
 * Maps Service Builder column types to Liferay Object field business/db types.
 */
public final class TypeMappingEngine {

	public static final String STATUS_BLOCKED = "BLOCKED";

	public static final String STATUS_PARTIAL = "PARTIAL";

	public static final String STATUS_SUPPORTED = "SUPPORTED";

	public static class TypeMapping {

		public final String businessType;
		public final String dbType;
		public final boolean picklist;
		public final boolean relationship;
		public final String reason;
		public final String status;

		public TypeMapping(
			String status, String reason, String businessType, String dbType) {

			this(status, reason, businessType, dbType, false, false);
		}

		public TypeMapping(
			String status, String reason, String businessType, String dbType,
			boolean relationship, boolean picklist) {

			this.status = status;
			this.reason = reason;
			this.businessType = businessType;
			this.dbType = dbType;
			this.relationship = relationship;
			this.picklist = picklist;
		}

	}

	public static TypeMapping map(DiscoveredColumn column) {
		String relatedEntity = column.getRelatedEntity();
		String mappingTable = column.getMappingTable();

		if (_isNotBlank(relatedEntity) || _isNotBlank(mappingTable)) {
			String cardinality = _isNotBlank(mappingTable) ?
				"manyToMany" : "oneToMany";

			return new TypeMapping(
				STATUS_SUPPORTED,
				"Relationship (" + cardinality + ") → Object relationship v1.1",
				ObjectFieldConstants.BUSINESS_TYPE_RELATIONSHIP, null, true,
				false);
		}

		if (column.isLocalized()) {
			return new TypeMapping(
				STATUS_PARTIAL,
				"Localized field — mapped to Text; localizations not migrated",
				ObjectFieldConstants.BUSINESS_TYPE_TEXT, "String");
		}

		String sbType = column.getType();

		if ((sbType == null) || sbType.isEmpty()) {
			return new TypeMapping(
				STATUS_BLOCKED, "Unknown/empty type", null, null);
		}

		if (_isPicklistCandidate(column)) {
			return new TypeMapping(
				STATUS_SUPPORTED,
				"Status/enum column → Picklist (ListTypeDefinition)",
				ObjectFieldConstants.BUSINESS_TYPE_PICKLIST,
				ObjectFieldConstants.DB_TYPE_STRING, false, true);
		}

		switch (sbType) {
			case "String":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_TEXT, "String");
			case "boolean":
			case "Boolean":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_BOOLEAN, "Boolean");
			case "int":
			case "Integer":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_INTEGER, "Integer");
			case "long":
			case "Long":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_LONG_INTEGER, "Long");
			case "double":
			case "Double":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_DECIMAL, "Double");
			case "Date":
				return new TypeMapping(
					STATUS_SUPPORTED, null,
					ObjectFieldConstants.BUSINESS_TYPE_DATE, "Date");
			case "Blob":
				return new TypeMapping(
					STATUS_BLOCKED, "Blob not supported by Liferay Objects",
					null, null);
			case "Collection":
				return new TypeMapping(
					STATUS_SUPPORTED,
					"Collection relationship — handled as Object relationship",
					ObjectFieldConstants.BUSINESS_TYPE_RELATIONSHIP, null, true,
					false);
			default:
				return new TypeMapping(
					STATUS_BLOCKED, "Unsupported SB type: " + sbType, null,
					null);
		}
	}

	private static boolean _isPicklistCandidate(DiscoveredColumn column) {
		if (column.isPrimary()) {
			return false;
		}

		String name = column.getName();
		String type = column.getType();

		if ((name == null) || (type == null)) {
			return false;
		}

		if (!"int".equals(type) && !"Integer".equals(type) &&
			!"String".equals(type)) {

			return false;
		}

		String lower = name.toLowerCase();

		return lower.equals("status") || lower.endsWith("status") ||
			lower.endsWith("type") || lower.endsWith("state") ||
			lower.equals("priority") || lower.equals("category");
	}

	private static boolean _isNotBlank(String s) {
		return (s != null) && !s.isEmpty();
	}

	private TypeMappingEngine() {
	}

}
