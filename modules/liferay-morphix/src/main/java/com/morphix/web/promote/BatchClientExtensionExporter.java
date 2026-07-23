package com.morphix.web.promote;

import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.execute.ObjectMigrationService;

import java.io.ByteArrayOutputStream;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Morphix v2.0: exports a Batch Engine client extension ZIP that
 * reproduces this plan's Object folder and Object definitions (fields
 * only — see {@code README.md} in the ZIP) so they can be promoted to
 * another environment (staging, prod) without re-running Morphix there.
 *
 * <p>Modeled on the {@code portalx-batch-objects} client extension: one
 * {@code client-extension.yaml} of type {@code batch} plus numbered
 * {@code *.batch-engine-data.json} files under {@code batch/}, all using
 * {@code UPSERT} so re-running the same ZIP against the same environment
 * is safe.</p>
 *
 * <p>Honest v2.0 limitation: Object <em>relationships</em> and
 * <em>Picklist</em> fields are not exported — only plain scalar fields.
 * This is documented in the generated {@code README.md}.</p>
 */
public final class BatchClientExtensionExporter {

	public static byte[] generateZip(MigrationPlan plan) throws Exception {
		List<EntityMigrationPlan> targets = _migrateEntities(plan);

		String namespace = plan.getNamespace();
		String slug = "morphix-batch-" + _lower(namespace);
		String moduleName = slug;

		ByteArrayOutputStream byteArrayOutputStream =
			new ByteArrayOutputStream();

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				byteArrayOutputStream)) {

			_writeEntry(
				zipOutputStream, moduleName + "/client-extension.yaml",
				_buildYaml(namespace, slug));
			_writeEntry(
				zipOutputStream,
				moduleName +
					"/batch/00-object-folder.batch-engine-data.json",
				_buildFolderJson(namespace));
			_writeEntry(
				zipOutputStream,
				moduleName +
					"/batch/01-object-definition.batch-engine-data.json",
				_buildDefinitionJson(namespace, targets));
			_writeEntry(
				zipOutputStream, moduleName + "/README.md",
				_buildReadme(plan, targets));
		}

		return byteArrayOutputStream.toByteArray();
	}

	static List<EntityMigrationPlan> _migrateEntities(MigrationPlan plan) {
		List<EntityMigrationPlan> targets = new ArrayList<>();

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			if (entityPlan.getMode() == EntityMigrationMode.MIGRATE) {
				targets.add(entityPlan);
			}
		}

		return targets;
	}

	static String _folderErc(String namespace) {
		String folderName = ObjectMigrationService.defaultFolderName(
			namespace);

		String erc = "morphixfolder" + folderName.toLowerCase();

		if (erc.length() > 75) {
			erc = erc.substring(0, 75);
		}

		return erc;
	}

	private static String _buildYaml(String namespace, String slug) {
		StringBuilder sb = new StringBuilder();

		sb.append("assemble:\n");
		sb.append("    -   from: batch\n");
		sb.append("        into: batch\n");
		sb.append(slug);
		sb.append(":\n");
		sb.append("    name: Morphix Batch ");
		sb.append(namespace);
		sb.append("\n");
		sb.append("    oAuthApplicationHeadlessServer: ");
		sb.append(slug);
		sb.append("-oauth-application-headless-server\n");
		sb.append("    type: batch\n");
		sb.append(slug);
		sb.append("-oauth-application-headless-server:\n");
		sb.append("    .serviceAddress: localhost:8080\n");
		sb.append("    .serviceScheme: http\n");
		sb.append("    name: Morphix Batch ");
		sb.append(namespace);
		sb.append(" OAuth Application Headless Server\n");
		sb.append("    scopes:\n");
		sb.append("        -   Liferay.Headless.Batch.Engine.everything\n");
		sb.append("        -   Liferay.Object.Admin.REST.everything\n");
		sb.append("    type: oAuthApplicationHeadlessServer\n");

		return sb.toString();
	}

	private static String _buildFolderJson(String namespace) {
		JSONObject root = JSONFactoryUtil.createJSONObject();
		JSONObject configuration = JSONFactoryUtil.createJSONObject();
		JSONObject parameters = JSONFactoryUtil.createJSONObject();

		parameters.put("containsHeaders", "false");
		parameters.put("createStrategy", "UPSERT");
		parameters.put("importStrategy", "ON_ERROR_CONTINUE");
		parameters.put("updateStrategy", "UPDATE");

		configuration.put(
			"className",
			"com.liferay.object.admin.rest.dto.v1_0.ObjectFolder");
		configuration.put("parameters", parameters);
		configuration.put("taskItemDelegateName", "DEFAULT");

		root.put("configuration", configuration);

		String folderName = ObjectMigrationService.defaultFolderName(
			namespace);

		JSONObject item = JSONFactoryUtil.createJSONObject();

		item.put("externalReferenceCode", _folderErc(namespace));

		JSONObject label = JSONFactoryUtil.createJSONObject();

		label.put("en_US", folderName);

		item.put("label", label);
		item.put("name", folderName);
		item.put("objectFolderItems", JSONFactoryUtil.createJSONArray());

		JSONArray items = JSONFactoryUtil.createJSONArray();

		items.put(item);

		root.put("items", items);

		return root.toString();
	}

	private static String _buildDefinitionJson(
		String namespace, List<EntityMigrationPlan> targets) {

		JSONObject root = JSONFactoryUtil.createJSONObject();
		JSONObject configuration = JSONFactoryUtil.createJSONObject();
		JSONObject parameters = JSONFactoryUtil.createJSONObject();

		parameters.put("containsHeaders", "false");
		parameters.put("createStrategy", "UPSERT");
		parameters.put("importStrategy", "ON_ERROR_CONTINUE");
		parameters.put("updateStrategy", "UPDATE");

		configuration.put(
			"className",
			"com.liferay.object.admin.rest.dto.v1_0.ObjectDefinition");
		configuration.put("parameters", parameters);
		configuration.put("taskItemDelegateName", "DEFAULT");

		root.put("configuration", configuration);

		String folderErc = _folderErc(namespace);

		JSONArray items = JSONFactoryUtil.createJSONArray();

		for (EntityMigrationPlan entityPlan : targets) {
			items.put(_buildDefinitionItem(entityPlan, folderErc));
		}

		root.put("items", items);

		return root.toString();
	}

	private static JSONObject _buildDefinitionItem(
		EntityMigrationPlan entityPlan, String folderErc) {

		String objectName = entityPlan.getObjectDefinitionName();
		String objectErc = entityPlan.getObjectDefinitionErc();

		JSONObject item = JSONFactoryUtil.createJSONObject();

		item.put("externalReferenceCode", objectErc);

		JSONObject label = JSONFactoryUtil.createJSONObject();

		label.put("en_US", objectName);

		item.put("label", label);
		item.put("name", objectName);

		JSONArray objectFields = JSONFactoryUtil.createJSONArray();

		String titleFieldName = null;

		for (FieldMapping fieldMapping : entityPlan.getFieldMappings()) {
			if (!_isExportableField(fieldMapping)) {
				continue;
			}

			objectFields.put(_buildFieldItem(objectErc, fieldMapping));

			if (titleFieldName == null) {
				titleFieldName = fieldMapping.getObjectFieldName();
			}
		}

		item.put("objectFields", objectFields);
		item.put("objectFolderExternalReferenceCode", folderErc);
		item.put("panelCategoryKey", "control_panel.object");

		JSONObject pluralLabel = JSONFactoryUtil.createJSONObject();

		pluralLabel.put("en_US", objectName + "s");

		item.put("pluralLabel", pluralLabel);

		String scope = entityPlan.getScope();

		item.put(
			"scope",
			Validator.isNotNull(scope) ?
				scope : ObjectDefinitionConstants.SCOPE_COMPANY);

		if (titleFieldName != null) {
			item.put("titleObjectFieldName", titleFieldName);
		}

		return item;
	}

	/**
	 * v2.0 exports plain scalar fields only — relationships and Picklist
	 * fields are skipped (documented in the ZIP {@code README.md}) since
	 * they would require the mapping tables / list-type batches this
	 * exporter does not yet generate.
	 */
	private static boolean _isExportableField(FieldMapping fieldMapping) {
		if (fieldMapping.isSkip() || fieldMapping.isPrimaryKey() ||
			fieldMapping.isSystem() || fieldMapping.isRelationship() ||
			fieldMapping.isPicklist()) {

			return false;
		}

		return Validator.isNotNull(fieldMapping.getBusinessType()) &&
			Validator.isNotNull(fieldMapping.getDbType()) &&
			Validator.isNotNull(fieldMapping.getObjectFieldName());
	}

	private static JSONObject _buildFieldItem(
		String objectErc, FieldMapping fieldMapping) {

		JSONObject fieldItem = JSONFactoryUtil.createJSONObject();

		String dbType = fieldMapping.getDbType();
		String fieldName = fieldMapping.getObjectFieldName();

		fieldItem.put("DBType", dbType);
		fieldItem.put("businessType", fieldMapping.getBusinessType());
		fieldItem.put(
			"externalReferenceCode", _fieldErc(objectErc, fieldName));

		JSONObject label = JSONFactoryUtil.createJSONObject();

		label.put("en_US", _toLabel(fieldName));

		fieldItem.put("label", label);
		fieldItem.put("name", fieldName);
		fieldItem.put("required", fieldMapping.isRequired());
		fieldItem.put("type", dbType);

		return fieldItem;
	}

	private static String _fieldErc(String objectErc, String fieldName) {
		String erc = objectErc + "-" + _kebabUpper(fieldName);

		if (erc.length() > 75) {
			erc = erc.substring(0, 75);
		}

		return erc;
	}

	private static String _kebabUpper(String name) {
		StringBuilder sb = new StringBuilder();

		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);

			if (Character.isUpperCase(c) && (i > 0)) {
				sb.append('-');
			}

			sb.append(Character.toUpperCase(c));
		}

		return sb.toString();
	}

	private static String _toLabel(String fieldName) {
		StringBuilder sb = new StringBuilder();

		for (int i = 0; i < fieldName.length(); i++) {
			char c = fieldName.charAt(i);

			if ((i == 0) && Character.isLetter(c)) {
				sb.append(Character.toUpperCase(c));
			}
			else if (Character.isUpperCase(c) && (i > 0)) {
				sb.append(' ');
				sb.append(c);
			}
			else {
				sb.append(c);
			}
		}

		return sb.toString();
	}

	private static String _buildReadme(
		MigrationPlan plan, List<EntityMigrationPlan> targets) {

		StringBuilder sb = new StringBuilder();

		sb.append("# Morphix Batch Client Extension — ");
		sb.append(plan.getNamespace());
		sb.append("\n\n");
		sb.append(
			"Generated by Morphix v2.0. Deploys the Object folder and " +
				"Object definitions for this plan's **Migrate** entities " +
					"via the Batch Engine, so another environment " +
						"(staging, prod) ends up with the same Object " +
							"schema without re-running Morphix there.\n\n");
		sb.append("## Entities in this export\n\n");

		for (EntityMigrationPlan entityPlan : targets) {
			sb.append("- `");
			sb.append(entityPlan.getEntityName());
			sb.append("` → Object `");
			sb.append(entityPlan.getObjectDefinitionName());
			sb.append("` (erc `");
			sb.append(entityPlan.getObjectDefinitionErc());
			sb.append("`)\n");
		}

		if (targets.isEmpty()) {
			sb.append(
				"_No entities are classified as **Migrate** — nothing " +
					"to export._\n");
		}

		sb.append("\n## Known v2.0 limitations\n\n");
		sb.append(
			"- **Relationships are not exported.** Re-create Object " +
				"relationships manually (or via the Objects admin REST " +
					"API) after this client extension deploys.\n");
		sb.append(
			"- **Picklist fields are not exported.** They need a " +
				"`portalx-batch-lists`-style list-type-definition batch " +
					"deployed first; add Picklist fields by hand for " +
						"now.\n");
		sb.append(
			"- Field/definition external reference codes are stable " +
				"across environments (deterministic from namespace + " +
					"entity + column names), so re-running this ZIP is " +
						"an UPSERT, not a duplicate create.\n\n");
		sb.append("## Deploy\n\n");
		sb.append("```bash\n");
		sb.append("liferay-cx deploy   # or: blade deploy\n");
		sb.append("```\n\n");
		sb.append(
			"Requires the target environment's Batch Engine OAuth " +
				"application headless server scopes: " +
					"`Liferay.Headless.Batch.Engine.everything`, " +
						"`Liferay.Object.Admin.REST.everything`.\n");

		return sb.toString();
	}

	private static void _writeEntry(
			ZipOutputStream zipOutputStream, String entryName,
			String content)
		throws Exception {

		zipOutputStream.putNextEntry(new ZipEntry(entryName));
		zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
		zipOutputStream.closeEntry();
	}

	private static String _lower(String value) {
		return GetterUtil.getString(value).toLowerCase();
	}

	private BatchClientExtensionExporter() {
	}

}
