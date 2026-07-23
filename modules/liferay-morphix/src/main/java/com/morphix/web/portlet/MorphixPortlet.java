package com.morphix.web.portlet;

import com.morphix.web.analyze.AnalyzeService;
import com.morphix.web.analyze.DryRunReport;
import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.constants.MorphixPortletKeys;
import com.morphix.web.discover.ServiceXmlDiscovery;
import com.morphix.web.discover.ServiceXmlParser;
import com.morphix.web.execute.HeadlessSmokeTestService;
import com.morphix.web.execute.MorphixJob;
import com.morphix.web.execute.MorphixJobStore;
import com.morphix.web.execute.MorphixObjectServices;
import com.morphix.web.execute.ObjectMigrationService;
import com.morphix.web.execute.RollbackReport;
import com.morphix.web.execute.RollbackService;
import com.morphix.web.integrate.ModelListenerStubGenerator;
import com.morphix.web.integrate.SystemObjectStubGenerator;
import com.morphix.web.promote.BatchClientExtensionExporter;
import com.morphix.web.promote.PartitionPreflightReport;
import com.morphix.web.promote.PartitionPreflightService;
import com.morphix.web.promote.PromotePackageExporter;
import com.morphix.web.reconcile.ReconcileReport;
import com.morphix.web.reconcile.ReconcileService;
import com.morphix.web.sync.ConflictPolicy;
import com.morphix.web.sync.ObjectSyncActionService;
import com.morphix.web.util.AdminGuard;
import com.morphix.web.util.MorphixAuditLog;
import com.morphix.web.util.MorphixJobNotifier;
import com.morphix.web.util.MorphixReadiness;
import com.morphix.web.util.MorphixRunbookExporter;
import com.morphix.web.util.MorphixSettings;
import com.morphix.web.util.MorphixWizard;
import com.morphix.web.util.ServiceXmlTemplates;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.PortletResponseUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCPortlet;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.auth.PrincipalThreadLocal;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.FileUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.Validator;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.ActionResponse;
import jakarta.portlet.Portlet;
import jakarta.portlet.PortletException;
import jakarta.portlet.PortletSession;
import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;
import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;

import java.io.File;
import java.io.IOException;

import java.nio.charset.StandardCharsets;

