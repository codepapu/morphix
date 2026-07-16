package com.morphix.web.portlet;

import com.morphix.web.constants.MorphixPortletKeys;

import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Portlet;
import com.liferay.portal.kernel.portlet.BaseControlPanelEntry;
import com.liferay.portal.kernel.portlet.ControlPanelEntry;
import com.liferay.portal.kernel.security.permission.PermissionChecker;

import org.osgi.service.component.annotations.Component;

@Component(
	immediate = true,
	property = "jakarta.portlet.name=" + MorphixPortletKeys.MORPHIX,
	service = ControlPanelEntry.class
)
public class MorphixControlPanelEntry extends BaseControlPanelEntry {

	@Override
	protected boolean hasPermissionImplicitlyGranted(
			PermissionChecker permissionChecker, Group group, Portlet portlet)
		throws Exception {

		if (permissionChecker.isCompanyAdmin() ||
			permissionChecker.isOmniadmin()) {

			return true;
		}

		return super.hasPermissionImplicitlyGranted(
			permissionChecker, group, portlet);
	}

}
