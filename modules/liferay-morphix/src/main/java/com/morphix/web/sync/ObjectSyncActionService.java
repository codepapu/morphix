package com.morphix.web.sync;

import com.liferay.object.constants.ObjectActionExecutorConstants;
import com.liferay.object.constants.ObjectActionTriggerConstants;
import com.liferay.object.service.ObjectActionLocalService;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.UnicodeProperties;
import com.liferay.portal.kernel.util.UnicodePropertiesBuilder;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;

/**
 * Morphix v1.2: Object &#8594; Service Builder sync via Object Actions.
 *
 * <p>Wires a {@code webhook} Object Action onto each migrated Object
 * definition's {@code onAfterAdd} and {@code onAfterUpdate} triggers, so
 * that the customer's own webhook endpoint (configured on the plan, see
 * {@link MigrationPlan#getSyncWebhookUrl()}) — or a Groovy Object Action
 * built from {@link #generateSampleGroovyScript}, once swapped in for the
 * webhook executor — can push the change back into Service Builder.</p>
 *
 * <p>Recursion back into Objects is prevented on the Service Builder side
 * by the generated {@code ModelListener} stub (see {@link
 * com.morphix.web.integrate.ModelListenerStubGenerator}), which wraps its
 * own writes with {@code ObjectActionThreadLocal.
 * setSkipObjectActionExecution(true/false)}.</p>
 *
 * <p>No-ops entirely when the Object Actions API is unavailable (i.e.
 * {@link ObjectActionLocalService} does not resolve).</p>
 */
@Component(immediate = true, service = ObjectSyncActionService.class)
public class ObjectSyncActionService {

