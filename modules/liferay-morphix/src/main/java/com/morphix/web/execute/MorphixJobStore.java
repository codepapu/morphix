package com.morphix.web.execute;

import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.Validator;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;

import java.nio.charset.StandardCharsets;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Job store — in-memory with JSON persistence under Liferay home so refresh
 * keeps state. Orphaned RUNNING/PENDING jobs after restart are marked FAILED.
 */
public final class MorphixJobStore {

	/**
	 * Morphix v2.0: retains job history (not just the latest job) so
	 * {@link RollbackService} can undo any of the last {@code MAX_JOBS}
	 * execute jobs, not only the most recent one.
	 */
	public static final int MAX_JOBS = 20;

	public static void add(MorphixJob job) {
		_ensureLoaded();

		_JOBS.add(0, job);

		while (_JOBS.size() > MAX_JOBS) {
			_JOBS.remove(_JOBS.size() - 1);
		}

		persist();
	}

	public static MorphixJob create(String action, String namespace) {
		MorphixJob job = new MorphixJob(action, namespace);

		add(job);

		return job;
	}

	public static List<MorphixJob> getAll() {
		_ensureLoaded();

		return Collections.unmodifiableList(new ArrayList<>(_JOBS));
	}

	/**
	 * Jobs to show on Execute: open jobs first, otherwise the single current
	 * job (session last job or latest stored).
	 */
	public static List<MorphixJob> getCurrentJobs(String preferredJobId) {
		_ensureLoaded();

		List<MorphixJob> open = getOpen();

		if (!open.isEmpty()) {
			return open;
		}

		MorphixJob preferred = get(preferredJobId);

		if (preferred != null) {
			return Collections.singletonList(preferred);
		}

		if (!_JOBS.isEmpty()) {
			return Collections.singletonList(_JOBS.get(0));
		}

		return Collections.emptyList();
	}

	public static MorphixJob get(String jobId) {
		_ensureLoaded();

		if (jobId == null) {
			return null;
		}

		for (MorphixJob job : _JOBS) {
			if (jobId.equals(job.getJobId())) {
				return job;
			}
		}

		return null;
	}

	public static List<MorphixJob> getOpen() {
		_ensureLoaded();

		List<MorphixJob> open = new ArrayList<>();

		for (MorphixJob job : _JOBS) {
			if (!job.isTerminal()) {
				open.add(job);
			}
		}

		return Collections.unmodifiableList(open);
	}

	public static boolean hasOpenJobs() {
		return !getOpen().isEmpty();
	}

	public static synchronized void persist() {
		if (!_loaded) {
			return;
		}

		File file = _jobsFile();

		if (file == null) {
			return;
		}

		try {
			File parent = file.getParentFile();

			if ((parent != null) && !parent.exists()) {
				parent.mkdirs();
			}

			JSONArray array = JSONFactoryUtil.createJSONArray();

			for (MorphixJob job : _JOBS) {
				array.put(_toJSON(job));
			}

			try (Writer writer = new OutputStreamWriter(
					new FileOutputStream(file), StandardCharsets.UTF_8)) {

				writer.write(array.toString());
			}
		}
		catch (Exception exception) {
			_log.warn("Unable to persist Morphix jobs", exception);
		}
	}

	public static JSONObject toStatusJSON() {
		_ensureLoaded();

		JSONObject root = JSONFactoryUtil.createJSONObject();
		JSONArray jobs = JSONFactoryUtil.createJSONArray();

		boolean hasOpen = false;

		for (MorphixJob job : _JOBS) {
			JSONObject item = JSONFactoryUtil.createJSONObject();

			item.put("jobId", job.getJobId());
			item.put("action", job.getAction());
			item.put("namespace", job.getNamespace());
			item.put("status", job.getStatus().name());
			item.put("completed", job.getCompletedCount());
			item.put("failed", job.getFailedCount());
			item.put("quarantine", job.getQuarantine().size());
			item.put("migrated", job.getMigratedEntries().size());
			item.put("pending", job.getPendingCount());
			item.put("errorMessage", _safeString(job.getErrorMessage()));
			item.put(
				"startedAt",
				(job.getStartedAt() != null) ?
					job.getStartedAt().toEpochMilli() : 0);
			item.put(
				"finishedAt",
				(job.getFinishedAt() != null) ?
					job.getFinishedAt().toEpochMilli() : 0);
			item.put("terminal", job.isTerminal());

			if (!job.isTerminal()) {
				hasOpen = true;
			}

			jobs.put(item);
		}

		root.put("hasOpenJobs", hasOpen);
		root.put("jobs", jobs);

		return root;
	}

	private static String _safeString(String value) {
		return (value == null) ? "" : value;
	}

