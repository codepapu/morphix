package com.morphix.web.portlet;

import com.morphix.web.constants.MorphixPortletKeys;
import com.morphix.web.util.AdminGuard;
import com.morphix.web.util.MorphixAuditLog;
import com.morphix.web.util.MorphixReadiness;
import com.morphix.web.util.MorphixSettings;

import com.liferay.portal.kernel.portlet.bridges.mvc.MVCPortlet;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.servlet.SessionMessages;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.ActionResponse;
import jakarta.portlet.Portlet;
import jakarta.portlet.PortletException;
import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import java.io.IOException;

import org.osgi.service.component.annotations.Component;

/**
 * Morphix — Service Builder → Liferay Objects migration workbench.
 */
@Component(
	immediate = true,
	property = {
		"com.liferay.portlet.add-default-resource=true",
		"com.liferay.portlet.css-class-wrapper=liferay-morphix-portlet",
		"com.liferay.portlet.display-category=category.hidden",
		"com.liferay.portlet.header-portlet-css=/css/main.css",
		"com.liferay.portlet.header-portlet-javascript=/js/main.js",
		"com.liferay.portlet.instanceable=false",
		"com.liferay.portlet.preferences-owned-by-group=true",
		"com.liferay.portlet.private-request-attributes=false",
		"com.liferay.portlet.private-session-attributes=false",
		"com.liferay.portlet.render-weight=50",
		"com.liferay.portlet.use-default-template=true",
		"jakarta.portlet.display-name=Morphix",
		"jakarta.portlet.init-param.template-path=/META-INF/resources/",
		"jakarta.portlet.init-param.view-template=/view.jsp",
		"jakarta.portlet.name=" + MorphixPortletKeys.MORPHIX,
		"jakarta.portlet.resource-bundle=content.Language",
		"jakarta.portlet.security-role-ref=administrator,power-user,user",
		"jakarta.portlet.version=4.0"
	},
	service = Portlet.class
)
public class MorphixPortlet extends MVCPortlet {

	@Override
	public void render(
			RenderRequest renderRequest, RenderResponse renderResponse)
		throws IOException, PortletException {

		try {
			AdminGuard.requireCompanyAdmin();
		}
		catch (PrincipalException principalException) {
			throw new PortletException(principalException);
		}

		renderRequest.setAttribute(
			"morphixReadiness", MorphixReadiness.snapshot());
		renderRequest.setAttribute(
			"morphixReadOnly", MorphixSettings.isReadOnly());
		renderRequest.setAttribute(
			"morphixAuditEntries", MorphixAuditLog.recent(50));

		super.render(renderRequest, renderResponse);
	}

	public void clearAudit(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		MorphixAuditLog.clear();

		MorphixAuditLog.record(
			AdminGuard.getUserId(), "audit.clear", "Cleared Morphix audit log",
			true);

		SessionMessages.add(actionRequest, "auditCleared");

		actionResponse.setRenderParameter("tabs1", "audit");
	}

}
