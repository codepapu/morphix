package com.morphix.web.util;

import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.Validator;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

import java.nio.charset.StandardCharsets;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory ring buffer backed by JSONL under Liferay home.
 */
public final class MorphixAuditLog {

	public static final int MAX_ENTRIES = 200;

	public static void record(
		long userId, String action, String detail, boolean success) {

		_ensureLoaded();

		AuditEntry entry = new AuditEntry(
			Instant.now().toEpochMilli(), userId, action, detail, success);

		_ENTRIES.add(0, entry);

		while (_ENTRIES.size() > MAX_ENTRIES) {
			_ENTRIES.remove(_ENTRIES.size() - 1);
		}

		_appendPersistent(entry);

		if (_log.isInfoEnabled()) {
			_log.info(
				"Morphix [" + (success ? "OK" : "FAIL") + "] user=" + userId +
					" action=" + action + " detail=" + detail);
		}
	}

	public static List<AuditEntry> recent(int limit) {
		_ensureLoaded();

		int size = Math.min(Math.max(limit, 1), MAX_ENTRIES);

		List<AuditEntry> copy = new ArrayList<>(_ENTRIES);

		if (copy.size() > size) {
			return Collections.unmodifiableList(copy.subList(0, size));
		}

		return Collections.unmodifiableList(copy);
	}

	public static void clear() {
		_ensureLoaded();
		_ENTRIES.clear();

		File file = _auditFile();

		if ((file != null) && file.exists()) {
			file.delete();
		}
	}

	public static class AuditEntry {

		public AuditEntry(
			long timestamp, long userId, String action, String detail,
			boolean success) {

			_timestamp = timestamp;
			_userId = userId;
			_action = action;
			_detail = detail;
			_success = success;
		}

		public String getAction() {
			return _action;
		}

		public String getDetail() {
			return _detail;
		}

		public long getTimestamp() {
			return _timestamp;
		}

		public long getUserId() {
			return _userId;
		}

		public boolean isSuccess() {
			return _success;
		}

		private final String _action;
		private final String _detail;
		private final boolean _success;
		private final long _timestamp;
		private final long _userId;

	}

	private static void _appendPersistent(AuditEntry entry) {
		File file = _auditFile();

		if (file == null) {
			return;
		}

		try {
			File parent = file.getParentFile();

			if ((parent != null) && !parent.exists()) {
				parent.mkdirs();
			}

			JSONObject jsonObject = JSONFactoryUtil.createJSONObject();

			jsonObject.put("timestamp", entry.getTimestamp());
			jsonObject.put("userId", entry.getUserId());
			jsonObject.put("action", entry.getAction());
			jsonObject.put("detail", entry.getDetail());
			jsonObject.put("success", entry.isSuccess());

			try (BufferedWriter writer = new BufferedWriter(
					new OutputStreamWriter(
						new FileOutputStream(file, true),
						StandardCharsets.UTF_8))) {

				writer.write(jsonObject.toString());
				writer.newLine();
			}
		}
		catch (Exception exception) {
			_log.warn("Unable to persist Morphix audit entry", exception);
		}
	}

	private static File _auditFile() {
		String liferayHome = PropsUtil.get(PropsKeys.LIFERAY_HOME);

		if (Validator.isNull(liferayHome)) {
			return null;
		}

		return new File(liferayHome, "data/morphix/audit.jsonl");
	}

	private static synchronized void _ensureLoaded() {
		if (_loaded) {
			return;
		}

		File file = _auditFile();

		if ((file != null) && file.exists()) {
			try (BufferedReader reader = new BufferedReader(
					new InputStreamReader(
						new FileInputStream(file), StandardCharsets.UTF_8))) {

				String line;

				List<AuditEntry> loaded = new ArrayList<>();

				while ((line = reader.readLine()) != null) {
					if (Validator.isNull(line)) {
						continue;
					}

					JSONObject jsonObject = JSONFactoryUtil.createJSONObject(
						line);

					loaded.add(
						new AuditEntry(
							jsonObject.getLong("timestamp"),
							jsonObject.getLong("userId"),
							jsonObject.getString("action"),
							jsonObject.getString("detail"),
							jsonObject.getBoolean("success")));
				}

				Collections.reverse(loaded);

				for (AuditEntry entry : loaded) {
					_ENTRIES.add(entry);

					if (_ENTRIES.size() >= MAX_ENTRIES) {
						break;
					}
				}
			}
			catch (Exception exception) {
				_log.warn("Unable to load Morphix audit log", exception);
			}
		}

		_loaded = true;
	}

	private static final CopyOnWriteArrayList<AuditEntry> _ENTRIES =
		new CopyOnWriteArrayList<>();

	private static final Log _log = LogFactoryUtil.getLog(MorphixAuditLog.class);

	private static volatile boolean _loaded;

	private MorphixAuditLog() {
	}

}
