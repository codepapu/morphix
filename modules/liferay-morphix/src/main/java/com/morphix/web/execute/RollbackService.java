package com.morphix.web.execute;

import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.util.MorphixAuditLog;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Morphix v2.0: undoes a completed execute job by deleting every Object
 * entry Morphix created (tracked as {@link MorphixJob.MigratedEntry}).
 *
 * <p><strong>Rollback never touches Service Builder tables</strong> — it
 * only deletes rows on the Liferay Objects side, using each migrated
 * entry's external reference code. Object definitions themselves are left
 * in place (only their entries are removed) so the customer can re-run
 * migrate afterwards.</p>
 *
 * <p>Honest limitation: {@link MorphixJob.MigratedEntry} does not track
 * {@code groupId}, so rollback can only resolve entries on
 * <strong>company-scoped</strong> Object definitions (the common case for
 * Morphix migrations). Site/depot-scoped entries are reported as failed
 * with a message pointing at manual cleanup via the Objects admin UI.</p>
 */
@Component(immediate = true, service = RollbackService.class)
public class RollbackService {

	/**
	 * @param jobId a job id previously returned by {@code MorphixJobStore}
	 * @param userId the user performing the rollback (for the audit log)
	 */
	public RollbackReport rollback(String jobId, long userId)
		throws Exception {

		MorphixJob job = MorphixJobStore.get(jobId);

		if (job == null) {
			throw new IllegalArgumentException(
				"Unknown Morphix job: " + jobId);
		}

		RollbackReport report = new RollbackReport(jobId);

		for (MorphixJob.MigratedEntry entry : job.getMigratedEntries()) {
			try {
				_rollbackEntry(entry, report);
			}
			catch (Exception exception) {
				_log.warn(
					"Unable to roll back " + entry.getEntityName() + " erc=" +
						entry.getErc(),
					exception);

				report.addFailed(
					entry.getEntityName(), entry.getErc(),
					exception.getMessage());
			}
		}

		MorphixAuditLog.record(
			userId, "rollback.run",
			"jobId=" + jobId + " deleted=" + report.getDeletedCount() +
				" skipped=" + report.getSkipped().size() + " failed=" +
					report.getFailed().size(),
			report.isAllSucceeded());

		return report;
	}

	private void _rollbackEntry(
			MorphixJob.MigratedEntry entry, RollbackReport report)
		throws Exception {

		String entityName = entry.getEntityName();
		String erc = entry.getErc();
		long objectDefinitionId = entry.getObjectDefinitionId();

		if ((objectDefinitionId <= 0) || Validator.isNull(erc)) {
			report.addFailed(
				entityName, erc,
				"Missing objectDefinitionId or external reference code");

			return;
		}

		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.fetchObjectDefinition(
				objectDefinitionId);

		if (objectDefinition == null) {
			report.addSkipped(
				entityName, erc,
				"Object definition " + objectDefinitionId +
					" no longer exists");

			return;
		}

		String scope = objectDefinition.getScope();

		if (ObjectDefinitionConstants.SCOPE_SITE.equals(scope) ||
			ObjectDefinitionConstants.SCOPE_DEPOT.equals(scope)) {

			report.addFailed(
				entityName, erc,
				"Site/depot-scoped rollback is not supported in Morphix " +
					"v2.0 (groupId is not tracked per entry) — delete " +
						"manually via Objects admin");

			return;
		}

		// Company-scoped entries were always created with groupId=0 —
		// see ObjectMigrationService#_migrateEntityData.
		ObjectEntry objectEntry = _objectEntryLocalService.fetchObjectEntry(
			erc, 0L, objectDefinitionId);

		if (objectEntry == null) {
			report.addSkipped(
				entityName, erc, "Already deleted or not found");

			return;
		}

		_objectEntryLocalService.deleteObjectEntry(objectEntry);

		report.addDeleted(entityName, erc);
	}

	@Reference
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		RollbackService.class);

}
