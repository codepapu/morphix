package com.morphix.web.integrate;

import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.sync.ConflictPolicy;

import java.io.ByteArrayOutputStream;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Morphix v1.2: generates a downloadable ZIP of {@code
 * BaseModelListener} stubs that push Service Builder writes back into the
 * matching Liferay Object entry (SB &#8594; Object sync).
 *
 * <p>One shared OSGi module ({@code morphix-sync-<namespace>}) is produced,
 * with one {@code <Entity>MorphixSyncModelListener.java} per target entity
 * plus a shared {@code bnd.bnd} / {@code build.gradle} / {@code
 * README.md}.</p>
 *
 * <p>Every generated listener wraps its own writes with {@code
 * ObjectActionThreadLocal.setSkipObjectActionExecution(true/false)} so
 * that the Object Action (Object &#8594; SB, see {@link
 * com.morphix.web.sync.ObjectSyncActionService}) and this ModelListener
 * (SB &#8594; Object) cannot re-trigger each other indefinitely.</p>
 */
public final class ModelListenerStubGenerator {

	public static byte[] generateZip(MigrationPlan plan) throws Exception {
		List<EntityMigrationPlan> targets = _selectTargets(plan);

		String moduleName = "morphix-sync-" + plan.getNamespace();
		String packagePath = plan.getPackagePath();

		ByteArrayOutputStream byteArrayOutputStream =
			new ByteArrayOutputStream();

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				byteArrayOutputStream)) {

			_writeEntry(
				zipOutputStream, moduleName + "/bnd.bnd",
				_buildBnd(plan, packagePath));
			_writeEntry(
				zipOutputStream, moduleName + "/build.gradle",
				_buildGradle());
			_writeEntry(
				zipOutputStream, moduleName + "/README.md",
				_buildReadme(plan, targets));

			for (EntityMigrationPlan entityPlan : targets) {
				String entityName = _sanitizeEntityName(
					entityPlan.getEntityName());

				String entryPath =
					moduleName + "/src/main/java/" +
						packagePath.replace('.', '/') + "/sync/" +
							entityName + "MorphixSyncModelListener.java";

				_writeEntry(
					zipOutputStream, entryPath,
					_buildListenerClass(packagePath, entityPlan, entityName));
			}
		}

		return byteArrayOutputStream.toByteArray();
	}

	/**
	 * Targets entities that either have SB &#8596; Object sync explicitly
	 * enabled on Analyze, or default to MIGRATE (the common case — any
	 * migrated entity is a reasonable sync candidate once the customer
	 * opts in).
	 */
	private static List<EntityMigrationPlan> _selectTargets(
		MigrationPlan plan) {

		List<EntityMigrationPlan> targets = new ArrayList<>();

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			if (entityPlan.isSyncEnabled() ||
				(entityPlan.getMode() == EntityMigrationMode.MIGRATE)) {

				targets.add(entityPlan);
			}
		}

		return targets;
	}

	private static String _buildBnd(MigrationPlan plan, String packagePath) {
		StringBuilder sb = new StringBuilder();

		sb.append("Bundle-Name: Morphix Sync - ");
		sb.append(plan.getNamespace());
		sb.append("\n");
		sb.append("Bundle-SymbolicName: ");
		sb.append(packagePath);
		sb.append(".sync\n");
		sb.append("Bundle-Version: 1.0.0\n");
		sb.append("-dsannotations-options: inherit\n");
		sb.append("Import-Package:\\\n");
		sb.append(
			"\tcom.liferay.object.action.util;version=\"[1.0,99)\",\\\n");
		sb.append(
			"\tcom.liferay.portal.kernel.exception;version=\"[1.0,99)\"," +
				"\\\n");
		sb.append(
			"\tcom.liferay.portal.kernel.log;version=\"[1.0,99)\",\\\n");
		sb.append(
			"\tcom.liferay.portal.kernel.model;version=\"[1.0,99)\",\\\n");
		sb.append("\t*\n");

		return sb.toString();
	}

	private static String _buildGradle() {
		StringBuilder sb = new StringBuilder();

		sb.append("dependencies {\n");
		sb.append(
			"\tcompileOnly group: \"com.liferay\", name: " +
				"\"com.liferay.object.api\", version: \"default\"\n");
		sb.append(
			"\tcompileOnly group: \"com.liferay.portal\", name: " +
				"\"com.liferay.portal.kernel\", version: \"default\"\n");
		sb.append(
			"\tcompileOnly group: \"org.osgi\", name: " +
				"\"org.osgi.service.component.annotations\", version: " +
					"\"1.4.0\"\n");
		sb.append("\n");
		sb.append(
			"\t// TODO: add compileOnly dependencies on this customer's " +
				"own\n");
		sb.append(
			"\t// generated Service Builder *-api module (each listener " +
				"below\n");
		sb.append(
			"\t// extends BaseModelListener<Entity> against that " +
				"module's model\n");
		sb.append("\t// class), e.g.:\n");
		sb.append(
			"\t// compileOnly project(\":modules:<namespace>-api\")\n");
		sb.append("}\n");

		return sb.toString();
	}

	private static String _buildReadme(
		MigrationPlan plan, List<EntityMigrationPlan> targets) {

		StringBuilder sb = new StringBuilder();

		sb.append("# Morphix Sync Listeners — ");
		sb.append(plan.getNamespace());
		sb.append("\n\n");
		sb.append(
			"Generated by Morphix v1.2: `ModelListener` stubs that push " +
				"Service Builder writes into the matching Liferay Object " +
					"entry (SB \u2192 Object sync), for entities with " +
						"sync enabled or classified as **Migrate** on " +
							"Analyze.\n\n");
		sb.append("## Entities in this module\n\n");

		for (EntityMigrationPlan entityPlan : targets) {
			sb.append("- `");
			sb.append(entityPlan.getEntityName());
			sb.append("` — conflict policy: ");
			sb.append(_conflictPolicyOrDefault(entityPlan).getKey());
			sb.append("\n");
		}

		sb.append("\n## How to finish this module\n\n");
		sb.append(
			"1. Add a `compileOnly` dependency in `build.gradle` on this " +
				"customer's own generated Service Builder `*-api` module " +
					"(each listener extends `BaseModelListener<Entity>` " +
						"against that module's model class).\n");
		sb.append(
			"2. Open each `<Entity>MorphixSyncModelListener.java` and " +
				"implement the `_syncToObject(...)` TODO: upsert the " +
					"matching Object entry via `ObjectEntryLocalService`, " +
						"honoring the conflict policy listed above and in " +
							"the class Javadoc.\n");
		sb.append(
			"3. Keep the `ObjectActionThreadLocal." +
				"setSkipObjectActionExecution(true/false)` guard in " +
					"place — it stops this listener from re-triggering " +
						"the Object \u2192 SB webhook Object Action set " +
							"up by `ObjectSyncActionService`, which would " +
								"otherwise loop forever.\n");
		sb.append(
			"4. Deploy this module and restart / refresh the bundle.\n");
		sb.append(
			"5. Also see the Morphix runbook export for the matching " +
				"Object \u2192 SB webhook / Groovy Object Action sample.\n");

		return sb.toString();
	}

	private static String _buildListenerClass(
		String packagePath, EntityMigrationPlan entityPlan,
		String entityName) {

		ConflictPolicy conflictPolicy = _conflictPolicyOrDefault(entityPlan);

		StringBuilder sb = new StringBuilder();

		sb.append("package ");
		sb.append(packagePath);
		sb.append(".sync;\n\n");
		sb.append(
			"import com.liferay.object.action.util." +
				"ObjectActionThreadLocal;\n\n");
		sb.append(
			"import com.liferay.portal.kernel.exception." +
				"ModelListenerException;\n");
		sb.append("import com.liferay.portal.kernel.log.Log;\n");
		sb.append("import com.liferay.portal.kernel.log.LogFactoryUtil;\n");
		sb.append(
			"import com.liferay.portal.kernel.model.BaseModelListener;\n");
		sb.append("import com.liferay.portal.kernel.model.ModelListener;\n\n");
		sb.append("import ");
		sb.append(packagePath);
		sb.append(".model.");
		sb.append(entityName);
		sb.append(";\n\n");
		sb.append("import org.osgi.service.component.annotations.Component;");
		sb.append("\n\n");
		sb.append("/**\n");
		sb.append(" * Morphix v1.2 SB \u2192 Object sync stub for \"");
		sb.append(entityName);
		sb.append("\".\n");
		sb.append(" *\n");
		sb.append(" * <p>TODO before deploying:</p>\n");
		sb.append(" * <ol>\n");
		sb.append(
			" *   <li>Add a {@code compileOnly} dependency on this " +
				"customer's own\n");
		sb.append(
			" *       {@code *-api} module that declares {@code ");
		sb.append(entityName);
		sb.append("} (see the module\n");
		sb.append(" *       {@code README.md}).</li>\n");
		sb.append(
			" *   <li>Implement {@code _syncToObject(...)} below to " +
				"upsert the\n");
		sb.append(
			" *       matching Object entry, honoring the conflict " +
				"policy.</li>\n");
		sb.append(" * </ol>\n");
		sb.append(" *\n");
		sb.append(" * <p>Conflict policy (from Analyze): <b>");
		sb.append(conflictPolicy.getKey());
		sb.append("</b> \u2014 ");
		sb.append(conflictPolicy.getDescription());
		sb.append(".</p>\n");
		sb.append(" *\n");
		sb.append(
			" * <p>Recursion guard: every write this listener makes must " +
				"be wrapped\n");
		sb.append(
			" * with {@code ObjectActionThreadLocal." +
				"setSkipObjectActionExecution(true)} /\n");
		sb.append(
			" * {@code (false)} so that the Object Action \u2192 " +
				"ModelListener \u2192 Object\n");
		sb.append(
			" * Action loop (Object \u2194 SB sync) cannot re-trigger " +
				"itself\n");
		sb.append(" * indefinitely.</p>\n");
		sb.append(" */\n");
		sb.append("@Component(service = ModelListener.class)\n");
		sb.append("public class ");
		sb.append(entityName);
		sb.append("MorphixSyncModelListener\n");
		sb.append("\textends BaseModelListener<");
		sb.append(entityName);
		sb.append("> {\n\n");
		sb.append("\t@Override\n");
		sb.append("\tpublic void onAfterCreate(");
		sb.append(entityName);
		sb.append(" model)\n");
		sb.append("\t\tthrows ModelListenerException {\n\n");
		sb.append("\t\t_syncToObject(model, \"create\");\n");
		sb.append("\t}\n\n");
		sb.append("\t@Override\n");
		sb.append("\tpublic void onAfterRemove(");
		sb.append(entityName);
		sb.append(" model)\n");
		sb.append("\t\tthrows ModelListenerException {\n\n");
		sb.append("\t\t_syncToObject(model, \"remove\");\n");
		sb.append("\t}\n\n");
		sb.append("\t@Override\n");
		sb.append("\tpublic void onAfterUpdate(\n");
		sb.append("\t\t\t");
		sb.append(entityName);
		sb.append(" originalModel, ");
		sb.append(entityName);
		sb.append(" model)\n");
		sb.append("\t\tthrows ModelListenerException {\n\n");
		sb.append("\t\t_syncToObject(model, \"update\");\n");
		sb.append("\t}\n\n");
		sb.append("\tprivate void _syncToObject(");
		sb.append(entityName);
		sb.append(" model, String event) {\n");
		sb.append(
			"\t\tif (ObjectActionThreadLocal.isSkipObjectActionExecution())");
		sb.append(" {\n\n");
		sb.append(
			"\t\t\t// Recursion guard: this write originated from the " +
				"Object \u2192\n");
		sb.append(
			"\t\t\t// SB webhook Object Action — do not sync it back " +
				"into the\n");
		sb.append("\t\t\t// Object entry.\n\n");
		sb.append("\t\t\treturn;\n");
		sb.append("\t\t}\n\n");
		sb.append("\t\ttry {\n");
		sb.append(
			"\t\t\tObjectActionThreadLocal." +
				"setSkipObjectActionExecution(true);\n\n");
		sb.append(
			"\t\t\t// TODO: upsert the matching Object entry for ");
		sb.append(entityName);
		sb.append(" (by\n");
		sb.append(
			"\t\t\t// external reference code = this row's primary key) " +
				"via\n");
		sb.append(
			"\t\t\t// ObjectEntryLocalService.addOrUpdateObjectEntry(...)" +
				", applying\n");
		sb.append("\t\t\t// the ");
		sb.append(conflictPolicy.getKey());
		sb.append(" conflict policy documented above.\n\n");
		sb.append("\t\t\tthrow new UnsupportedOperationException(\n");
		sb.append("\t\t\t\t\"TODO: implement \" + model.getClass(\n");
		sb.append(
			"\t\t\t\t).getSimpleName() + \" \" + event + \" -> Object " +
				"entry sync\");\n");
		sb.append("\t\t}\n");
		sb.append("\t\tfinally {\n");
		sb.append(
			"\t\t\tObjectActionThreadLocal." +
				"setSkipObjectActionExecution(false);\n");
		sb.append("\t\t}\n");
		sb.append("\t}\n\n");
		sb.append("\tprivate static final Log _log = LogFactoryUtil.getLog(");
		sb.append(entityName);
		sb.append("MorphixSyncModelListener.class);\n\n");
		sb.append("}\n");

		return sb.toString();
	}

	private static ConflictPolicy _conflictPolicyOrDefault(
		EntityMigrationPlan entityPlan) {

		ConflictPolicy conflictPolicy = entityPlan.getConflictPolicy();

		if (conflictPolicy == null) {
			return ConflictPolicy.OBJECT_WINS;
		}

		return conflictPolicy;
	}

	/**
	 * Reduces an entity name to a safe Java identifier / class name
	 * fragment: letters and digits only, first letter uppercased.
	 */
	private static String _sanitizeEntityName(String rawEntityName) {
		if (Validator.isNull(rawEntityName)) {
			return "MorphixEntity";
		}

		StringBuilder sb = new StringBuilder(rawEntityName.length());

		for (char c : rawEntityName.toCharArray()) {
			if (Character.isLetterOrDigit(c)) {
				sb.append(c);
			}
		}

		String name = sb.toString();

		if (Validator.isNull(name)) {
			return "MorphixEntity";
		}

		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	private static void _writeEntry(
			ZipOutputStream zipOutputStream, String entryName,
			String content)
		throws Exception {

		zipOutputStream.putNextEntry(new ZipEntry(entryName));
		zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
		zipOutputStream.closeEntry();
	}

	private ModelListenerStubGenerator() {
	}

}
