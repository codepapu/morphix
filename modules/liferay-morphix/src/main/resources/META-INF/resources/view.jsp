<%--
/**
 * Morphix — Clay sheet + Bootstrap nav-tabs
 */
--%>

<%@ include file="/init.jsp" %>

<%
MorphixDisplayContext morphixDisplayContext = new MorphixDisplayContext(
	request, renderRequest, renderResponse);

String tabs1 = morphixDisplayContext.getTabs1();
boolean morphixReadOnly = GetterUtil.getBoolean(
	request.getAttribute("morphixReadOnly"));
%>

<div class="liferay-morphix-portlet">
	<div class="container-fluid container-fluid-max-xl">
		<div class="sheet sheet-lg morphix-sheet">
			<div class="sheet-header">
				<h2 class="sheet-title">
					<liferay-ui:message key="morphix" />
				</h2>

				<div class="sheet-text">
					<liferay-ui:message key="morphix-description" />
				</div>
			</div>

			<ul class="nav nav-tabs morphix-tabs" role="tablist">

				<%
				for (NavigationItem navigationItem :
						morphixDisplayContext.getNavigationItems()) {

					boolean active = GetterUtil.getBoolean(
						navigationItem.get("active"));
					String href = GetterUtil.getString(
						navigationItem.get("href"));
					String label = GetterUtil.getString(
						navigationItem.get("label"));
				%>

					<li class="nav-item" role="presentation">
						<a
							aria-selected="<%= active %>"
							class="nav-link <%= active ? "active" : StringPool.BLANK %>"
							href="<%= HtmlUtil.escapeAttribute(href) %>"
							role="tab"
						>
							<%= HtmlUtil.escape(label) %>
						</a>
					</li>

				<%
				}
				%>

			</ul>

			<div class="tab-content morphix-tab-content">
				<div class="tab-pane fade show active" role="tabpanel">
					<%
					if (morphixReadOnly) {
					%>
						<clay:stripe
							displayType="warning"
							message='<%= LanguageUtil.get(request, "read-only-on") %>'
						/>
					<%
					}
					%>

					<liferay-ui:success key="auditCleared" message="audit-cleared" />

					<%
					if ("discover".equals(tabs1)) {
					%>
						<%@ include file="/discover.jspf" %>
					<%
					}
					else if ("analyze".equals(tabs1)) {
					%>
						<%@ include file="/analyze.jspf" %>
					<%
					}
					else if ("execute".equals(tabs1)) {
					%>
						<%@ include file="/execute.jspf" %>
					<%
					}
					else if ("reconcile".equals(tabs1)) {
					%>
						<%@ include file="/reconcile.jspf" %>
					<%
					}
					else if ("audit".equals(tabs1)) {
					%>
						<%@ include file="/audit.jspf" %>
					<%
					}
					else if ("settings".equals(tabs1)) {
					%>
						<%@ include file="/settings.jspf" %>
					<%
					}
					else {
					%>
						<%@ include file="/overview.jspf" %>
					<%
					}
					%>
				</div>
			</div>
		</div>
	</div>
</div>
