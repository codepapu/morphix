package com.morphix.web.util;

import com.morphix.web.analyze.DryRunReport;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.discover.ServiceXmlDiscovery;
import com.morphix.web.execute.MorphixJob;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Guided Morphix workflow: unlock tabs only after the prior step is done.
 */
public final class MorphixWizard {

	public static final String TAB_ANALYZE = "analyze";

	public static final String TAB_AUDIT = "audit";

	public static final String TAB_DISCOVER = "discover";

	public static final String TAB_EXECUTE = "execute";

	public static final String TAB_OVERVIEW = "overview";

	public static final String TAB_RECONCILE = "reconcile";

	public static final String TAB_SETTINGS = "settings";

	public static final String[] WORKFLOW_TABS = {
		TAB_OVERVIEW, TAB_DISCOVER, TAB_ANALYZE, TAB_EXECUTE, TAB_RECONCILE,
		TAB_AUDIT, TAB_SETTINGS
	};

	public static MorphixWizard of(
		ServiceXmlDiscovery discovery, MigrationPlan plan,
		DryRunReport dryRunReport, MorphixJob lastJob) {

		return new MorphixWizard(discovery, plan, dryRunReport, lastJob);
	}

	public boolean hasDiscovery() {
		return _discovery != null;
	}

	public boolean hasPlan() {
		return _plan != null;
	}

	public boolean hasDryRun() {
		return _dryRunReport != null;
	}

	public boolean hasCompletedJob() {
		return (_lastJob != null) &&
			(_lastJob.getStatus() == MorphixJob.Status.COMPLETED);
	}

	public boolean isTabEnabled(String tab) {
		if (TAB_OVERVIEW.equals(tab) || TAB_DISCOVER.equals(tab) ||
			TAB_AUDIT.equals(tab) || TAB_SETTINGS.equals(tab)) {

			return true;
		}

		if (TAB_ANALYZE.equals(tab)) {
			return hasDiscovery();
		}

		if (TAB_EXECUTE.equals(tab)) {
			return hasDryRun();
		}

		if (TAB_RECONCILE.equals(tab)) {
			return hasCompletedJob();
		}

		return false;
	}

	public String lockReasonKey(String tab) {
		if (isTabEnabled(tab)) {
			return null;
		}

		if (TAB_ANALYZE.equals(tab)) {
			return "wizard-lock-analyze";
		}

		if (TAB_EXECUTE.equals(tab)) {
			return "wizard-lock-execute";
		}

		if (TAB_RECONCILE.equals(tab)) {
			return "wizard-lock-reconcile";
		}

		return "wizard-lock-generic";
	}

	/**
	 * If the requested tab is locked, fall back to the furthest unlocked
	 * workflow tab. Missing tabs1 (e.g. after a bare reload) lands on the
	 * active workflow step instead of Overview.
	 */
	public String resolveTab(String requestedTab) {
		if ((requestedTab == null) || requestedTab.isEmpty()) {
			return getDefaultWorkflowTab();
		}

		if (isTabEnabled(requestedTab)) {
			return requestedTab;
		}

		return getDefaultWorkflowTab();
	}

	/**
	 * Furthest unlocked primary step for the current session progress.
	 */
	public String getDefaultWorkflowTab() {
		if (hasCompletedJob() || hasDryRun()) {
			return TAB_EXECUTE;
		}

		if (hasDiscovery()) {
			return TAB_ANALYZE;
		}

		return TAB_OVERVIEW;
	}

	public Set<String> getEnabledTabs() {
		Set<String> enabled = new LinkedHashSet<>();

		for (String tab : WORKFLOW_TABS) {
			if (isTabEnabled(tab)) {
				enabled.add(tab);
			}
		}

		return Collections.unmodifiableSet(enabled);
	}

	public static boolean isKnownTab(String tab) {
		return Arrays.asList(WORKFLOW_TABS).contains(tab);
	}

	private MorphixWizard(
		ServiceXmlDiscovery discovery, MigrationPlan plan,
		DryRunReport dryRunReport, MorphixJob lastJob) {

		_discovery = discovery;
		_plan = plan;
		_dryRunReport = dryRunReport;
		_lastJob = lastJob;
	}

	private final ServiceXmlDiscovery _discovery;
	private final DryRunReport _dryRunReport;
	private final MorphixJob _lastJob;
	private final MigrationPlan _plan;

}
