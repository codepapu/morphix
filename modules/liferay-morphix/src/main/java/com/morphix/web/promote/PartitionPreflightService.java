package com.morphix.web.promote;

import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.promote.PartitionPreflightReport.CheckResult;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Morphix v2.0: honest pre-flight for promoting a plan to another
 * environment (staging, prod) — checks JDBC connectivity, that every
 * MIGRATE entity's table exists and has a {@code companyId} column, and
 * warns when a site-scoped entity's table has no {@code groupId} column.
 *
 * <p>Best-effort only: JDBC metadata behaves differently across databases
 * (case sensitivity, catalog vs. schema), so a table/column not found here
 * is reported as WARN rather than FAIL unless connectivity itself fails.</p>
 */
public final class PartitionPreflightService {

	public static PartitionPreflightReport run(MigrationPlan plan) {
		List<CheckResult> checks = new ArrayList<>();

		Connection connection = null;

		try {
			connection = DataAccess.getConnection();

			DatabaseMetaData metaData = connection.getMetaData();

			checks.add(
				new CheckResult(
					null, "jdbc.connectivity", PartitionPreflightReport.STATUS_PASS,
					"Connected to " + metaData.getURL() + " (" +
						metaData.getDatabaseProductName() + " " +
							metaData.getDatabaseProductVersion() + ")"));
		}
		catch (Exception exception) {
			_log.warn("Partition pre-flight: JDBC connectivity failed", exception);

			checks.add(
				new CheckResult(
					null, "jdbc.connectivity", PartitionPreflightReport.STATUS_FAIL,
					"Unable to connect: " + exception.getMessage()));

			_closeQuietly(connection);

			return new PartitionPreflightReport(plan.getNamespace(), checks);
		}

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			if (entityPlan.getMode() != EntityMigrationMode.MIGRATE) {
				continue;
			}

			_checkTable(connection, entityPlan, checks);
		}

		_closeQuietly(connection);

		return new PartitionPreflightReport(plan.getNamespace(), checks);
	}

	private static void _checkTable(
		Connection connection, EntityMigrationPlan entityPlan,
		List<CheckResult> checks) {

		String table = entityPlan.getTable();
		String entityName = entityPlan.getEntityName();

		Set<String> columns = _fetchColumns(connection, table);

		if (columns == null) {
			checks.add(
				new CheckResult(
					entityName, "table.exists", PartitionPreflightReport.STATUS_WARN,
					"Could not verify table \"" + table +
						"\" via JDBC metadata on the target environment " +
							"— confirm manually before promoting"));

			return;
		}

		checks.add(
			new CheckResult(
				entityName, "table.exists", PartitionPreflightReport.STATUS_PASS,
				"Table \"" + table + "\" found (" + columns.size() +
					" columns)"));

		if (columns.contains("companyid")) {
			checks.add(
				new CheckResult(
					entityName, "table.companyId",
					PartitionPreflightReport.STATUS_PASS,
					"companyId column present"));
		}
		else {
			checks.add(
				new CheckResult(
					entityName, "table.companyId",
					PartitionPreflightReport.STATUS_WARN,
					"No companyId column found on \"" + table +
						"\" — confirm this entity is safe to migrate " +
							"company-wide"));
		}

		if (entityPlan.isSiteScoped() && !columns.contains("groupid")) {
			checks.add(
				new CheckResult(
					entityName, "table.groupId",
					PartitionPreflightReport.STATUS_WARN,
					"Entity is scoped to site/depot but table \"" + table +
						"\" has no groupId column — site scope may not " +
							"resolve correctly during migrate"));
		}
	}

	/**
	 * Returns lower-cased column names for {@code table}, or {@code null}
	 * if the table could not be found under any of the common case
	 * variations JDBC drivers expose it as.
	 */
	private static Set<String> _fetchColumns(
		Connection connection, String table) {

		if ((connection == null) || (table == null) || table.isEmpty()) {
			return null;
		}

		for (String candidate :
				new String[] {table, table.toUpperCase(), table.toLowerCase()}) {

			try (ResultSet resultSet = connection.getMetaData().getColumns(
					null, null, candidate, null)) {

				Set<String> columns = new LinkedHashSet<>();

				while (resultSet.next()) {
					columns.add(
						resultSet.getString("COLUMN_NAME").toLowerCase());
				}

				if (!columns.isEmpty()) {
					return columns;
				}
			}
			catch (Exception exception) {
				_log.debug(
					"Unable to read columns for table " + candidate,
					exception);
			}
		}

		return null;
	}

	private static void _closeQuietly(Connection connection) {
		if (connection == null) {
			return;
		}

		try {
			DataAccess.cleanUp(connection);
		}
		catch (Exception exception) {
			_log.debug("Unable to close JDBC connection", exception);
		}
	}

	private static final Log _log = LogFactoryUtil.getLog(
		PartitionPreflightService.class);

	private PartitionPreflightService() {
	}

}
