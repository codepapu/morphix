package com.morphix.web.sync;

/**
 * Conflict policy for bidirectional Object ↔ Service Builder sync (v1.2).
 */
public enum ConflictPolicy {

	OBJECT_WINS("objectWins", "Object entry overwrites Service Builder"),
	SB_WINS("sbWins", "Service Builder overwrites Object entry"),
	LAST_WRITE_WINS(
		"lastWriteWins", "Newer modifiedDate / timestamp wins"),
	FAIL("fail", "Do not write — quarantine and audit");

	public static ConflictPolicy fromKey(String key) {
		if ((key == null) || key.isEmpty()) {
			return OBJECT_WINS;
		}

		for (ConflictPolicy policy : values()) {
			if (policy._key.equalsIgnoreCase(key)) {
				return policy;
			}
		}

		return OBJECT_WINS;
	}

	public String getDescription() {
		return _description;
	}

	public String getKey() {
		return _key;
	}

	private ConflictPolicy(String key, String description) {
		_key = key;
		_description = description;
	}

	private final String _description;
	private final String _key;

}
