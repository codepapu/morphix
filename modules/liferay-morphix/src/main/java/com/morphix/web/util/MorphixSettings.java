package com.morphix.web.util;

import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.Validator;

/**
 * Morphix runtime settings from portal properties.
 */
public final class MorphixSettings {

	public static final String CONFIRM_TOKEN = "I_UNDERSTAND";

	public static final int DEFAULT_BATCH_SIZE = 100;

	public static final String PROP_BATCH_SIZE = "morphix.batch.size";

	public static final String PROP_NOTIFY_ON_JOB = "morphix.notify.on.job";

	public static final String PROP_READ_ONLY = "morphix.read.only";

	public static final String PROP_SYNC_WEBHOOK_URL =
		"morphix.sync.webhook.url";

	public static int getBatchSize() {
		String value = PropsUtil.get(PROP_BATCH_SIZE);

		if (Validator.isNull(value)) {
			value = System.getProperty(PROP_BATCH_SIZE);
		}

		int batchSize = GetterUtil.getInteger(value, DEFAULT_BATCH_SIZE);

		return (batchSize > 0) ? batchSize : DEFAULT_BATCH_SIZE;
	}

	/**
	 * Portal-property default for {@link
	 * com.morphix.web.analyze.MigrationPlan#getSyncWebhookUrl()} (Morphix
	 * v1.2), used to pre-fill new plans. Blank unless configured.
	 */
	public static String getDefaultSyncWebhookUrl() {
		String value = PropsUtil.get(PROP_SYNC_WEBHOOK_URL);

		if (Validator.isNull(value)) {
			value = System.getProperty(PROP_SYNC_WEBHOOK_URL);
		}

		return GetterUtil.getString(value);
	}

	/**
	 * Portal-property default for whether {@link
	 * com.morphix.web.util.MorphixJobNotifier} sends a user notification
	 * when a Morphix execute job finishes (Morphix v1.2). Defaults to true.
	 */
	public static boolean isNotifyOnJobComplete() {
		String value = PropsUtil.get(PROP_NOTIFY_ON_JOB);

		if (Validator.isNull(value)) {
			value = System.getProperty(PROP_NOTIFY_ON_JOB);
		}

		return GetterUtil.getBoolean(value, true);
	}

	public static boolean isReadOnly() {
		String value = PropsUtil.get(PROP_READ_ONLY);

		if (Validator.isNull(value)) {
			value = System.getProperty(PROP_READ_ONLY);
		}

		return GetterUtil.getBoolean(value);
	}

	private MorphixSettings() {
	}

}
