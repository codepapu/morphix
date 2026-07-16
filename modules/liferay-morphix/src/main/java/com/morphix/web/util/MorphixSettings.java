package com.morphix.web.util;

import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.Validator;

/**
 * Morphix runtime settings from portal properties.
 */
public final class MorphixSettings {

	public static final String PROP_READ_ONLY = "morphix.read.only";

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
