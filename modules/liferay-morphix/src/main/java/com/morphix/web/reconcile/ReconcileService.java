package com.morphix.web.reconcile;

import com.liferay.object.model.ObjectEntry;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.reconcile.ReconcileReport.EntityReconcileResult;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * OSGi service that reconciles SB table row counts with Object entry counts.
 */
@Component(immediate = true, service = ReconcileService.class)
public class ReconcileService {

	public static final int SAMPLE_ERC_LIMIT = 20;

	public ReconcileReport reconcile(
		MigrationPlan migrationPlan, long userId, long companyId) {

		List<EntityReconcileResult> results = new ArrayList<>();

		for (EntityMigrationPlan entityPlan : migrationPlan.getEntityPlans()) {
			results.add(_reconcileEntity(entityPlan, userId, companyId));
		}

		return new ReconcileReport(results);
	}

	private EntityReconcileResult _reconcileEntity(
		EntityMigrationPlan entityPlan, long userId, long companyId) {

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
			_log.warn("Unable to count rows in " + table, exception);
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
					objectDefinitionId,
				exception);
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
