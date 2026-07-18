package com.morphix.web.util;

import com.liferay.portal.kernel.util.Validator;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import java.nio.charset.StandardCharsets;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in Morphix service.xml sample templates (low / medium / high).
 */
public final class ServiceXmlTemplates {

	public static final String LEVEL_LOW = "low";

	public static final String LEVEL_MEDIUM = "medium";

	public static final String LEVEL_HIGH = "high";

	public static List<String> getLevels() {
		return Collections.unmodifiableList(
			Arrays.asList(LEVEL_LOW, LEVEL_MEDIUM, LEVEL_HIGH));
	}

	public static boolean isValidLevel(String level) {
		return Validator.isNotNull(level) &&
			getLevels().contains(level.toLowerCase());
	}

	public static String getFileName(String level) {
		return "morphix-service-" + level.toLowerCase() + ".xml";
	}

	public static String getResourcePath(String level) {
		return "/templates/service-xml/service-" + level.toLowerCase() +
			".xml";
	}

	public static Map<String, String> getMetadata(String level) {
		Map<String, String> map = new LinkedHashMap<>();

		String normalized = level.toLowerCase();

		if (LEVEL_LOW.equals(normalized)) {
			map.put("entities", "1 (Task)");
			map.put("relationships", "None");
			map.put("focus", "Single company-scoped entity");
		}
		else if (LEVEL_MEDIUM.equals(normalized)) {
			map.put("entities", "2 (Department, Employee)");
			map.put("relationships", "1-N (Department → Employee)");
			map.put("focus", "Parent/child FK migration");
		}
		else if (LEVEL_HIGH.equals(normalized)) {
			map.put(
				"entities", "4 (Project, TaskItem, Tag, AuditNote)");
			map.put(
				"relationships", "1-N + N-N mapping table; localized fields");
			map.put("focus", "Site scope, localization, M2M stress test");
		}

		return map;
	}

	public static byte[] readBytes(String level) throws Exception {
		if (!isValidLevel(level)) {
			throw new IllegalArgumentException("Unknown template level: " + level);
		}

		String path = getResourcePath(level);

		try (InputStream inputStream =
				ServiceXmlTemplates.class.getResourceAsStream(path)) {

			if (inputStream == null) {
				throw new IllegalStateException(
					"Missing classpath resource: " + path);
			}

			ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

			byte[] buffer = new byte[4096];
			int length;

			while ((length = inputStream.read(buffer)) != -1) {
				outputStream.write(buffer, 0, length);
			}

			return outputStream.toByteArray();
		}
	}

	public static String readString(String level) throws Exception {
		return new String(readBytes(level), StandardCharsets.UTF_8);
	}

	private ServiceXmlTemplates() {
	}

}
