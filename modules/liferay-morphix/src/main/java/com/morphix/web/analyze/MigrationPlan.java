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
		List<EntityMigrationPlan> entityPlans,
		List<RelationshipMapping> relationshipMappings) {

		_namespace = namespace;
		_packagePath = packagePath;
		_entityPlans = new ArrayList<>(entityPlans);
		_relationshipMappings = new ArrayList<>(relationshipMappings);
		_createdAt = Instant.now();
		_defaultDeletionType =
			com.liferay.object.constants.ObjectRelationshipConstants.
				DELETION_TYPE_PREVENT;
		_scaffoldLayouts = true;
		_enableObjectToSbSync = false;
		_runHeadlessSmoke = true;
		_notifyOnJobComplete = true;
		_syncWebhookUrl = "";
	}

	public Instant getCreatedAt() {
		return _createdAt;
	}

	public String getDefaultDeletionType() {
		return _defaultDeletionType;
	}

	public List<EntityMigrationPlan> getEntityPlans() {
		return Collections.unmodifiableList(_entityPlans);
	}

	public List<EntityMigrationPlan> getMutableEntityPlans() {
		return _entityPlans;
	}

	public List<RelationshipMapping> getMutableRelationshipMappings() {
		return _relationshipMappings;
	}

	public String getNamespace() {
		return _namespace;
	}

	public String getPackagePath() {
		return _packagePath;
	}

	public List<RelationshipMapping> getRelationshipMappings() {
		return Collections.unmodifiableList(_relationshipMappings);
	}

	public String getSyncWebhookUrl() {
		return _syncWebhookUrl;
	}

	public boolean isEnableObjectToSbSync() {
		return _enableObjectToSbSync;
	}

	public boolean isNotifyOnJobComplete() {
		return _notifyOnJobComplete;
	}

	public boolean isRunHeadlessSmoke() {
		return _runHeadlessSmoke;
	}

	public boolean isScaffoldLayouts() {
		return _scaffoldLayouts;
	}

	public void setDefaultDeletionType(String defaultDeletionType) {
		_defaultDeletionType = defaultDeletionType;
	}

	public void setEnableObjectToSbSync(boolean enableObjectToSbSync) {
		_enableObjectToSbSync = enableObjectToSbSync;
	}

	public void setNotifyOnJobComplete(boolean notifyOnJobComplete) {
		_notifyOnJobComplete = notifyOnJobComplete;
	}

	public void setRunHeadlessSmoke(boolean runHeadlessSmoke) {
		_runHeadlessSmoke = runHeadlessSmoke;
	}

	public void setScaffoldLayouts(boolean scaffoldLayouts) {
		_scaffoldLayouts = scaffoldLayouts;
	}

	public void setSyncWebhookUrl(String syncWebhookUrl) {
		_syncWebhookUrl = (syncWebhookUrl != null) ? syncWebhookUrl : "";
	}

	public EntityMigrationPlan findEntityPlan(String entityName) {
		for (EntityMigrationPlan entityPlan : _entityPlans) {
			if (entityPlan.getEntityName().equals(entityName)) {
				return entityPlan;
			}
		}

		return null;
	}

	private final Instant _createdAt;
	private String _defaultDeletionType;
	private boolean _enableObjectToSbSync;
	private final List<EntityMigrationPlan> _entityPlans;
	private final String _namespace;
	private boolean _notifyOnJobComplete;
	private final String _packagePath;
	private final List<RelationshipMapping> _relationshipMappings;
	private boolean _runHeadlessSmoke;
	private boolean _scaffoldLayouts;
	private String _syncWebhookUrl;

}
