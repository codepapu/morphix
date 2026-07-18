package com.morphix.web.discover;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.ServiceComponent;
import com.liferay.portal.kernel.service.ServiceComponentLocalServiceUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Discovers deployed Service Builder namespaces via ServiceComponentLocalService.
 */
public final class NamespaceDiscovery {

	/**
	 * Liferay namespaces that should not be migrated.
	 */
	private static final String _LIFERAY_PREFIX = "com.liferay.";

	public static class NamespaceInfo {

		public NamespaceInfo(
			String buildNamespace, long buildNumber, boolean blocked,
			String blockReason) {

			_buildNamespace = buildNamespace;
			_buildNumber = buildNumber;
			_blocked = blocked;
			_blockReason = blockReason;
		}

		public String getBlockReason() {
			return _blockReason;
		}

		public String getBuildNamespace() {
			return _buildNamespace;
		}

		public long getBuildNumber() {
			return _buildNumber;
		}

		public boolean isBlocked() {
			return _blocked;
		}

		private final boolean _blocked;
		private final String _blockReason;
		private final String _buildNamespace;
		private final long _buildNumber;

	}

	/**
	 * Returns all deployed Service Builder namespaces. Blocks com.liferay.* ones.
	 */
	public static List<NamespaceInfo> listNamespaces() {
		List<NamespaceInfo> namespaces = new ArrayList<>();

		try {
			List<ServiceComponent> serviceComponents =
				ServiceComponentLocalServiceUtil.getServiceComponents(
					0, ServiceComponentLocalServiceUtil.getServiceComponentsCount());

			for (ServiceComponent serviceComponent : serviceComponents) {
				String buildNamespace = serviceComponent.getBuildNamespace();
				long buildNumber = serviceComponent.getBuildNumber();

				boolean blocked = _isLiferayInternal(buildNamespace);
				String blockReason = blocked
					? "com.liferay.* modules are blocked from migration" : null;

				namespaces.add(
					new NamespaceInfo(
						buildNamespace, buildNumber, blocked, blockReason));
			}
		}
		catch (Exception exception) {
			_log.warn("Unable to list Service Builder namespaces", exception);
		}

		Collections.sort(
			namespaces,
			(a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
				a.getBuildNamespace(), b.getBuildNamespace()));

		return namespaces;
	}

	private static boolean _isLiferayInternal(String buildNamespace) {
		if (buildNamespace == null) {
			return false;
		}

		String lower = buildNamespace.toLowerCase();

		return lower.startsWith(_LIFERAY_PREFIX) ||
			lower.startsWith("com_liferay_") ||
			lower.startsWith("liferay");
	}

	private NamespaceDiscovery() {
	}

	private static final Log _log = LogFactoryUtil.getLog(
		NamespaceDiscovery.class);

}