	private static synchronized void _ensureLoaded() {
		if (_loaded) {
			return;
		}

		_loaded = true;

		File file = _jobsFile();

		if ((file == null) || !file.exists()) {
			return;
		}

		try (Reader reader = new InputStreamReader(
				new FileInputStream(file), StandardCharsets.UTF_8)) {

			StringBuilder sb = new StringBuilder();
			char[] buffer = new char[4096];
			int read;

			while ((read = reader.read(buffer)) >= 0) {
				sb.append(buffer, 0, read);
			}

			String content = sb.toString().trim();

			if (Validator.isNull(content)) {
				return;
			}

			JSONArray array = JSONFactoryUtil.createJSONArray(content);

			List<MorphixJob> loaded = new ArrayList<>();

			for (int i = 0; i < array.length(); i++) {
				JSONObject json = array.getJSONObject(i);

				if (json == null) {
					continue;
				}

				MorphixJob job = _fromJSON(json);

				if (job == null) {
					continue;
				}

				if (!job.isTerminal()) {
					job.markFailed("Interrupted — server or module restarted");
				}

				loaded.add(job);
			}

			_JOBS.clear();
			_JOBS.addAll(loaded);

			while (_JOBS.size() > MAX_JOBS) {
				_JOBS.remove(_JOBS.size() - 1);
			}

			persist();
		}
		catch (Exception exception) {
			_log.warn("Unable to load Morphix jobs", exception);
		}
	}

	private static MorphixJob _fromJSON(JSONObject json) {
		try {
			String jobId = json.getString("jobId");
			String action = json.getString("action");
			String namespace = json.getString("namespace");

			MorphixJob job = new MorphixJob(jobId, action, namespace);

			job.setCompletedCount(json.getInt("completed"));
			job.setFailedCount(json.getInt("failed"));
			job.setPendingCount(json.getInt("pending"));

			long createdAt = json.getLong("createdAt");

			if (createdAt > 0) {
				job.setCreatedAt(Instant.ofEpochMilli(createdAt));
			}

			long startedAt = json.getLong("startedAt");

			if (startedAt > 0) {
				job.setStartedAt(Instant.ofEpochMilli(startedAt));
			}

			long finishedAt = json.getLong("finishedAt");

			if (finishedAt > 0) {
				job.setFinishedAt(Instant.ofEpochMilli(finishedAt));
			}

			String status = json.getString("status");

			if ("COMPLETED".equals(status)) {
				job.restoreTerminal(MorphixJob.Status.COMPLETED, null);
			}
			else if ("FAILED".equals(status)) {
				job.restoreTerminal(
					MorphixJob.Status.FAILED, json.getString("errorMessage"));
			}
			else if ("RUNNING".equals(status) || "PENDING".equals(status)) {
				job.restoreTerminal(
					MorphixJob.Status.RUNNING, null);
			}

			JSONArray migratedEntries = json.getJSONArray("migratedEntries");

			if (migratedEntries != null) {
				for (int i = 0; i < migratedEntries.length(); i++) {
					JSONObject entryJson = migratedEntries.getJSONObject(i);

					if (entryJson == null) {
						continue;
					}

					long entryTimestamp = entryJson.getLong("timestamp");

					job.restoreMigratedEntry(
						entryJson.getString("entityName"),
						entryJson.getString("erc"),
						entryJson.getLong("objectDefinitionId"),
						(entryTimestamp > 0) ?
							Instant.ofEpochMilli(entryTimestamp) :
								Instant.now());
				}
			}

			return job;
		}
		catch (Exception exception) {
			_log.debug("Skip corrupt Morphix job JSON", exception);

			return null;
		}
	}

	private static JSONObject _toJSON(MorphixJob job) {
		JSONObject json = JSONFactoryUtil.createJSONObject();

		json.put("jobId", job.getJobId());
		json.put("action", job.getAction());
		json.put("namespace", job.getNamespace());
		json.put("status", job.getStatus().name());
		json.put("completed", job.getCompletedCount());
		json.put("failed", job.getFailedCount());
		json.put("pending", job.getPendingCount());
		json.put("errorMessage", _safeString(job.getErrorMessage()));
		json.put(
			"createdAt",
			(job.getCreatedAt() != null) ?
				job.getCreatedAt().toEpochMilli() : 0);
		json.put(
			"startedAt",
			(job.getStartedAt() != null) ?
				job.getStartedAt().toEpochMilli() : 0);
		json.put(
			"finishedAt",
			(job.getFinishedAt() != null) ?
				job.getFinishedAt().toEpochMilli() : 0);

		JSONArray migratedEntries = JSONFactoryUtil.createJSONArray();

		for (MorphixJob.MigratedEntry entry : job.getMigratedEntries()) {
			JSONObject entryJson = JSONFactoryUtil.createJSONObject();

			entryJson.put("entityName", _safeString(entry.getEntityName()));
			entryJson.put("erc", _safeString(entry.getErc()));
			entryJson.put("objectDefinitionId", entry.getObjectDefinitionId());
			entryJson.put(
				"timestamp",
				(entry.getTimestamp() != null) ?
					entry.getTimestamp().toEpochMilli() : 0);

			migratedEntries.put(entryJson);
		}

		json.put("migratedEntries", migratedEntries);

		return json;
	}

	private static File _jobsFile() {
		String liferayHome = PropsUtil.get(PropsKeys.LIFERAY_HOME);

		if (Validator.isNull(liferayHome)) {
			return null;
		}

		return new File(liferayHome, "data/morphix/jobs.json");
	}

	private static final CopyOnWriteArrayList<MorphixJob> _JOBS =
		new CopyOnWriteArrayList<>();

	private static final Log _log = LogFactoryUtil.getLog(MorphixJobStore.class);

	private static volatile boolean _loaded;

	private MorphixJobStore() {
	}

}