	/**
	 * Attaches onAfterAdd + onAfterUpdate webhook Object Actions to every
	 * MIGRATE entity with a live Object definition that has sync enabled
	 * (plan-wide {@link MigrationPlan#isEnableObjectToSbSync()} or
	 * per-entity {@link EntityMigrationPlan#isSyncEnabled()}), provided a
	 * webhook URL is configured. Best-effort: failures are logged
	 * per-entity and never thrown.
	 */
	public void attachObjectToSbSyncActions(MigrationPlan plan, long userId) {
		if (_objectActionLocalService == null) {
			_log.info(
				"Object Actions API unavailable \u2014 skipping Object " +
					"\u2192 SB sync action setup");

			return;
		}

		if (plan == null) {
			return;
		}

		String webhookUrl = plan.getSyncWebhookUrl();

		if (Validator.isNull(webhookUrl)) {
			_log.info(
				"No sync webhook URL configured \u2014 skipping Object " +
					"\u2192 SB sync action setup");

			return;
		}

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			if (!_isSyncTarget(plan, entityPlan)) {
				continue;
			}

			_attachSyncActions(entityPlan, userId, webhookUrl);
		}
	}

	/**
	 * Returns a Groovy sample (documentation only — Morphix never executes
	 * this) that a customer can paste into a Groovy Object Action as an
	 * alternative to the webhook executor wired up by {@link
	 * #attachObjectToSbSyncActions}.
	 */
	public String generateSampleGroovyScript(EntityMigrationPlan entityPlan) {
		String entityName = entityPlan.getEntityName();
		ConflictPolicy conflictPolicy = entityPlan.getConflictPolicy();

		StringBuilder sb = new StringBuilder();

		sb.append("// Morphix v1.2 sample Groovy Object Action for ");
		sb.append(entityName);
		sb.append("\n");
		sb.append("// Trigger: onAfterAdd / onAfterUpdate\n");
		sb.append("// Executor: groovy (replaces the default webhook " +
			"executor)\n");
		sb.append("//\n");
		sb.append("// Conflict policy (from Analyze): ");
		sb.append(conflictPolicy.getKey());
		sb.append(" \u2014 ");
		sb.append(conflictPolicy.getDescription());
		sb.append("\n//\n");
		sb.append(
			"// Recursion guard: the matching SB ModelListener stub " +
				"wraps its own\n");
		sb.append(
			"// writes with ObjectActionThreadLocal." +
				"setSkipObjectActionExecution(true/false),\n");
		sb.append(
			"// so a write made here will not immediately re-trigger " +
				"that listener.\n");
		sb.append(
			"// This script is a documentation sample only \u2014 it is " +
				"never executed by Morphix.\n\n");
		sb.append(
			"import com.liferay.object.action.util." +
				"ObjectActionThreadLocal;\n\n");
		sb.append(
			"if (ObjectActionThreadLocal.isSkipObjectActionExecution()) " +
				"{\n");
		sb.append("\treturn;\n");
		sb.append("}\n\n");
		sb.append("// TODO: call ");
		sb.append(entityName);
		sb.append("LocalService to upsert the Service Builder row,\n");
		sb.append("// applying the ");
		sb.append(conflictPolicy.getKey());
		sb.append(" conflict policy above.\n");

		return sb.toString();
	}

	private void _attachSyncActions(
		EntityMigrationPlan entityPlan, long userId, String webhookUrl) {

		long objectDefinitionId = entityPlan.getObjectDefinitionId();

		UnicodeProperties parameters = UnicodePropertiesBuilder.put(
			"url", webhookUrl
		).build();

		_attachSyncAction(
			entityPlan, userId, objectDefinitionId, parameters,
			ObjectActionTriggerConstants.KEY_ON_AFTER_ADD, "add");
		_attachSyncAction(
			entityPlan, userId, objectDefinitionId, parameters,
			ObjectActionTriggerConstants.KEY_ON_AFTER_UPDATE, "update");
	}

	private void _attachSyncAction(
		EntityMigrationPlan entityPlan, long userId, long objectDefinitionId,
		UnicodeProperties parameters, String objectActionTriggerKey,
		String triggerSuffix) {

		String entityName = entityPlan.getEntityName();

		String externalReferenceCode = _buildErc(entityName, triggerSuffix);
		String name = _buildActionName(entityName, triggerSuffix);

		Locale defaultLocale = LocaleUtil.getDefault();

		Map<Locale, String> labelMap = new HashMap<>();

		labelMap.put(
			defaultLocale,
			"Morphix Object \u2192 SB sync (" + triggerSuffix + ")");

		try {
			_objectActionLocalService.addObjectAction(
				externalReferenceCode, userId, objectDefinitionId, true, null,
				"Generated by Morphix for Object \u2192 SB sync of " +
					entityName,
				Collections.<Locale, String>emptyMap(), labelMap, name,
				ObjectActionExecutorConstants.KEY_WEBHOOK,
				objectActionTriggerKey, parameters, false);

			_log.info(
				"Attached Morphix Object \u2192 SB sync action (" +
					triggerSuffix + ") for " + entityName);
		}
		catch (Exception exception) {
			_log.warn(
				"Unable to attach Morphix Object \u2192 SB sync action (" +
					triggerSuffix + ") for " + entityName + ": " +
						exception.getMessage(),
				exception);
		}
	}

	private boolean _isSyncTarget(
		MigrationPlan plan, EntityMigrationPlan entityPlan) {

		if (entityPlan.getMode() != EntityMigrationMode.MIGRATE) {
			return false;
		}

		if (entityPlan.getObjectDefinitionId() <= 0) {
			return false;
		}

		return plan.isEnableObjectToSbSync() || entityPlan.isSyncEnabled();
	}

	private String _buildActionName(String entityName, String triggerSuffix) {
		StringBuilder sb = new StringBuilder("MorphixSync");

		for (char c : entityName.toCharArray()) {
			if (Character.isLetterOrDigit(c)) {
				sb.append(c);
			}
		}

		sb.append(Character.toUpperCase(triggerSuffix.charAt(0)));
		sb.append(triggerSuffix.substring(1));

		String name = sb.toString();

		if (name.length() > 40) {
			name = name.substring(0, 40);
		}

		return name;
	}

	private String _buildErc(String entityName, String triggerSuffix) {
		String erc =
			"morphix-sync-" + entityName.toLowerCase(Locale.ROOT) + "-" +
				triggerSuffix;

		if (erc.length() > 75) {
			erc = erc.substring(0, 75);
		}

		return erc;
	}

	@Reference(cardinality = ReferenceCardinality.OPTIONAL)
	private volatile ObjectActionLocalService _objectActionLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		ObjectSyncActionService.class);

}