import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;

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

	public static final String SESSION_DISCOVERY = "MORPHIX_SERVICE_XML_DISCOVERY";

	public static final String SESSION_DRY_RUN = "MORPHIX_DRY_RUN";

	public static final String SESSION_LAST_JOB_ID = "MORPHIX_LAST_JOB_ID";

	public static final String SESSION_PLAN = "MORPHIX_MIGRATION_PLAN";

	public static final String SESSION_RECONCILE = "MORPHIX_RECONCILE";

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
		renderRequest.setAttribute(
			"serviceXmlTemplateLevels", ServiceXmlTemplates.getLevels());
		renderRequest.setAttribute(
			"objectsApiAvailable", MorphixObjectServices.isObjectsAvailable());
		renderRequest.setAttribute(
			"morphixBatchSize", MorphixSettings.getBatchSize());

		PortletSession portletSession = renderRequest.getPortletSession();

		ServiceXmlDiscovery discovery = null;
		MigrationPlan plan = null;
		DryRunReport dryRunReport = null;
		MorphixJob lastJob = null;

		Object discoveryObj = portletSession.getAttribute(
			SESSION_DISCOVERY, PortletSession.PORTLET_SCOPE);

		if (discoveryObj instanceof ServiceXmlDiscovery) {
			discovery = (ServiceXmlDiscovery)discoveryObj;

			renderRequest.setAttribute("serviceXmlDiscovery", discovery);
		}

		Object planObj = portletSession.getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (planObj instanceof MigrationPlan) {
			plan = (MigrationPlan)planObj;

			renderRequest.setAttribute("migrationPlan", plan);
		}

		Object dryRunObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);

		if (dryRunObj instanceof DryRunReport) {
			dryRunReport = (DryRunReport)dryRunObj;

			renderRequest.setAttribute("dryRunReport", dryRunReport);
		}

		String lastJobId = (String)portletSession.getAttribute(
			SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);

		if (Validator.isNotNull(lastJobId)) {
			lastJob = MorphixJobStore.get(lastJobId);

			renderRequest.setAttribute("lastJobId", lastJobId);
			renderRequest.setAttribute("lastJob", lastJob);
		}

		renderRequest.setAttribute(
			"morphixJobs", MorphixJobStore.getCurrentJobs(lastJobId));

		Object reconcileReport = portletSession.getAttribute(
			SESSION_RECONCILE, PortletSession.PORTLET_SCOPE);

		if (reconcileReport instanceof ReconcileReport) {
			renderRequest.setAttribute("reconcileReport", reconcileReport);
		}

		MorphixWizard wizard = MorphixWizard.of(
			discovery, plan, dryRunReport, lastJob);

		String requestedTab = ParamUtil.getString(renderRequest, "tabs1");
		String tabs1 = wizard.resolveTab(requestedTab);

		renderRequest.setAttribute("morphixWizard", wizard);
		renderRequest.setAttribute("morphixTabs1", tabs1);

		if ((_objectMigrationService != null) &&
			MorphixObjectServices.isObjectsAvailable()) {

			try {
				long companyId = _portal.getCompanyId(
					_portal.getOriginalServletRequest(
						_portal.getHttpServletRequest(renderRequest)));

				renderRequest.setAttribute(
					"morphixObjectFolders",
					_objectMigrationService.listObjectFolders(companyId));

				String defaultFolderName =
					ObjectMigrationService.defaultFolderName(
						(plan != null) ? plan.getNamespace() : "Morphix");

				renderRequest.setAttribute(
					"morphixDefaultFolderName", defaultFolderName);

				if (plan != null) {
					_objectMigrationService.enrichRestContextPaths(plan);
				}
			}
			catch (Exception exception) {
				_log.debug("Unable to load object folders for Morphix UI", exception);

				renderRequest.setAttribute(
					"morphixObjectFolders", java.util.Collections.emptyList());
			}
		}
		else {
			renderRequest.setAttribute(
				"morphixObjectFolders", java.util.Collections.emptyList());
		}

		super.render(renderRequest, renderResponse);
	}

	@Override
	public void serveResource(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException, PortletException {

		try {
			AdminGuard.requireCompanyAdmin();
		}
		catch (PrincipalException principalException) {
			throw new PortletException(principalException);
		}

		String resourceID = resourceRequest.getResourceID();

		if ("downloadServiceXmlTemplate".equals(resourceID)) {
			_downloadServiceXmlTemplate(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadDryRunCsv".equals(resourceID)) {
			_downloadDryRunCsv(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadDryRunJson".equals(resourceID)) {
			_downloadDryRunJson(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadReconcileCsv".equals(resourceID)) {
			_downloadReconcileCsv(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadSystemObjectStubZip".equals(resourceID)) {
			_downloadSystemObjectStubZip(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadSyncListenerZip".equals(resourceID)) {
			_downloadSyncListenerZip(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadRunbookMd".equals(resourceID)) {
			_downloadRunbookMd(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadBatchClientExtensionZip".equals(resourceID)) {
			_downloadBatchClientExtensionZip(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadPromotePackageZip".equals(resourceID)) {
			_downloadPromotePackageZip(resourceRequest, resourceResponse);

			return;
		}

		if ("downloadPartitionPreflightJson".equals(resourceID)) {
			_downloadPartitionPreflightJson(resourceRequest, resourceResponse);

			return;
		}

		if ("jobStatus".equals(resourceID)) {
			_serveJobStatus(resourceRequest, resourceResponse);

			return;
		}

		super.serveResource(resourceRequest, resourceResponse);
	}

	// ── Actions ────────────────────────────────────────────────────────────

	public void uploadServiceXml(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_DISCOVER);

		UploadPortletRequest uploadPortletRequest =
			_portal.getUploadPortletRequest(actionRequest);

		String fileName = GetterUtil.getString(
			uploadPortletRequest.getFileName("serviceXmlFile"));
		File file = uploadPortletRequest.getFile("serviceXmlFile");

		if (Validator.isNull(fileName) || (file == null) ||
			(file.length() == 0)) {

			SessionErrors.add(actionRequest, "serviceXmlMissing");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "serviceXml.upload",
				"Missing service.xml file", false);

			return;
		}

		String lowerName = fileName.toLowerCase();

		if (!(lowerName.endsWith(".xml") || lowerName.equals("service.xml"))) {
			SessionErrors.add(actionRequest, "serviceXmlInvalidType");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "serviceXml.upload",
				"Invalid file type: " + fileName, false);

			return;
		}

		try {
			byte[] bytes = FileUtil.getBytes(file);

			ServiceXmlDiscovery discovery = ServiceXmlParser.parse(
				fileName, bytes);

			PortletSession portletSession = actionRequest.getPortletSession();

			portletSession.setAttribute(
				SESSION_DISCOVERY, discovery, PortletSession.PORTLET_SCOPE);

			portletSession.removeAttribute(
				SESSION_PLAN, PortletSession.PORTLET_SCOPE);
			portletSession.removeAttribute(
				SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);
			portletSession.removeAttribute(
				SESSION_RECONCILE, PortletSession.PORTLET_SCOPE);
			portletSession.removeAttribute(
				SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);

			MigrationPlan plan = AnalyzeService.buildPlan(discovery);

			plan.setNotifyOnJobComplete(
				MorphixSettings.isNotifyOnJobComplete());
			plan.setSyncWebhookUrl(
				MorphixSettings.getDefaultSyncWebhookUrl());

			portletSession.setAttribute(
				SESSION_PLAN, plan, PortletSession.PORTLET_SCOPE);

			SessionMessages.add(actionRequest, "serviceXmlUploaded");
			SessionMessages.add(actionRequest, "analyzePlanBuilt");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "serviceXml.upload",
				fileName + " namespace=" + discovery.getNamespace() +
					" entities=" + discovery.getEntities().size(),
				true);

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_ANALYZE);
		}
		catch (Exception exception) {
			_log.error("Unable to parse uploaded service.xml", exception);

			SessionErrors.add(actionRequest, "serviceXmlParseFailed");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "serviceXml.upload",
				"Parse failed for " + fileName + ": " +
					exception.getMessage(),
				false);
		}
	}

	public void clearServiceXmlDiscovery(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		PortletSession portletSession = actionRequest.getPortletSession();

		portletSession.removeAttribute(
			SESSION_DISCOVERY, PortletSession.PORTLET_SCOPE);
		portletSession.removeAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);
		portletSession.removeAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);
		portletSession.removeAttribute(
			SESSION_RECONCILE, PortletSession.PORTLET_SCOPE);
		portletSession.removeAttribute(
			SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);

		MorphixAuditLog.record(
			AdminGuard.getUserId(), "serviceXml.clear",
			"Cleared discovery session", true);

		SessionMessages.add(actionRequest, "serviceXmlCleared");

		actionResponse.setRenderParameter(
			"tabs1", MorphixWizard.TAB_DISCOVER);
	}

	public void buildAnalyzePlan(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_ANALYZE);

		PortletSession portletSession = actionRequest.getPortletSession();

		Object discovery = portletSession.getAttribute(
			SESSION_DISCOVERY, PortletSession.PORTLET_SCOPE);

		if (!(discovery instanceof ServiceXmlDiscovery)) {
			SessionErrors.add(actionRequest, "noDiscoveryFound");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_DISCOVER);

			return;
		}

		try {
			MigrationPlan plan = AnalyzeService.buildPlan(
				(ServiceXmlDiscovery)discovery);

			plan.setNotifyOnJobComplete(
				MorphixSettings.isNotifyOnJobComplete());
			plan.setSyncWebhookUrl(
				MorphixSettings.getDefaultSyncWebhookUrl());

			portletSession.setAttribute(
				SESSION_PLAN, plan, PortletSession.PORTLET_SCOPE);
			portletSession.removeAttribute(
				SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);

			SessionMessages.add(actionRequest, "analyzePlanBuilt");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "analyze.buildPlan",
				"Built plan for namespace=" +
					((ServiceXmlDiscovery)discovery).getNamespace() +
					" entities=" +
					plan.getEntityPlans().size(),
				true);
		}
		catch (Exception exception) {
			_log.error("Unable to build analyze plan", exception);

			SessionErrors.add(actionRequest, "analyzePlanFailed");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "analyze.buildPlan",
				"Failed: " + exception.getMessage(), false);
		}
	}

	public void saveFieldMappings(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_ANALYZE);

		PortletSession portletSession = actionRequest.getPortletSession();

		Object planObj = portletSession.getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (!(planObj instanceof MigrationPlan)) {
			SessionErrors.add(actionRequest, "noPlanFound");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_DISCOVER);

			return;
		}

		MigrationPlan plan = (MigrationPlan)planObj;

		String missingCreatableEntity = null;

		List<EntityMigrationPlan> entityPlans = plan.getMutableEntityPlans();

		for (int e = 0; e < entityPlans.size(); e++) {
			EntityMigrationPlan entityPlan = entityPlans.get(e);

			String scopeParam = ParamUtil.getString(
				actionRequest, "e" + e + "_scope");

			if (Validator.isNotNull(scopeParam)) {
				entityPlan.setScope(scopeParam);
			}

			String modeParam = ParamUtil.getString(
				actionRequest, "e" + e + "_mode");

			if (Validator.isNotNull(modeParam)) {
				entityPlan.setMode(EntityMigrationMode.fromKey(modeParam));
			}

			String conflictParam = ParamUtil.getString(
				actionRequest, "e" + e + "_conflictPolicy");

			if (Validator.isNotNull(conflictParam)) {
				entityPlan.setConflictPolicy(
					ConflictPolicy.fromKey(conflictParam));
			}

			entityPlan.setSyncEnabled(
				ParamUtil.getBoolean(actionRequest, "e" + e + "_syncEnabled"));

			List<FieldMapping> fieldMappings =
				entityPlan.getMutableFieldMappings();

			for (int f = 0; f < fieldMappings.size(); f++) {
				FieldMapping fm = fieldMappings.get(f);

				String nameParam = ParamUtil.getString(
					actionRequest, "e" + e + "f" + f + "_name");

				if (Validator.isNotNull(nameParam)) {
					fm.setObjectFieldName(
						AnalyzeService.sanitizeFieldName(nameParam));
				}

				// PK / system / relationship / BLOCKED can never be Object
				// data fields — keep them skipped regardless of the form.
				if (!fm.isObjectFieldCandidate()) {
					fm.setSkip(true);

					continue;
				}

				// Include checkbox: checked posts "true"; unchecked posts
				// nothing → skip. (Checked = migrate this column.)
				String includeParam = ParamUtil.getString(
					actionRequest, "e" + e + "f" + f + "_include");

				fm.setSkip(!"true".equals(includeParam));
			}

			if (entityPlan.getMode().isCreateObjects() &&
				(entityPlan.creatableFieldCount() <= 0)) {

				missingCreatableEntity = entityPlan.getEntityName();
			}
		}

		if (Validator.isNotNull(missingCreatableEntity)) {
			SessionErrors.add(actionRequest, "fieldMappingsNeedInclude");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "analyze.saveFieldMappings",
				"Rejected save — no includable fields for " +
					missingCreatableEntity,
				false);

			return;
		}

		List<com.morphix.web.analyze.RelationshipMapping> relationships =
			plan.getMutableRelationshipMappings();

		for (int r = 0; r < relationships.size(); r++) {
			com.morphix.web.analyze.RelationshipMapping relationship =
				relationships.get(r);

			String skipParam = ParamUtil.getString(
				actionRequest, "r" + r + "_skip");
			String deletionType = ParamUtil.getString(
				actionRequest, "r" + r + "_deletionType");

			relationship.setSkip("true".equals(skipParam));

			if (Validator.isNotNull(deletionType)) {
				relationship.setDeletionType(deletionType);
			}
		}

		String defaultDeletionType = ParamUtil.getString(
			actionRequest, "defaultDeletionType");

		if (Validator.isNotNull(defaultDeletionType)) {
			plan.setDefaultDeletionType(defaultDeletionType);
		}

		SessionMessages.add(actionRequest, "fieldMappingsSaved");

		MorphixAuditLog.record(
			AdminGuard.getUserId(), "analyze.saveFieldMappings",
			"Saved field/relationship mappings for plan namespace=" +
				plan.getNamespace(),
			true);
	}

	public void runDryRun(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_ANALYZE);

		PortletSession portletSession = actionRequest.getPortletSession();

		Object planObj = portletSession.getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (!(planObj instanceof MigrationPlan)) {
			SessionErrors.add(actionRequest, "noPlanFound");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_DISCOVER);

			return;
		}

		try {
			DryRunReport report = new DryRunReport((MigrationPlan)planObj);

			portletSession.setAttribute(
				SESSION_DRY_RUN, report, PortletSession.PORTLET_SCOPE);

			SessionMessages.add(actionRequest, "dryRunComplete");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "analyze.dryRun",
				"Dry-run complete for namespace=" +
					((MigrationPlan)planObj).getNamespace(),
				true);

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_EXECUTE);
		}
		catch (Exception exception) {
			_log.error("Dry-run failed", exception);

			SessionErrors.add(actionRequest, "dryRunFailed");
		}
	}

	public void executeMigration(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_EXECUTE);

		if (MorphixSettings.isReadOnly()) {
			SessionErrors.add(actionRequest, "readOnlyBlocked");

			return;
		}

		String confirmToken = ParamUtil.getString(
			actionRequest, "confirmToken");

		if (!MorphixSettings.CONFIRM_TOKEN.equals(confirmToken)) {
			SessionErrors.add(actionRequest, "confirmTokenInvalid");

			return;
		}

		if (_objectMigrationService == null) {
			SessionErrors.add(actionRequest, "objectsApiUnavailable");

			return;
		}

		PortletSession portletSession = actionRequest.getPortletSession();

		Object planObj = portletSession.getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (!(planObj instanceof MigrationPlan)) {
			SessionErrors.add(actionRequest, "noPlanFound");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_DISCOVER);

			return;
		}

		Object dryRunObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);

		if (!(dryRunObj instanceof DryRunReport)) {
			SessionErrors.add(actionRequest, "wizardDryRunRequired");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_ANALYZE);

			return;
		}

		MigrationPlan plan = (MigrationPlan)planObj;

		String action = ParamUtil.getString(actionRequest, "action", "create");

		if ("create".equals(action) || "createAndMigrate".equals(action)) {
			for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
				if (!entityPlan.getMode().isCreateObjects()) {
					continue;
				}

				if (entityPlan.creatableFieldCount() <= 0) {
					SessionErrors.add(
						actionRequest, "noCreatableFieldsForExecute");

					actionResponse.setRenderParameter(
						"tabs1", MorphixWizard.TAB_ANALYZE);

					return;
				}
			}
		}

		String existingMode = ParamUtil.getString(
			actionRequest, "existingMode", "skip");
		int batchSize = ParamUtil.getInteger(
			actionRequest, "batchSize", MorphixSettings.getBatchSize());

		if (batchSize <= 0) {
			batchSize = MorphixSettings.getBatchSize();
		}

		String folderMode = ParamUtil.getString(
			actionRequest, "folderMode", "create");
		long objectFolderId = 0;
		String newFolderName = ParamUtil.getString(
			actionRequest, "newFolderName");

		if ("existing".equals(folderMode)) {
			objectFolderId = ParamUtil.getLong(actionRequest, "objectFolderId");

			if (objectFolderId <= 0) {
				SessionErrors.add(actionRequest, "objectFolderRequired");

				return;
			}
		}
		else {
			if (Validator.isNull(newFolderName)) {
				newFolderName = ObjectMigrationService.defaultFolderName(
					plan.getNamespace());
			}

			newFolderName = ObjectMigrationService.sanitizeFolderName(
				newFolderName);
		}

		boolean scaffoldLayouts = ParamUtil.getBoolean(
			actionRequest, "scaffoldLayouts");

		plan.setScaffoldLayouts(scaffoldLayouts);

		plan.setEnableObjectToSbSync(
			ParamUtil.getBoolean(actionRequest, "enableObjectToSbSync"));
		plan.setRunHeadlessSmoke(
			ParamUtil.getBoolean(actionRequest, "runHeadlessSmoke"));
		plan.setNotifyOnJobComplete(
			ParamUtil.getBoolean(actionRequest, "notifyOnJobComplete"));

		String syncWebhookUrl = ParamUtil.getString(
			actionRequest, "syncWebhookUrl");

		if (Validator.isNull(syncWebhookUrl)) {
			syncWebhookUrl = MorphixSettings.getDefaultSyncWebhookUrl();
		}

		plan.setSyncWebhookUrl(syncWebhookUrl);

		String executeDeletionType = ParamUtil.getString(
			actionRequest, "defaultDeletionType");

		if (Validator.isNotNull(executeDeletionType)) {
			plan.setDefaultDeletionType(executeDeletionType);

			for (com.morphix.web.analyze.RelationshipMapping relationship :
					plan.getMutableRelationshipMappings()) {

				if (!relationship.isSkip()) {
					relationship.setDeletionType(executeDeletionType);
				}
			}
		}

		long userId = AdminGuard.getUserId();
		long companyId = _portal.getCompanyId(
			_portal.getOriginalServletRequest(
				_portal.getHttpServletRequest(actionRequest)));

		MorphixJob job = MorphixJobStore.create(action, plan.getNamespace());

		portletSession.setAttribute(
			SESSION_LAST_JOB_ID, job.getJobId(),
			PortletSession.PORTLET_SCOPE);
		portletSession.removeAttribute(
			SESSION_RECONCILE, PortletSession.PORTLET_SCOPE);

		MorphixAuditLog.record(
			userId, "execute.start",
			"action=" + action + " namespace=" + plan.getNamespace() +
				" jobId=" + job.getJobId() + " folderMode=" + folderMode +
				" objectFolderId=" + objectFolderId +
				" newFolderName=" + newFolderName,
			true);

		final int finalBatchSize = batchSize;
		final String finalExistingMode = existingMode;
		final long finalUserId = userId;
		final long finalCompanyId = companyId;
		final long finalObjectFolderId = objectFolderId;
		final String finalNewFolderName = newFolderName;

		Thread thread = new Thread(
			() -> {
				Long previousCompanyId = CompanyThreadLocal.getCompanyId();
				String previousPrincipal = PrincipalThreadLocal.getName();

				job.markRunning();

				try {
					CompanyThreadLocal.setCompanyId(finalCompanyId);
					PrincipalThreadLocal.setName(
						String.valueOf(finalUserId));

					if ("create".equals(action) ||
						"createAndMigrate".equals(action)) {

						_objectMigrationService.createObjects(
							plan, finalUserId, finalCompanyId,
							finalExistingMode, finalObjectFolderId,
							finalNewFolderName, job);
					}

					if ("migrate".equals(action) ||
						"createAndMigrate".equals(action)) {

						_objectMigrationService.migrateData(
							plan, finalUserId, finalCompanyId,
							finalBatchSize, job);
					}

					if (_objectSyncActionService != null) {
						_objectSyncActionService.attachObjectToSbSyncActions(
							plan, finalUserId);
					}

					if (plan.isRunHeadlessSmoke() &&
						(_headlessSmokeTestService != null)) {

						_headlessSmokeTestService.runSmokeTests(plan, job);
					}

					job.markCompleted();

					MorphixAuditLog.record(
						finalUserId, "execute.complete",
						"jobId=" + job.getJobId() +
							" completed=" + job.getCompletedCount() +
							" failed=" + job.getFailedCount(),
						true);

					if (plan.isNotifyOnJobComplete() ||
						MorphixSettings.isNotifyOnJobComplete()) {

						MorphixJobNotifier.notifyJobFinished(
							finalUserId, job);
					}
				}
				catch (Exception exception) {
					job.markFailed(exception.getMessage());

					_log.error(
						"Migration job failed: " + job.getJobId(), exception);

					MorphixAuditLog.record(
						finalUserId, "execute.failed",
						"jobId=" + job.getJobId() + " error=" +
							exception.getMessage(),
						false);

					if (plan.isNotifyOnJobComplete() ||
						MorphixSettings.isNotifyOnJobComplete()) {

						MorphixJobNotifier.notifyJobFinished(
							finalUserId, job);
					}
				}
				finally {
					if (previousCompanyId != null) {
						CompanyThreadLocal.setCompanyId(previousCompanyId);
					}
					else {
						CompanyThreadLocal.setCompanyId(null);
					}

					PrincipalThreadLocal.setName(previousPrincipal);
				}
			},
			"morphix-migrate-" + job.getJobId());

		thread.setDaemon(true);
		thread.start();

		SessionMessages.add(actionRequest, "migrationStarted");
	}

	public void runReconcile(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_RECONCILE);

		if (_reconcileService == null) {
			SessionErrors.add(actionRequest, "objectsApiUnavailable");

			return;
		}

		PortletSession portletSession = actionRequest.getPortletSession();

		Object planObj = portletSession.getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (!(planObj instanceof MigrationPlan)) {
			SessionErrors.add(actionRequest, "noPlanFound");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_DISCOVER);

			return;
		}

		String lastJobId = (String)portletSession.getAttribute(
			SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);
		MorphixJob lastJob = MorphixJobStore.get(lastJobId);

		if ((lastJob == null) ||
			(lastJob.getStatus() != MorphixJob.Status.COMPLETED)) {

			SessionErrors.add(actionRequest, "wizardExecuteRequired");

			actionResponse.setRenderParameter(
				"tabs1", MorphixWizard.TAB_EXECUTE);

			return;
		}

		MigrationPlan plan = (MigrationPlan)planObj;

		long userId = AdminGuard.getUserId();
		long companyId = _portal.getCompanyId(
			_portal.getOriginalServletRequest(
				_portal.getHttpServletRequest(actionRequest)));

		try {
			ReconcileReport report = _reconcileService.reconcile(
				plan, userId, companyId);

			portletSession.setAttribute(
				SESSION_RECONCILE, report, PortletSession.PORTLET_SCOPE);

			if (report.isAllPass()) {
				SessionMessages.add(actionRequest, "reconcileComplete");
			}
			else {
				SessionErrors.add(actionRequest, "reconcileCompleteWithFails");
			}

			MorphixAuditLog.record(
				userId, "reconcile.run",
				"namespace=" + plan.getNamespace() +
					" allPass=" + report.isAllPass(),
				true);
		}
		catch (Exception exception) {
			_log.error("Reconcile failed", exception);

			SessionErrors.add(actionRequest, "reconcileFailed");

			MorphixAuditLog.record(
				userId, "reconcile.run",
				"Failed: " + exception.getMessage(), false);
		}
	}

	/**
	 * Morphix v2.0: undoes a completed execute job by deleting every
	 * Object entry it created (Service Builder tables are never touched).
	 * See {@link RollbackService}.
	 */
	public void rollbackJob(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		AdminGuard.requireCompanyAdmin();

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_EXECUTE);

		if (_rollbackService == null) {
			SessionErrors.add(actionRequest, "objectsApiUnavailable");

			return;
		}

		String jobId = ParamUtil.getString(actionRequest, "jobId");

		if (Validator.isNull(jobId)) {
			SessionErrors.add(actionRequest, "rollbackJobIdRequired");

			return;
		}

		long userId = AdminGuard.getUserId();

		try {
			RollbackReport report = _rollbackService.rollback(jobId, userId);

			if (report.isAllSucceeded()) {
				SessionMessages.add(actionRequest, "rollbackComplete");
			}
			else {
				SessionErrors.add(actionRequest, "rollbackPartial");
			}
		}
		catch (Exception exception) {
			_log.error("Rollback failed for job " + jobId, exception);

			SessionErrors.add(actionRequest, "rollbackFailed");

			MorphixAuditLog.record(
				userId, "rollback.run",
				"jobId=" + jobId + " error=" + exception.getMessage(), false);
		}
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

		actionResponse.setRenderParameter("tabs1", MorphixWizard.TAB_AUDIT);
	}

	// ── Resources ──────────────────────────────────────────────────────────

	private void _downloadServiceXmlTemplate(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException, PortletException {

		String level = ParamUtil.getString(resourceRequest, "level");

		try {
			if (!ServiceXmlTemplates.isValidLevel(level)) {
				throw new IllegalArgumentException(
					"Invalid template level: " + level);
			}

			byte[] bytes = ServiceXmlTemplates.readBytes(level);
			String fileName = ServiceXmlTemplates.getFileName(level);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse, fileName, bytes,
				ContentTypes.TEXT_XML);

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "template.download",
				"Downloaded " + fileName, true);
		}
		catch (Exception exception) {
			_log.error("Unable to download service.xml template", exception);

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "template.download",
				"Failed level=" + level + ": " + exception.getMessage(),
				false);

			throw new PortletException(exception);
		}
	}

	private void _downloadDryRunCsv(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException, PortletException {

		PortletSession portletSession = resourceRequest.getPortletSession();

		Object reportObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);

		if (!(reportObj instanceof DryRunReport)) {
			resourceResponse.setStatus(404);

			return;
		}

		DryRunReport report = (DryRunReport)reportObj;

		byte[] bytes = report.toCsv().getBytes(StandardCharsets.UTF_8);

		PortletResponseUtil.sendFile(
			resourceRequest, resourceResponse, "morphix-dry-run.csv", bytes,
			"text/csv");
	}

	private void _downloadDryRunJson(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException, PortletException {

		PortletSession portletSession = resourceRequest.getPortletSession();

		Object reportObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);

		if (!(reportObj instanceof DryRunReport)) {
			resourceResponse.setStatus(404);

			return;
		}

		DryRunReport report = (DryRunReport)reportObj;

		byte[] bytes = report.toJson().getBytes(StandardCharsets.UTF_8);

		PortletResponseUtil.sendFile(
			resourceRequest, resourceResponse, "morphix-dry-run.json", bytes,
			ContentTypes.APPLICATION_JSON);
	}

	private void _downloadReconcileCsv(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException, PortletException {

		PortletSession portletSession = resourceRequest.getPortletSession();

		Object reportObj = portletSession.getAttribute(
			SESSION_RECONCILE, PortletSession.PORTLET_SCOPE);

		if (!(reportObj instanceof ReconcileReport)) {
			resourceResponse.setStatus(404);

			return;
		}

		ReconcileReport report = (ReconcileReport)reportObj;

		byte[] bytes = report.toCsv().getBytes(StandardCharsets.UTF_8);

		PortletResponseUtil.sendFile(
			resourceRequest, resourceResponse, "morphix-reconcile.csv", bytes,
			"text/csv");
	}

	private void _serveJobStatus(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		resourceResponse.setContentType(ContentTypes.APPLICATION_JSON);

		String json = MorphixJobStore.toStatusJSON().toString();

		resourceResponse.getWriter().write(json);
	}

	private MigrationPlan _sessionPlan(ResourceRequest resourceRequest) {
		Object planObj = resourceRequest.getPortletSession().getAttribute(
			SESSION_PLAN, PortletSession.PORTLET_SCOPE);

		if (planObj instanceof MigrationPlan) {
			return (MigrationPlan)planObj;
		}

		return null;
	}

	private void _downloadSystemObjectStubZip(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		try {
			byte[] bytes = SystemObjectStubGenerator.generateZip(plan);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse,
				"morphix-integrate-" + plan.getNamespace() + ".zip", bytes,
				"application/zip");
		}
		catch (Exception exception) {
			_log.error("Unable to generate SystemObject stub ZIP", exception);

			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	private void _downloadSyncListenerZip(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		try {
			byte[] bytes = ModelListenerStubGenerator.generateZip(plan);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse,
				"morphix-sync-" + plan.getNamespace() + ".zip", bytes,
				"application/zip");
		}
		catch (Exception exception) {
			_log.error("Unable to generate sync listener ZIP", exception);

			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	private void _downloadRunbookMd(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		PortletSession portletSession = resourceRequest.getPortletSession();

		Object dryRunObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);
		DryRunReport dryRun = (dryRunObj instanceof DryRunReport) ?
			(DryRunReport)dryRunObj : null;

		MorphixJob lastJob = null;

		Object jobIdObj = portletSession.getAttribute(
			SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);

		if (jobIdObj instanceof String) {
			lastJob = MorphixJobStore.get((String)jobIdObj);
		}

		String markdown = MorphixRunbookExporter.toMarkdown(
			plan, dryRun, lastJob);

		PortletResponseUtil.sendFile(
			resourceRequest, resourceResponse,
			"morphix-runbook-" + plan.getNamespace() + ".md",
			markdown.getBytes(StandardCharsets.UTF_8), "text/markdown");
	}

	private void _downloadBatchClientExtensionZip(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		try {
			byte[] bytes = BatchClientExtensionExporter.generateZip(plan);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse,
				"morphix-batch-" + plan.getNamespace() + ".zip", bytes,
				"application/zip");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "promote.batchClientExtensionZip",
				"namespace=" + plan.getNamespace(), true);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to generate batch client extension ZIP", exception);

			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	private void _downloadPromotePackageZip(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		PortletSession portletSession = resourceRequest.getPortletSession();

		Object dryRunObj = portletSession.getAttribute(
			SESSION_DRY_RUN, PortletSession.PORTLET_SCOPE);
		DryRunReport dryRun = (dryRunObj instanceof DryRunReport) ?
			(DryRunReport)dryRunObj : null;

		MorphixJob lastJob = null;

		Object jobIdObj = portletSession.getAttribute(
			SESSION_LAST_JOB_ID, PortletSession.PORTLET_SCOPE);

		if (jobIdObj instanceof String) {
			lastJob = MorphixJobStore.get((String)jobIdObj);
		}

		try {
			byte[] bytes = PromotePackageExporter.generateZip(
				plan, dryRun, lastJob);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse,
				"morphix-promote-" + plan.getNamespace() + ".zip", bytes,
				"application/zip");

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "promote.promotePackageZip",
				"namespace=" + plan.getNamespace(), true);
		}
		catch (Exception exception) {
			_log.error("Unable to generate promote package ZIP", exception);

			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	private void _downloadPartitionPreflightJson(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws IOException {

		MigrationPlan plan = _sessionPlan(resourceRequest);

		if (plan == null) {
			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_BAD_REQUEST);

			return;
		}

		try {
			PartitionPreflightReport report = PartitionPreflightService.run(
				plan);

			byte[] bytes = report.toJson().getBytes(StandardCharsets.UTF_8);

			PortletResponseUtil.sendFile(
				resourceRequest, resourceResponse,
				"morphix-partition-preflight-" + plan.getNamespace() +
					".json",
				bytes, ContentTypes.APPLICATION_JSON);

			MorphixAuditLog.record(
				AdminGuard.getUserId(), "promote.partitionPreflight",
				"namespace=" + plan.getNamespace() + " overallStatus=" +
					report.getOverallStatus(),
				true);
		}
		catch (Exception exception) {
			_log.error("Unable to run partition pre-flight", exception);

			resourceResponse.setStatus(
				jakarta.servlet.http.HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	@Reference
	private Portal _portal;

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC
	)
	private volatile ObjectMigrationService _objectMigrationService;

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC
	)
	private volatile ReconcileService _reconcileService;

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC
	)
	private volatile ObjectSyncActionService _objectSyncActionService;

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC
	)
	private volatile HeadlessSmokeTestService _headlessSmokeTestService;

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC
	)
	private volatile RollbackService _rollbackService;

	private static final Log _log = LogFactoryUtil.getLog(MorphixPortlet.class);

}
