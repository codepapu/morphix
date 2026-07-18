package com.morphix.web.util;

import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.ReleaseInfo;

import com.morphix.web.execute.MorphixJobStore;
import com.morphix.web.execute.MorphixObjectServices;

import java.sql.Connection;
import java.sql.DatabaseMetaData;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Overview readiness snapshot for Morphix.
 */
public final class MorphixReadiness {

	public static Map<String, String> snapshot() {
		Map<String, String> info = new LinkedHashMap<>();

		info.put("liferay.release", ReleaseInfo.getReleaseInfo());
		info.put("liferay.home", PropsUtil.get(PropsKeys.LIFERAY_HOME));
		info.put("java.version", System.getProperty("java.version"));
		info.put(
			"morphix.read.only",
			String.valueOf(MorphixSettings.isReadOnly()));
		info.put(
			"morphix.batch.size",
			String.valueOf(MorphixSettings.getBatchSize()));

		try (Connection connection = DataAccess.getConnection()) {
			DatabaseMetaData metaData = connection.getMetaData();

			info.put("db.product", metaData.getDatabaseProductName());
			info.put("db.version", metaData.getDatabaseProductVersion());
			info.put("db.url", metaData.getURL());
			info.put("db.status", "ok");
		}
		catch (Exception exception) {
			info.put("db.status", "error");
			info.put("db.error", exception.getMessage());
		}

		info.put(
			"objects.api",
			MorphixObjectServices.isObjectsAvailable() ? "available" : "unavailable");

		int openJobs = MorphixJobStore.getOpen().size();

		info.put("open.jobs", String.valueOf(openJobs));

		return info;
	}

	private MorphixReadiness() {
	}

}
