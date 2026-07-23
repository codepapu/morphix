package com.morphix.web.execute;

import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Morphix v1.2: post-create/migrate headless smoke test.
 *
 * <p>For every MIGRATE entity with a live Object definition, calls {@link
 * ObjectEntryLocalService#getObjectEntriesCount(long, long)} as a cheap
 * readiness check that the Object's persistence layer — and, by extension,
 * its headless REST endpoint under {@code /o/c/...} — is reachable. The
 * result is recorded on {@link EntityMigrationPlan#getSmokeResult()} and
 * surfaced in the Morphix runbook; failures are quarantined on the job
 * rather than aborting it.</p>
 */
@Component(immediate = true, service = HeadlessSmokeTestService.class)
public class HeadlessSmokeTestService {

	public void runSmokeTests(MigrationPlan plan, MorphixJob job) {
		if (plan == null) {
			return;
		}

		for (EntityMigrationPlan entityPlan : plan.getMutableEntityPlans()) {
			if (entityPlan.getMode() != EntityMigrationMode.MIGRATE) {
				continue;
			}

			long objectDefinitionId = entityPlan.getObjectDefinitionId();

			if (objectDefinitionId <= 0) {
				continue;
			}

			_runSmokeTest(entityPlan, objectDefinitionId, job);
		}
	}

	private void _runSmokeTest(
		EntityMigrationPlan entityPlan, long objectDefinitionId,
		MorphixJob job) {

		String entityName = entityPlan.getEntityName();

		try {
			int count = _objectEntryLocalService.getObjectEntriesCount(
				0, objectDefinitionId);

			entityPlan.setSmokeResult("PASS count=" + count);

			_log.info(
				"Morphix smoke test PASS for " + entityName + " (count=" +
					count + ")");
		}
		catch (Exception exception) {
			String message = exception.getMessage();

			entityPlan.setSmokeResult("FAIL: " + message);

			if (job != null) {
				job.addQuarantineEntry(entityName, "smoke", message);
			}

			_log.warn(
				"Morphix smoke test FAIL for " + entityName + ": " +
					message,
				exception);
		}
	}

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		HeadlessSmokeTestService.class);

}
