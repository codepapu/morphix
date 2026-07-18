package com.morphix.web.util;

import com.liferay.portal.kernel.util.Validator;

import java.net.URLEncoder;

import java.nio.charset.StandardCharsets;

/**
 * Builds Liferay API Explorer / OpenAPI links for published Object definitions
 * (same pattern as frontend-data-set getAPIExplorerURL).
 */
public final class MorphixObjectApiLinks {

	/**
	 * @param restContextPath e.g. {@code /c/tasks}
	 * @return e.g. {@code http://localhost:8080/o/c/tasks}
	 */
	public static String restBaseURL(String portalURL, String restContextPath) {
		if (Validator.isNull(portalURL) || Validator.isNull(restContextPath)) {
			return null;
		}

		return portalURL + "/o" + restContextPath;
	}

	/**
	 * @return e.g. {@code http://localhost:8080/o/c/tasks/openapi.json}
	 */
	public static String openApiURL(String portalURL, String restContextPath) {
		String base = restBaseURL(portalURL, restContextPath);

		if (base == null) {
			return null;
		}

		return base + "/openapi.json";
	}

	/**
	 * Opens Liferay API Explorer focused on this object's OpenAPI.
	 *
	 * @return e.g. {@code http://localhost:8080/o/api?endpoint=http://localhost:8080/o/c/tasks/openapi.json}
	 */
	public static String apiExplorerURL(
		String portalURL, String restContextPath) {

		String openApiURL = openApiURL(portalURL, restContextPath);

		if (openApiURL == null) {
			return null;
		}

		return portalURL + "/o/api?endpoint=" +
			URLEncoder.encode(openApiURL, StandardCharsets.UTF_8);
	}

	private MorphixObjectApiLinks() {
	}

}
