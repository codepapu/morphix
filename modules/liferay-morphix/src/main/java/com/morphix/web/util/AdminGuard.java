package com.morphix.web.util;

import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;

/**
 * Shared admin gate for all Morphix actions.
 */
public final class AdminGuard {

	public static void requireCompanyAdmin() throws PrincipalException {
		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		if ((permissionChecker == null) ||
			(!permissionChecker.isOmniadmin() &&
			 !permissionChecker.isCompanyAdmin())) {

			throw new PrincipalException(
				"Company administrator or omniadmin role is required");
		}
	}

	public static long getUserId() {
		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		if (permissionChecker == null) {
			return 0;
		}

		return permissionChecker.getUserId();
	}

	private AdminGuard() {
	}

}
