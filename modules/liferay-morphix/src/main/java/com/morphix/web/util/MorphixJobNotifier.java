package com.morphix.web.util;

import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.UserNotificationDeliveryConstants;
import com.liferay.portal.kernel.service.UserNotificationEventLocalServiceUtil;

import com.morphix.web.constants.MorphixPortletKeys;
import com.morphix.web.execute.MorphixJob;

/**
 * Morphix v1.2: best-effort user notification when an execute job (create /
 * migrate / createAndMigrate) finishes.
 *
 * <p>Uses {@link UserNotificationEventLocalServiceUtil} with delivery type
 * {@link UserNotificationDeliveryConstants#TYPE_WEBSITE} so the
 * notification shows up in the Liferay notification bell. Every failure is
 * caught here and logged — a notification problem must never fail the
 * underlying Morphix job.</p>
 */
public final class MorphixJobNotifier {

	public static void notifyJobFinished(long userId, MorphixJob job) {
		if ((job == null) || (userId <= 0)) {
			return;
		}

		if (!MorphixSettings.isNotifyOnJobComplete()) {
			return;
		}

		try {
			JSONObject payload = JSONFactoryUtil.createJSONObject();

			payload.put("jobId", job.getJobId());
			payload.put("namespace", job.getNamespace());
			payload.put("action", job.getAction());
			payload.put("status", job.getStatus().name());
			payload.put("completed", job.getCompletedCount());
			payload.put("failed", job.getFailedCount());

			UserNotificationEventLocalServiceUtil.sendUserNotificationEvents(
				userId, MorphixPortletKeys.MORPHIX,
				UserNotificationDeliveryConstants.TYPE_WEBSITE, payload);

			MorphixAuditLog.record(
				userId, "notify-job-finished", "job=" + job.getJobId(),
				true);
		}
		catch (Throwable throwable) {
			_log.warn(
				"Unable to send Morphix job notification for job " +
					job.getJobId(),
				throwable);

			MorphixAuditLog.record(
				userId, "notify-job-finished",
				"job=" + job.getJobId() + ": " + throwable.getMessage(),
				false);
		}
	}

	private static final Log _log = LogFactoryUtil.getLog(
		MorphixJobNotifier.class);

	private MorphixJobNotifier() {
	}

}
