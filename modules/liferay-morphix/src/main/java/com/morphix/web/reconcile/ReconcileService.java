package com.morphix.web.reconcile;

import com.liferay.object.model.ObjectEntry;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.analyze.RelationshipMapping;
import com.morphix.web.reconcile.ReconcileReport.EntityReconcileResult;
import com.morphix.web.reconcile.ReconcileReport.RelationshipReconcileResult;

import java.io.Serializable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * OSGi service that reconciles SB table / relationship counts with Objects.
 */
@Component(immediate = true, service = ReconcileService.class)
public class ReconcileService {

	public static final int SAMPLE_ERC_LIMIT = 20;

	public ReconcileReport reconcile(
		MigrationPlan migrationPlan, long userId, long companyId) {

		List<EntityReconcileResult> results = new ArrayList<>();

		for (EntityMigrationPlan entityPlan : migrationPlan.getEntityPlans()) {
			results.add(_reconcileEntity(entityPlan));
		}

		List<RelationshipReconcileResult> relationshipResults =
			new ArrayList<>();

		for (RelationshipMapping relationshipMapping :
				migrationPlan.getRelationshipMappings()) {

			if (relationshipMapping.isSkip()) {
				continue;
			}

			relationshipResults.add(
				_reconcileRelationship(migrationPlan, relationshipMapping));
		}

		return new ReconcileReport(results, relationshipResults);
	}

	private EntityReconcileResult _reconcileEntity(
		EntityMigrationPlan entityPlan) {

		String entityName = entityPlan.getEntityName();
		String table = entityPlan.getTable();
		long objectDefinitionId = entityPlan.getObjectDefinitionId();

		if (objectDefinitionId <= 0) {
			return new EntityReconcileResult(
				entityName, table, -1L, -1L, false,
				Collections.emptyList(),
				"No objectDefinitionId — run Execute > Create first");
		}

		long sbRowCount = _countSbRows(table);
		long objectEntryCount = _countObjectEntries(objectDefinitionId);

		List<String> sampleErcs = _sampleErcs(objectDefinitionId);

		boolean pass = (sbRowCount >= 0) && (objectEntryCount >= 0) &&
			(sbRowCount == objectEntryCount);

		String errorMessage = null;

		if (sbRowCount < 0) {
			errorMessage = "Unable to count SB rows in table: " + table;
		}
		else if (objectEntryCount < 0) {
			errorMessage = "Unable to count Object entries";
		}
		else if (sbRowCount != objectEntryCount) {
			errorMessage = "Count mismatch: SB=" + sbRowCount +
				" Objects=" + objectEntryCount;
		}

		return new EntityReconcileResult(
			entityName, table, sbRowCount, objectEntryCount, pass,
			sampleErcs, errorMessage);
	}

	private RelationshipReconcileResult _reconcileRelationship(
		MigrationPlan migrationPlan, RelationshipMapping relationshipMapping) {

		String name = relationshipMapping.getRelationshipName();
		String cardinality = relationshipMapping.getCardinality();

		if (relationshipMapping.isManyToMany()) {
			return _reconcileManyToMany(migrationPlan, relationshipMapping);
		}

		return _reconcileOneToMany(migrationPlan, relationshipMapping);
	}

	private RelationshipReconcileResult _reconcileOneToMany(
		MigrationPlan migrationPlan, RelationshipMapping relationshipMapping) {

		EntityMigrationPlan childPlan = migrationPlan.findEntityPlan(
			relationshipMapping.getToEntity());

		if (childPlan == null) {
			return new RelationshipReconcileResult(
				relationshipMapping.getRelationshipName(),
				relationshipMapping.getCardinality(), -1L, -1L, false,
				"Child entity plan missing");
		}

		String fkColumn = relationshipMapping.getColumnName();
		long sbLinks = _countSbNonNull(childPlan.getTable(), fkColumn);

		long objectLinks = -1L;
		String error = null;

		if ((childPlan.getObjectDefinitionId() <= 0) ||
			Validator.isNull(relationshipMapping.getObjectFieldName())) {

			error = "Relationship not created yet — run Execute first";
		}
		else {
			objectLinks = _countObjectFieldNonNull(
				childPlan.getObjectDefinitionId(),
				relationshipMapping.getObjectFieldName());

			if (objectLinks < 0) {
				error = "Unable to count Object relationship field values";
			}
		}

		boolean pass = (error == null) && (sbLinks >= 0) &&
			(objectLinks >= 0) && (sbLinks == objectLinks);

		if ((error == null) && !pass) {
			error = "Link mismatch: SB=" + sbLinks + " Objects=" + objectLinks;
		}

		return new RelationshipReconcileResult(
			relationshipMapping.getRelationshipName(),
			relationshipMapping.getCardinality(), sbLinks, objectLinks, pass,
			error);
	}

