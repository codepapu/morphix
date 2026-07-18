package com.morphix.web.analyze;

import java.io.Serializable;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Top-level serializable migration plan stored in the portlet session.
 */
public class MigrationPlan implements Serializable {

	public MigrationPlan(
		String namespace, String packagePath,
		List<EntityMigrationPlan> entityPlans) {

		_namespace = namespace;
		_packagePath = packagePath;
		_entityPlans = new ArrayList<>(entityPlans);
		_createdAt = Instant.now();
	}

	public Instant getCreatedAt() {
		return _createdAt;
	}

	public List<EntityMigrationPlan> getEntityPlans() {
		return Collections.unmodifiableList(_entityPlans);
	}

	public List<EntityMigrationPlan> getMutableEntityPlans() {
		return _entityPlans;
	}

	public String getNamespace() {
		return _namespace;
	}

	public String getPackagePath() {
		return _packagePath;
	}

	private final Instant _createdAt;
	private final List<EntityMigrationPlan> _entityPlans;
	private final String _namespace;
	private final String _packagePath;

}
