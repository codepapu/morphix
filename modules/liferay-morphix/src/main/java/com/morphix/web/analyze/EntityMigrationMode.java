package com.morphix.web.analyze;

/**
 * Per-entity hybrid classifier (Morphix v1.2).
 */
public enum EntityMigrationMode {

	KEEP("keep", "Keep in Service Builder — Morphix will not create or migrate"),
	MIGRATE("migrate", "Migrate to Liferay Objects (create + copy data)"),
	INTEGRATE(
		"integrate",
		"Integrate as system Object — download SystemObjectDefinitionManager stub"),
	DEFER("defer", "Defer — skip this entity for now");

	public static EntityMigrationMode fromKey(String key) {
		if ((key == null) || key.isEmpty()) {
			return MIGRATE;
		}

		for (EntityMigrationMode mode : values()) {
			if (mode._key.equalsIgnoreCase(key)) {
				return mode;
			}
		}

		return MIGRATE;
	}

	public String getDescription() {
		return _description;
	}

	public String getKey() {
		return _key;
	}

	public boolean isCreateObjects() {
		return this == MIGRATE;
	}

	public boolean isMigrateData() {
		return this == MIGRATE;
	}

	public boolean isStubOnly() {
		return this == INTEGRATE;
	}

	private EntityMigrationMode(String key, String description) {
		_key = key;
		_description = description;
	}

	private final String _description;
	private final String _key;

}
