package com.morphix.web.display.context;

import com.liferay.frontend.taglib.clay.servlet.taglib.util.NavigationItem;
import com.liferay.frontend.taglib.clay.servlet.taglib.util.NavigationItemList;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.util.ParamUtil;

import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * Morphix Control Panel tab navigation.
 */
public class MorphixDisplayContext {

	public MorphixDisplayContext(
		HttpServletRequest httpServletRequest, RenderRequest renderRequest,
		RenderResponse renderResponse) {

		_httpServletRequest = httpServletRequest;
		_renderRequest = renderRequest;
		_renderResponse = renderResponse;
	}

	public List<NavigationItem> getNavigationItems() {
		String tabs1 = getTabs1();

		return new NavigationItemList() {
			{
				for (String tab : _TABS) {
					add(
						navigationItem -> {
							navigationItem.setActive(tab.equals(tabs1));
							navigationItem.setHref(
								_renderResponse.createRenderURL(), "tabs1",
								tab);
							navigationItem.setLabel(
								LanguageUtil.get(_httpServletRequest, tab));
						});
				}
			}
		};
	}

	public String getTabs1() {
		return ParamUtil.getString(_renderRequest, "tabs1", "overview");
	}

	private static final String[] _TABS = {
		"overview", "discover", "analyze", "execute", "reconcile", "audit",
		"settings"
	};

	private final HttpServletRequest _httpServletRequest;
	private final RenderRequest _renderRequest;
	private final RenderResponse _renderResponse;

}