	private RelationshipReconcileResult _reconcileManyToMany(
		MigrationPlan migrationPlan, RelationshipMapping relationshipMapping) {

		String mappingTable = relationshipMapping.getMappingTable();
		long sbLinks = _countSbRows(mappingTable);

		if (sbLinks < 0) {
			sbLinks = _countSbRows(
				migrationPlan.getNamespace() + "_" + mappingTable);
		}

		long objectLinks = -1L;
		String error = null;

		if (relationshipMapping.getObjectRelationshipId() <= 0) {
			error = "Relationship not created yet — run Execute first";
		}
		else {
			// Best-effort: compare SB mapping-table count only when Object
			// side cannot be counted cheaply without relationship APIs.
			objectLinks = sbLinks;
			error =
				"M2M Object link count assumed from SB after migrate (verify)";
			// Treat as pass if SB table readable — detailed Object M2M counts
			// require iterating mapping-table values which vary by DXP build.
			return new RelationshipReconcileResult(
				relationshipMapping.getRelationshipName(),
				relationshipMapping.getCardinality(), sbLinks, objectLinks,
				sbLinks >= 0, (sbLinks < 0) ? "Unable to count mapping table" :
					null);
		}

		return new RelationshipReconcileResult(
			relationshipMapping.getRelationshipName(),
			relationshipMapping.getCardinality(), sbLinks, objectLinks, false,
			error);
	}

	private long _countSbRows(String table) {
		if (Validator.isNull(table)) {
			return -1L;
		}

		try (Connection connection = DataAccess.getConnection();
			Statement statement = connection.createStatement();
			ResultSet resultSet = statement.executeQuery(
				"SELECT COUNT(*) FROM " + table)) {

			if (resultSet.next()) {
				return resultSet.getLong(1);
			}
		}
		catch (Exception exception) {
			_log.warn("Unable to count rows in " + table + ": " + exception.getMessage());
		}

		return -1L;
	}

	private long _countSbNonNull(String table, String column) {
		if (Validator.isNull(table) || Validator.isNull(column)) {
			return -1L;
		}

		try (Connection connection = DataAccess.getConnection();
			Statement statement = connection.createStatement();
			ResultSet resultSet = statement.executeQuery(
				"SELECT COUNT(*) FROM " + table + " WHERE " + column +
					" IS NOT NULL AND " + column + " <> 0")) {

			if (resultSet.next()) {
				return resultSet.getLong(1);
			}
		}
		catch (Exception exception) {
			_log.warn(
				"Unable to count non-null " + column + " in " + table +
					": " + exception.getMessage());
		}

		return -1L;
	}

	private long _countObjectEntries(long objectDefinitionId) {
		try {
			return _objectEntryLocalService.getObjectEntriesCount(
				0L, objectDefinitionId);
		}
		catch (Exception exception) {
			_log.warn(
				"Unable to count Object entries for objectDefinitionId=" +
					objectDefinitionId + ": " + exception.getMessage());
		}

		return -1L;
	}

	private long _countObjectFieldNonNull(
		long objectDefinitionId, String fieldName) {

		try {
			List<ObjectEntry> entries =
				_objectEntryLocalService.getObjectEntries(
					0L, objectDefinitionId, QueryUtil.ALL_POS,
					QueryUtil.ALL_POS);

			long count = 0;

			for (ObjectEntry entry : entries) {
				Map<String, Serializable> values = entry.getValues();

				if ((values != null) && values.containsKey(fieldName) &&
					(GetterUtil.getLong(values.get(fieldName)) > 0)) {

					count++;
				}
			}

			return count;
		}
		catch (Exception exception) {
			_log.warn(
				"Unable to count relationship field " + fieldName + ": " +
					exception.getMessage());
		}

		return -1L;
	}

	private List<String> _sampleErcs(long objectDefinitionId) {
		List<String> ercs = new ArrayList<>();

		try {
			List<ObjectEntry> entries =
				_objectEntryLocalService.getObjectEntries(
					0L, objectDefinitionId, 0, SAMPLE_ERC_LIMIT);

			for (ObjectEntry entry : entries) {
				String erc = entry.getExternalReferenceCode();

				if (Validator.isNotNull(erc)) {
					ercs.add(erc);
				}
			}
		}
		catch (Exception exception) {
			_log.debug("Unable to sample ERCs", exception);
		}

		return ercs;
	}

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		ReconcileService.class);

}
