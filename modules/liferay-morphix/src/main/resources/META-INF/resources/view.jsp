<%--
/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */
--%>

<%@ include file="/init.jsp" %>

<%
MorphixWizard morphixWizard =
	(MorphixWizard)request.getAttribute("morphixWizard");

if (morphixWizard == null) {
	morphixWizard = MorphixWizard.of(null, null, null, null);
}

MorphixDisplayContext morphixDisplayContext = new MorphixDisplayContext(
	request, renderRequest, renderResponse, morphixWizard);

String tabs1 = morphixDisplayContext.getTabs1();

boolean morphixReadOnly = GetterUtil.getBoolean(
	request.getAttribute("morphixReadOnly"));
boolean objectsApiAvailable = GetterUtil.getBoolean(
	request.getAttribute("objectsApiAvailable"));
int morphixBatchSize = GetterUtil.getInteger(
	request.getAttribute("morphixBatchSize"),
	MorphixSettings.DEFAULT_BATCH_SIZE);

MigrationPlan migrationPlan =
	(MigrationPlan)request.getAttribute("migrationPlan");
List<MorphixJob> morphixJobs =
	(List<MorphixJob>)request.getAttribute("morphixJobs");

if (morphixJobs == null) {
	morphixJobs = Collections.emptyList();
}
%>

<div class="container-fluid container-fluid-max-xl py-3 morphix-app">
	<div class="d-flex align-items-center justify-content-between mb-3">
		<div>
			<h1 class="h3 font-weight-bold text-dark mb-1">
				<liferay-ui:message key="morphix" />
			</h1>
			<p class="text-secondary small mb-0">
				<liferay-ui:message key="morphix-description" />
			</p>
		</div>
	</div>

	<%
	if (morphixReadOnly) {
	%>
		<clay:stripe
			class="mb-4"
			displayType="warning"
			message='<%= LanguageUtil.get(request, "read-only-on") %>'
		/>
	<%
	}
	%>

	<nav class="navbar navbar-collapse-absolute navbar-expand-md navbar-underline subnav-color mb-4">
		<ul class="navbar-nav">

			<%
			for (NavigationItem navigationItem :
					morphixDisplayContext.getNavigationItems()) {

				boolean active = GetterUtil.getBoolean(
					navigationItem.get("active"));
				boolean disabled = GetterUtil.getBoolean(
					navigationItem.get("disabled"));
				String href = GetterUtil.getString(
					navigationItem.get("href"));
				String label = GetterUtil.getString(
					navigationItem.get("label"));
				String title = GetterUtil.getString(
					navigationItem.get("title"));
			%>

				<li class="nav-item">
					<%
					if (disabled) {
					%>
						<span
							aria-disabled="true"
							class="nav-link disabled"
							title="<%= HtmlUtil.escapeAttribute(title) %>"
						>
							<span class="navbar-text"><%= HtmlUtil.escape(label) %></span>
						</span>
					<%
					}
					else {
					%>
						<a
							aria-selected="<%= active %>"
							class="nav-link <%= active ? "active" : StringPool.BLANK %>"
							href="<%= HtmlUtil.escapeAttribute(href) %>"
							role="tab"
						>
							<span class="navbar-text"><%= HtmlUtil.escape(label) %></span>
						</a>
					<%
					}
					%>
				</li>

			<%
			}
			%>

		</ul>
	</nav>

	<div class="morphix-tab-content">
		<liferay-ui:success key="serviceXmlUploaded" message="service-xml-uploaded" />
		<liferay-ui:success key="analyzePlanBuilt" message="analyze-plan-built" />
		<liferay-ui:success key="dryRunComplete" message="dry-run-complete" />
		<liferay-ui:success key="migrationStarted" message="migration-started" />
		<liferay-ui:success key="reconcileComplete" message="reconcile-complete" />
		<liferay-ui:error key="reconcileCompleteWithFails" message="reconcile-has-failures" />
		<liferay-ui:success key="fieldMappingsSaved" message="field-mappings-saved" />
		<liferay-ui:error key="wizardDryRunRequired" message="wizard-dry-run-required" />
		<liferay-ui:error key="wizardExecuteRequired" message="wizard-execute-required" />
		<liferay-ui:error key="objectFolderRequired" message="object-folder-required" />
		<liferay-ui:error key="serviceXmlMissing" message="service-xml-missing" />
		<liferay-ui:error key="serviceXmlParseFailed" message="service-xml-parse-failed" />
		<liferay-ui:error key="noDiscoveryFound" message="no-discovery-found" />
		<liferay-ui:error key="noPlanFound" message="no-plan-found" />
		<liferay-ui:error key="confirmTokenInvalid" message="confirm-token-invalid" />
		<liferay-ui:error key="fieldMappingsNeedInclude" message="field-mappings-need-include" />
		<liferay-ui:error key="noCreatableFieldsForExecute" message="no-creatable-fields-warning" />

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
