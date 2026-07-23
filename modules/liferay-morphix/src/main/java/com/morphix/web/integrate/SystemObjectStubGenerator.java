package com.morphix.web.integrate;

import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;

import java.io.ByteArrayOutputStream;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Morphix v1.2: generates a downloadable ZIP of {@code
 * SystemObjectDefinitionManager} stub source for entities classified as
 * {@link EntityMigrationMode#INTEGRATE} on Analyze.
 *
 * <p>Rather than one throwaway Gradle module per entity, every stub in the
 * ZIP is packaged into a single shared OSGi module ({@code
 * morphix-integrate-<namespace>}) with one {@code bnd.bnd} / {@code
 * build.gradle} / {@code README.md} at its root — a real, buildable Liferay
 * workspace module the customer can drop in and compile once they add a
 * {@code compileOnly} dependency on their own generated Service Builder
 * {@code *-api} / {@code *-service} modules.</p>
 *
 * <p>The generated classes are a starting point only: every data-access
 * method throws {@link UnsupportedOperationException} with a {@code TODO}
 * until the customer wires it up to their own {@code LocalService}.</p>
 */
public final class SystemObjectStubGenerator {

	public static byte[] generateZip(MigrationPlan plan) throws Exception {
		List<EntityMigrationPlan> targets = _selectTargets(plan);

		String moduleName = "morphix-integrate-" + plan.getNamespace();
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
						packagePath.replace('.', '/') +
							"/object/system/" + entityName +
								"SystemObjectDefinitionManager.java";

				_writeEntry(
					zipOutputStream, entryPath,
					_buildStubClass(packagePath, entityPlan, entityName));
			}
		}

		return byteArrayOutputStream.toByteArray();
	}

	/**
	 * INTEGRATE entities take priority. If none are INTEGRATE, MIGRATE
	 * entities are used instead so the customer still gets sample stubs to
	 * review (e.g. right after Discover, before Analyze classification).
	 */
	private static List<EntityMigrationPlan> _selectTargets(
		MigrationPlan plan) {

		List<EntityMigrationPlan> integrateEntityPlans = new ArrayList<>();
		List<EntityMigrationPlan> migrateEntityPlans = new ArrayList<>();

		for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
			EntityMigrationMode mode = entityPlan.getMode();

			if (mode == EntityMigrationMode.INTEGRATE) {
				integrateEntityPlans.add(entityPlan);
			}
			else if (mode == EntityMigrationMode.MIGRATE) {
				migrateEntityPlans.add(entityPlan);
			}
		}

		if (!integrateEntityPlans.isEmpty()) {
			return integrateEntityPlans;
		}

		return migrateEntityPlans;
	}

	private static String _buildBnd(MigrationPlan plan, String packagePath) {
		StringBuilder sb = new StringBuilder();

		sb.append("Bundle-Name: Morphix Integrate - ");
		sb.append(plan.getNamespace());
		sb.append("\n");
		sb.append("Bundle-SymbolicName: ");
		sb.append(packagePath);
		sb.append(".integrate\n");
		sb.append("Bundle-Version: 1.0.0\n");
		sb.append("-dsannotations-options: inherit\n");
		sb.append("Import-Package:\\\n");
		sb.append("\tcom.liferay.object.model;version=\"[1.0,99)\",\\\n");
		sb.append("\tcom.liferay.object.service;version=\"[1.0,99)\",\\\n");
		sb.append("\tcom.liferay.object.system;version=\"[1.0,99)\",\\\n");
		sb.append(
			"\tcom.liferay.petra.sql.dsl;version=\"[1.0,99)\",\\\n");
		sb.append(
			"\tcom.liferay.portal.kernel.exception;version=\"[1.0,99)\"," +
				"\\\n");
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
			"\t// TODO: Morphix cannot see this customer's own Service " +
				"Builder\n");
		sb.append(
			"\t// modules from its workspace — add compileOnly " +
				"dependencies on\n");
		sb.append("\t// the *-api and *-service modules here, e.g.:\n");
		sb.append(
			"\t// compileOnly project(\":modules:<namespace>-api\")\n");
		sb.append(
			"\t// compileOnly project(\":modules:<namespace>-service\")\n");
		sb.append("}\n");

		return sb.toString();
	}

	private static String _buildReadme(
		MigrationPlan plan, List<EntityMigrationPlan> targets) {

		StringBuilder sb = new StringBuilder();

		sb.append("# Morphix Integrate Stubs — ");
		sb.append(plan.getNamespace());
		sb.append("\n\n");
		sb.append(
			"Generated by Morphix v1.2 for entities classified as " +
				"**Integrate as system object** on Analyze (falls back to " +
					"**Migrate** entities as samples when no entity is " +
						"marked Integrate yet).\n\n");
		sb.append(
			"A `SystemObjectDefinitionManager` tells Liferay Objects " +
				"about a model that stays in Service Builder, so it can " +
					"still be used in Object relationships, Object " +
						"Actions, and headless REST — without copying its " +
							"data into a new Object table.\n\n");
		sb.append("## Entities in this module\n\n");

		for (EntityMigrationPlan entityPlan : targets) {
			sb.append("- `");
			sb.append(entityPlan.getEntityName());
			sb.append("` (scope: ");
			sb.append(_scopeOrDefault(entityPlan));
			sb.append(")\n");
		}

		sb.append("\n## How to finish this module\n\n");
		sb.append(
			"1. Add `compileOnly` dependencies in `build.gradle` on this " +
				"customer's own generated Service Builder `*-api` and " +
					"`*-service` modules (Morphix cannot see them from " +
						"its own workspace).\n");
		sb.append(
			"2. Open each `<Entity>SystemObjectDefinitionManager.java` " +
				"and replace every `UnsupportedOperationException` with " +
					"real calls to the matching `<Entity>LocalService` / " +
						"`<Entity>Service`.\n");
		sb.append(
			"3. Replace `getTable()` and `getPrimaryKeyColumn()` with the " +
				"generated `<Entity>Table.INSTANCE` from the `*-service` " +
					"module.\n");
		sb.append(
			"4. Deploy this module (copy the built `.jar` to `deploy/`, " +
				"or `blade deploy`) and restart / refresh the bundle so " +
					"`SystemObjectDefinitionManagerRegistry` picks it " +
						"up.\n");
		sb.append(
			"5. Confirm in the Objects admin UI that each entity now " +
				"shows up as a **System Object**.\n");

		return sb.toString();
	}

	private static String _buildStubClass(
		String packagePath, EntityMigrationPlan entityPlan,
		String entityName) {

		String scope = _scopeOrDefault(entityPlan);
		String erc = "MORPHIX_" + entityName.toUpperCase(Locale.ROOT);

		StringBuilder sb = new StringBuilder();

		sb.append("package ");
		sb.append(packagePath);
		sb.append(".object.system;\n\n");
		sb.append("import com.liferay.object.model.ObjectField;\n");
		sb.append(
			"import com.liferay.object.system." +
				"BaseSystemObjectDefinitionManager;\n");
		sb.append(
			"import com.liferay.object.system.JaxRsApplicationDescriptor;" +
				"\n");
		sb.append(
			"import com.liferay.object.system." +
				"SystemObjectDefinitionManager;\n\n");
		sb.append("import com.liferay.petra.sql.dsl.Column;\n");
		sb.append("import com.liferay.petra.sql.dsl.Table;\n\n");
		sb.append(
			"import com.liferay.portal.kernel.exception.PortalException;" +
				"\n");
		sb.append("import com.liferay.portal.kernel.model.BaseModel;\n");
		sb.append("import com.liferay.portal.kernel.model.User;\n\n");
		sb.append("import java.util.List;\n");
		sb.append("import java.util.Map;\n\n");
		sb.append("import org.osgi.service.component.annotations.Component;");
		sb.append("\n\n");
		sb.append("/**\n");
		sb.append(" * Morphix v1.2 INTEGRATE stub for \"");
		sb.append(entityName);
		sb.append("\".\n");
		sb.append(" *\n");
		sb.append(
			" * <p>Generated by Morphix — this class is a STARTING POINT, " +
				"not a\n");
		sb.append(
			" * finished integration. \"");
		sb.append(entityName);
		sb.append(
			"\" was classified as INTEGRATE, meaning\n");
		sb.append(
			" * it stays in Service Builder and is exposed to Liferay " +
				"Objects\n");
		sb.append(
			" * (relationships, Object Actions, headless REST) as a " +
				"<em>system</em>\n");
		sb.append(
			" * Object rather than being migrated into a new Object " +
				"table.</p>\n");
		sb.append(" *\n");
		sb.append(" * <p>TODO before deploying:</p>\n");
		sb.append(" * <ol>\n");
		sb.append(
			" *   <li>Add a {@code compileOnly} dependency on this " +
				"module's own\n");
		sb.append(
			" *       {@code *-api} / {@code *-service} Gradle modules " +
				"(see the\n");
		sb.append(" *       module {@code README.md}).</li>\n");
		sb.append(
			" *   <li>Replace every {@link UnsupportedOperationException} " +
				"below with\n");
		sb.append(
			" *       real calls to the generated {@code ");
		sb.append(entityName);
		sb.append("LocalService}.</li>\n");
		sb.append(
			" *   <li>Replace {@link #getTable()} / " +
				"{@link #getPrimaryKeyColumn()} with\n");
		sb.append(
			" *       {@code ");
		sb.append(entityName);
		sb.append(
			"Table.INSTANCE} from the generated {@code *-service}\n");
		sb.append(" *       module.</li>\n");
		sb.append(" * </ol>\n");
		sb.append(" */\n");
		sb.append("@Component(service = SystemObjectDefinitionManager.class)");
		sb.append("\n");
		sb.append("public class ");
		sb.append(entityName);
		sb.append("SystemObjectDefinitionManager\n");
		sb.append("\textends BaseSystemObjectDefinitionManager {\n\n");

		_appendThrowingMethod(
			sb, "long", "addBaseModel",
			"boolean checkPermissions, User user, Map<String, Object> " +
				"values",
			"throws Exception", entityName,
			"call " + entityName +
				"LocalService.add" + entityName + "(...) and return the " +
					"new primary key");
		_appendThrowingMethod(
			sb, "BaseModel<?>", "deleteBaseModel", "BaseModel<?> baseModel",
			"throws PortalException", entityName,
			"call " + entityName + "LocalService.delete" + entityName +
				"(...)");
		_appendThrowingMethod(
			sb, "BaseModel<?>", "fetchBaseModelByExternalReferenceCode",
			"String externalReferenceCode, long companyId", null,
			entityName,
			"call " + entityName +
				"LocalService.fetch" + entityName +
					"ByExternalReferenceCode(...)");
		_appendThrowingMethod(
			sb, "BaseModel<?>", "getBaseModelByExternalReferenceCode",
			"String externalReferenceCode, long companyId",
			"throws PortalException", entityName,
			"call " + entityName +
				"LocalService.get" + entityName +
					"ByExternalReferenceCode(...)");
		_appendThrowingMethod(
			sb, "String", "getBaseModelExternalReferenceCode",
			"long primaryKey", "throws PortalException", entityName,
			"call " + entityName + "LocalService.get" + entityName +
				"(primaryKey) and return its external reference code");

		sb.append("\t@Override\n");
		sb.append("\tpublic String getExternalReferenceCode() {\n");
		sb.append("\t\treturn \"");
		sb.append(erc);
		sb.append("\";\n");
		sb.append("\t}\n\n");

		_appendThrowingMethod(
			sb, "JaxRsApplicationDescriptor", "getJaxRsApplicationDescriptor",
			"", null, entityName,
			"point at this customer's own headless module, or remove " +
				"this override to fall back to the default REST context");
		_appendThrowingMethod(
			sb, "Class<?>", "getModelClass", "", null, entityName,
			"return " + entityName + ".class from the *-api module");

		sb.append("\t@Override\n");
		sb.append("\tpublic String getName() {\n");
		sb.append("\t\treturn \"");
		sb.append(entityName);
		sb.append("\";\n");
		sb.append("\t}\n\n");

		_appendThrowingMethod(
			sb, "List<ObjectField>", "getObjectFields", "", null, entityName,
			"describe " + entityName +
				"'s Service Builder columns as system ObjectFields (see " +
					"Liferay's AccountEntrySystemObjectDefinitionManager " +
						"for a worked TextObjectFieldBuilder example)");
		_appendThrowingMethod(
			sb, "Column<?, Long>", "getPrimaryKeyColumn", "", null,
			entityName,
			"return " + entityName +
				"Table.INSTANCE.<primary key column> from the generated " +
					"*-service module");

		sb.append("\t@Override\n");
		sb.append("\tpublic String getScope() {\n");
		sb.append("\t\treturn \"");
		sb.append(scope);
		sb.append("\";\n");
		sb.append("\t}\n\n");

		_appendThrowingMethod(
			sb, "Table", "getTable", "", null, entityName,
			"return " + entityName +
				"Table.INSTANCE from the generated *-service module");
		_appendThrowingMethod(
			sb, "int", "getVersion", "", null, entityName,
			"return the current version of this system Object's field " +
				"contract, starting at 1");
		_appendThrowingMethod(
			sb, "void", "updateBaseModel",
			"long primaryKey, User user, Map<String, Object> values",
			"throws Exception", entityName,
			"call " + entityName + "LocalService.update" + entityName +
				"(...)");

		sb.append("}\n");

		return sb.toString();
	}

	private static void _appendThrowingMethod(
		StringBuilder sb, String returnType, String methodName,
		String parameters, String throwsClause, String entityName,
		String todo) {

		sb.append("\t@Override\n");
		sb.append("\tpublic ");
		sb.append(returnType);
		sb.append(" ");
		sb.append(methodName);
		sb.append("(");
		sb.append(parameters);
		sb.append(")");

		if (Validator.isNotNull(throwsClause)) {
			sb.append("\n\t\t");
			sb.append(throwsClause);
		}

		sb.append(" {\n\n");
		sb.append("\t\t// TODO: ");
		sb.append(todo);
		sb.append(".\n");
		sb.append("\t\tthrow new UnsupportedOperationException(\n");
		sb.append("\t\t\t\"TODO: implement ");
		sb.append(methodName);
		sb.append("() for ");
		sb.append(entityName);
		sb.append("\");\n");
		sb.append("\t}\n\n");
	}

	private static String _scopeOrDefault(EntityMigrationPlan entityPlan) {
		String scope = entityPlan.getScope();

		if (Validator.isNull(scope)) {
			return "company";
		}

		return scope;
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

	private SystemObjectStubGenerator() {
	}

}
