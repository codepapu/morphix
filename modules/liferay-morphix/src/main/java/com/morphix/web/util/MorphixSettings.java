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

	public static final String PROP_READ_ONLY = "morphix.read.only";

	public static int getBatchSize() {
		String value = PropsUtil.get(PROP_BATCH_SIZE);

		if (Validator.isNull(value)) {
			value = System.getProperty(PROP_BATCH_SIZE);
		}

		int batchSize = GetterUtil.getInteger(value, DEFAULT_BATCH_SIZE);

		return (batchSize > 0) ? batchSize : DEFAULT_BATCH_SIZE;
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
