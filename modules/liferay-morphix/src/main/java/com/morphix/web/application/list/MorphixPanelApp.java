package com.morphix.web.application.list;

import com.morphix.web.constants.MorphixPortletKeys;

import com.liferay.application.list.BasePanelApp;
import com.liferay.application.list.PanelApp;
import com.liferay.application.list.constants.PanelCategoryKeys;
import com.liferay.portal.kernel.model.Portlet;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Control Panel → Objects → Morphix
 */
@Component(
	immediate = true,
	property = {
		"panel.app.order:Integer=250",
		"panel.category.key=" + PanelCategoryKeys.CONTROL_PANEL_OBJECT
	},
	service = PanelApp.class
)
public class MorphixPanelApp extends BasePanelApp {

	@Override
	public Portlet getPortlet() {
		return _portlet;
	}

	@Override
	public String getPortletId() {
		return MorphixPortletKeys.MORPHIX;
	}

	@Reference(
		target = "(jakarta.portlet.name=" + MorphixPortletKeys.MORPHIX + ")"
	)
	private Portlet _portlet;

}
