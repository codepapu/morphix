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
		public final String reason;
		public final String status;

		public TypeMapping(
			String status, String reason, String businessType, String dbType) {

			this.status = status;
			this.reason = reason;
			this.businessType = businessType;
			this.dbType = dbType;
		}

	}

	public static TypeMapping map(DiscoveredColumn column) {
		String relatedEntity = column.getRelatedEntity();
		String mappingTable = column.getMappingTable();

		if (_isNotBlank(relatedEntity) || _isNotBlank(mappingTable)) {
			return new TypeMapping(
				STATUS_PARTIAL,
				"Relationship column (entity=" + relatedEntity +
					") — skipped in v1.0; relationships are v1.1",
				null, null);
		}

		if (column.isLocalized()) {
			return new TypeMapping(
				STATUS_PARTIAL,
				"Localized field — mapped to Text; localizations not migrated in v1.0",
				ObjectFieldConstants.BUSINESS_TYPE_TEXT, "String");
		}

		String sbType = column.getType();

		if ((sbType == null) || sbType.isEmpty()) {
			return new TypeMapping(STATUS_BLOCKED, "Unknown/empty type", null, null);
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
					STATUS_PARTIAL,
					"Collection (relationship) — skipped in v1.0", null, null);
			default:
				return new TypeMapping(
					STATUS_BLOCKED, "Unsupported SB type: " + sbType, null, null);
		}
	}

	private static boolean _isNotBlank(String s) {
		return (s != null) && !s.isEmpty();
	}

	private TypeMappingEngine() {
	}

}
