package com.morphix.web.display.context;

import com.liferay.frontend.taglib.clay.servlet.taglib.util.NavigationItem;
import com.liferay.frontend.taglib.clay.servlet.taglib.util.NavigationItemList;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.util.ParamUtil;

import com.morphix.web.util.MorphixWizard;

import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * Morphix Control Panel tab navigation with wizard gating.
 */
public class MorphixDisplayContext {

	public MorphixDisplayContext(
		HttpServletRequest httpServletRequest, RenderRequest renderRequest,
		RenderResponse renderResponse, MorphixWizard wizard) {

		_httpServletRequest = httpServletRequest;
		_renderRequest = renderRequest;
		_renderResponse = renderResponse;
		_wizard = wizard;
	}

	public List<NavigationItem> getNavigationItems() {
		String tabs1 = getTabs1();

		return new NavigationItemList() {
			{
				for (String tab : MorphixWizard.WORKFLOW_TABS) {
					boolean enabled = _wizard.isTabEnabled(tab);
					String reasonKey = _wizard.lockReasonKey(tab);

					add(
						navigationItem -> {
							navigationItem.setActive(tab.equals(tabs1));
							navigationItem.setLabel(
								LanguageUtil.get(_httpServletRequest, tab));
							navigationItem.put("disabled", !enabled);

							if (enabled) {
								navigationItem.setHref(
									_renderResponse.createRenderURL(), "tabs1",
									tab);
								navigationItem.put("title", "");
							}
							else {
								navigationItem.setHref("#");
								navigationItem.put(
									"title",
									(reasonKey == null) ?
										"" :
										LanguageUtil.get(
											_httpServletRequest, reasonKey));
							}
						});
				}
			}
		};
	}

	public String getTabs1() {
		Object resolved = _httpServletRequest.getAttribute("morphixTabs1");

		if (resolved instanceof String) {
			return (String)resolved;
		}

		String requested = ParamUtil.getString(_renderRequest, "tabs1");

		return _wizard.resolveTab(requested);
	}

	public MorphixWizard getWizard() {
		return _wizard;
	}

	private final HttpServletRequest _httpServletRequest;
	private final RenderRequest _renderRequest;
	private final RenderResponse _renderResponse;
	private final MorphixWizard _wizard;

}
