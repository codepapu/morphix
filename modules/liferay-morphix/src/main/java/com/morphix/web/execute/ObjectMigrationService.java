package com.morphix.web.execute;

import com.liferay.list.type.model.ListTypeDefinition;
import com.liferay.list.type.model.ListTypeEntry;
import com.liferay.list.type.service.ListTypeDefinitionLocalService;
import com.liferay.list.type.service.ListTypeEntryLocalService;
import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.object.constants.ObjectFieldConstants;
import com.liferay.object.constants.ObjectRelationshipConstants;
import com.liferay.object.field.util.ObjectFieldUtil;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.model.ObjectField;
import com.liferay.object.model.ObjectFolder;
import com.liferay.object.model.ObjectLayoutTab;
import com.liferay.object.model.ObjectRelationship;
import com.liferay.object.model.ObjectViewColumn;
import com.liferay.object.model.ObjectViewFilterColumn;
import com.liferay.object.model.ObjectViewSortColumn;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.service.ObjectFieldLocalService;
import com.liferay.object.service.ObjectFolderLocalService;
import com.liferay.object.service.ObjectLayoutLocalService;
import com.liferay.object.service.ObjectRelationshipLocalService;
import com.liferay.object.service.ObjectViewLocalService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.constants.FriendlyURLResolverConstants;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.AnalyzeService;
import com.morphix.web.analyze.EntityMigrationMode;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.analyze.RelationshipMapping;
import com.morphix.web.analyze.TypeMappingEngine;

import java.io.Serializable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * OSGi service that creates Liferay Object definitions and migrates data.
 * Only registers when com.liferay.object.api is deployed.
 *
 * API signatures are for DXP 2026.Q2.
 *
 * Morphix v1.1: adds Picklist (ListTypeDefinition) creation, Object
 * relationships (1-1, 1-N, N-N), scope-aware definitions, Object layout/view
 * scaffolding, and relationship-aware data migration (topological ordering,
 * FK resolution, many-to-many mapping table transfer).
 */
@Component(immediate = true, service = ObjectMigrationService.class)
public class ObjectMigrationService {

	/**
	 * Creates object definitions (and publishes) for all entities in the plan.
	 *
	 * @param existingMode "skip" = skip existing definitions, "abort" = throw
	 * @param objectFolderId existing folder id (&gt; 0), or 0 to create
	 * @param newFolderName letters/digits only when creating; blank uses Morphix{namespace}
	 */
	public void createObjects(
			MigrationPlan migrationPlan, long userId, long companyId,
			String existingMode, long objectFolderId, String newFolderName,
			MorphixJob job)
		throws Exception {

		ServiceContext serviceContext = _buildServiceContext(companyId, userId);

		ObjectFolder objectFolder = _resolveFolder(
			objectFolderId, newFolderName, migrationPlan.getNamespace(),
			userId, companyId, serviceContext);

		long resolvedFolderId = objectFolder.getObjectFolderId();

		_ensurePicklistDefinitions(
			migrationPlan, userId, companyId, serviceContext, job);

		int readyCount = 0;
		int migrateEntityCount = 0;

		for (EntityMigrationPlan entityPlan :
				migrationPlan.getMutableEntityPlans()) {

			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			if (!entityPlan.getMode().isCreateObjects()) {
				_log.info(
					"Skipping create for " + entityPlan.getEntityName() +
						" (mode=" + entityPlan.getMode().getKey() + ")");

				continue;
			}

			migrateEntityCount++;

			try {
				_createEntityDefinition(
					entityPlan, userId, companyId, resolvedFolderId,
					existingMode, serviceContext);

				if (entityPlan.getObjectDefinitionId() > 0) {
					readyCount++;
				}
			}
			catch (Exception exception) {
				job.incrementFailed();
				job.addQuarantineEntry(
					entityPlan.getEntityName(), "create",
					exception.getMessage());

				if ("abort".equals(existingMode)) {
					throw exception;
				}

				_log.warn(
					"Skipping entity " + entityPlan.getEntityName() + ": " +
						exception.getMessage());
			}
		}

		if ((migrateEntityCount > 0) && (readyCount <= 0)) {
			throw new IllegalStateException(
				"No Object definitions were created. Check server logs " +
					"and Object folder permissions.");
		}

		if (readyCount > 0) {
			_createRelationships(migrationPlan, userId, job);

			if (migrationPlan.isScaffoldLayouts()) {
				_scaffoldLayouts(migrationPlan, userId);
			}
		}
	}

	/**
	 * Lists Object folders for the company (for Execute UI).
	 */
	public List<ObjectFolder> listObjectFolders(long companyId) {
		try {
			List<ObjectFolder> all = _objectFolderLocalService.getObjectFolders(
				com.liferay.portal.kernel.dao.orm.QueryUtil.ALL_POS,
				com.liferay.portal.kernel.dao.orm.QueryUtil.ALL_POS);

			List<ObjectFolder> filtered = new ArrayList<>();

			for (ObjectFolder objectFolder : all) {
				if (objectFolder.getCompanyId() == companyId) {
					filtered.add(objectFolder);
				}
			}

			filtered.sort(
				(a, b) -> a.getName().compareToIgnoreCase(b.getName()));

			return filtered;
		}
		catch (Exception exception) {
			_log.warn("Unable to list object folders", exception);

			return Collections.emptyList();
		}
	}

	/**
	 * Sanitizes a folder name to letters+digits only (max 41), per Objects API.
	 */
	public static String sanitizeFolderName(String raw) {
		if (Validator.isNull(raw)) {
			return "Morphix";
		}

		StringBuilder sb = new StringBuilder(raw.length());

		for (char c : raw.toCharArray()) {
			if (Validator.isChar(c) || Validator.isDigit(c)) {
				sb.append(c);
			}
		}

		String name = sb.toString();

		if (Validator.isNull(name)) {
			name = "Morphix";
		}

		if (name.length() > 41) {
			name = name.substring(0, 41);
		}

		return name;
	}

	public static String defaultFolderName(String namespace) {
		return sanitizeFolderName("Morphix" + GetterUtil.getString(namespace));
	}

	/**
	 * Fills missing REST context paths on the plan from live Object definitions.
	 */
	public void enrichRestContextPaths(MigrationPlan migrationPlan) {
		if (migrationPlan == null) {
			return;
		}

		for (EntityMigrationPlan entityPlan :
				migrationPlan.getMutableEntityPlans()) {

			if (Validator.isNotNull(entityPlan.getRestContextPath())) {
				continue;
			}

			long objectDefinitionId = entityPlan.getObjectDefinitionId();

			if (objectDefinitionId <= 0) {
				continue;
			}

			try {
				ObjectDefinition objectDefinition =
					_objectDefinitionLocalService.fetchObjectDefinition(
						objectDefinitionId);

				if (objectDefinition != null) {
					_setRestContextPath(entityPlan, objectDefinition);
				}
			}
			catch (Exception exception) {
				_log.debug(
					"Unable to enrich REST path for " +
						entityPlan.getEntityName(),
					exception);
			}
		}
	}

	/**
	 * Migrates data from SB tables to Object entries via JDBC + addObjectEntry.
	 *
	 * Entities are migrated in topological order (relationship parents
	 * before children) so that foreign keys can be resolved to Object entry
	 * ids as rows are inserted. Many-to-many mapping tables are migrated in
	 * a final pass once every entity has been processed.
	 */
	public void migrateData(
		MigrationPlan migrationPlan, long userId, long companyId,
		int batchSize, MorphixJob job) {

		ServiceContext serviceContext = _buildServiceContext(companyId, userId);

		Map<String, Long> legacyKeyToEntryId = new HashMap<>();

		List<EntityMigrationPlan> orderedEntityPlans =
			_orderEntitiesForMigration(migrationPlan);

		for (EntityMigrationPlan entityPlan : orderedEntityPlans) {
			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			if (!entityPlan.getMode().isMigrateData()) {
				_log.info(
					"Skipping migrate for " + entityPlan.getEntityName() +
						" (mode=" + entityPlan.getMode().getKey() + ")");

				continue;
			}

			long objectDefinitionId = entityPlan.getObjectDefinitionId();

			if (objectDefinitionId <= 0) {
				_log.warn(
					"Skipping migrate for " + entityPlan.getEntityName() +
						" — no objectDefinitionId set");

				continue;
			}

			_migrateEntityData(
				entityPlan, objectDefinitionId, userId, batchSize, job,
				serviceContext, migrationPlan, legacyKeyToEntryId);
		}

		if (job.getStatus() != MorphixJob.Status.FAILED) {
			_migrateManyToManyRelationships(
				migrationPlan, userId, job, serviceContext,
				legacyKeyToEntryId);
		}
	}

	private ServiceContext _buildServiceContext(long companyId, long userId) {
		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(companyId);
		serviceContext.setUserId(userId);

		return serviceContext;
	}

	// ***** Picklist (ListTypeDefinition) support ***** //

	/**
	 * Creates a ListTypeDefinition (with default entries) for every
	 * non-skipped picklist field across the whole plan, before any Object
	 * definition is created — the definitions reference the resulting
	 * listTypeDefinitionId at field-creation time.
	 */
	private void _ensurePicklistDefinitions(
		MigrationPlan migrationPlan, long userId, long companyId,
		ServiceContext serviceContext, MorphixJob job) {

		for (EntityMigrationPlan entityPlan :
				migrationPlan.getMutableEntityPlans()) {

			if (entityPlan.getMode() != EntityMigrationMode.MIGRATE) {
				continue;
			}

			for (FieldMapping fieldMapping :
					entityPlan.getMutableFieldMappings()) {

				if (!fieldMapping.isPicklist() || fieldMapping.isSkip()) {
					continue;
				}

				try {
					long listTypeDefinitionId = _ensurePicklistDefinition(
						migrationPlan.getNamespace(),
						entityPlan.getEntityName(), fieldMapping, userId,
						companyId, serviceContext);

					fieldMapping.setListTypeDefinitionId(
						listTypeDefinitionId);
				}
				catch (Exception exception) {
					job.incrementFailed();
					job.addQuarantineEntry(
						entityPlan.getEntityName(),
						"picklist:" + fieldMapping.getColumnName(),
						exception.getMessage());

					_log.warn(
						"Unable to create picklist for " +
							entityPlan.getEntityName() + "." +
								fieldMapping.getColumnName() + ": " +
									exception.getMessage(),
						exception);

					// Field can no longer be created as a Picklist —
					// skip it rather than fail the whole entity.
					fieldMapping.setSkip(true);
				}
			}
		}
	}

	private long _ensurePicklistDefinition(
			String namespace, String entityName, FieldMapping fieldMapping,
			long userId, long companyId, ServiceContext serviceContext)
		throws Exception {

		String erc = _buildPicklistErc(
			namespace, entityName, fieldMapping.getColumnName());

		ListTypeDefinition existing = null;

		try {
			existing =
				_listTypeDefinitionLocalService.
					fetchListTypeDefinitionByExternalReferenceCode(
						erc, companyId);
		}
		catch (Exception exception) {
			_log.debug(
				"fetchListTypeDefinitionByERC not available or error",
				exception);
		}

		if (existing != null) {
			return existing.getListTypeDefinitionId();
		}

		Locale defaultLocale = LocaleUtil.getDefault();

		Map<Locale, String> nameMap = new HashMap<>();

		nameMap.put(
			defaultLocale, _toLabel(fieldMapping.getObjectFieldName()));

		ListTypeDefinition listTypeDefinition =
			_listTypeDefinitionLocalService.addListTypeDefinition(
				erc, userId, nameMap, false, new ArrayList<ListTypeEntry>(),
				serviceContext);

		long listTypeDefinitionId =
			listTypeDefinition.getListTypeDefinitionId();

		for (Map.Entry<String, String> defaultEntry :
				_DEFAULT_PICKLIST_ENTRIES.entrySet()) {

			Map<Locale, String> entryNameMap = new HashMap<>();

			entryNameMap.put(defaultLocale, defaultEntry.getValue());

			_listTypeEntryLocalService.addListTypeEntry(
				null, userId, listTypeDefinitionId, defaultEntry.getKey(),
				entryNameMap, false);
		}

		return listTypeDefinitionId;
	}

	private String _buildPicklistErc(
		String namespace, String entityName, String fieldName) {

		String erc =
			"morphix-picklist-" +
				GetterUtil.getString(namespace).toLowerCase() + "-" +
					GetterUtil.getString(entityName).toLowerCase() + "-" +
						GetterUtil.getString(fieldName).toLowerCase();

		if (erc.length() > 75) {
			erc = erc.substring(0, 75);
		}

		return erc;
	}

	// ***** Object definition creation ***** //

	private void _createEntityDefinition(
			EntityMigrationPlan entityPlan, long userId, long companyId,
			long objectFolderId, String existingMode,
			ServiceContext serviceContext)
		throws Exception {

		String objectName = entityPlan.getObjectDefinitionName();
		String objectErc = entityPlan.getObjectDefinitionErc();

		assertCreatableFields(entityPlan);

		List<ObjectField> objectFields = _buildObjectFields(entityPlan, userId);

		ObjectDefinition existing = null;

		try {
			existing =
				_objectDefinitionLocalService.
					fetchObjectDefinitionByExternalReferenceCode(
						objectErc, companyId);
		}
		catch (Exception exception) {
			_log.debug("fetchByERC not available or error", exception);
		}

		if (existing != null) {
			if ("abort".equals(existingMode)) {
				throw new IllegalStateException(
					"Object definition already exists: " + objectName);
			}

			entityPlan.setObjectDefinitionId(
				existing.getObjectDefinitionId());

			if (existing.isApproved()) {
				_log.info(
					"Object definition already published, reusing: " +
						objectName);

				_setRestContextPath(entityPlan, existing);

				return;
			}

			_log.info(
				"Finishing draft Object definition: " + objectName +
					" (id=" + existing.getObjectDefinitionId() + ")");

			_ensureCustomFields(
				existing.getObjectDefinitionId(), objectFields, userId);
			_publishAndBind(entityPlan, userId, existing.getObjectDefinitionId());

			return;
		}

		Locale defaultLocale = LocaleUtil.getDefault();

		Map<Locale, String> labelMap = new HashMap<>();

		labelMap.put(defaultLocale, objectName);

		Map<Locale, String> pluralLabelMap = new HashMap<>();

		pluralLabelMap.put(defaultLocale, objectName + "s");

		String scope = entityPlan.getScope();

		if (Validator.isNull(scope)) {
			scope = ObjectDefinitionConstants.SCOPE_COMPANY;
		}

		// Pass fields at create time (required before publish).
		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.addCustomObjectDefinition(
				objectErc, userId, objectFolderId, null, true, false, true,
				false, true, false, false, false, false,
				FriendlyURLResolverConstants.URL_SEPARATOR_Y_OBJECT_ENTRY,
				labelMap, objectName, null, null, pluralLabelMap, true,
				scope, ObjectDefinitionConstants.STORAGE_TYPE_DEFAULT,
				new ArrayList<>(), objectFields, new ArrayList<>(),
				serviceContext);

		long objectDefinitionId = objectDefinition.getObjectDefinitionId();

		entityPlan.setObjectDefinitionId(objectDefinitionId);

		_publishAndBind(entityPlan, userId, objectDefinitionId);

		_log.info(
			"Created and published Object definition: " + objectName +
				" (id=" + objectDefinitionId + ", fields=" +
					objectFields.size() + ", scope=" + scope + ")");
	}

	private void _publishAndBind(
			EntityMigrationPlan entityPlan, long userId,
			long objectDefinitionId)
		throws Exception {

		_objectDefinitionLocalService.publishCustomObjectDefinition(
			userId, objectDefinitionId);

		ObjectDefinition published =
			_objectDefinitionLocalService.fetchObjectDefinition(
				objectDefinitionId);

		if (published == null) {
			throw new IllegalStateException(
				"Object definition " + objectDefinitionId +
					" missing after publish");
		}

		if (!published.isApproved()) {
			throw new IllegalStateException(
				"Object definition " + published.getName() +
					" is still draft after publish");
		}

		_setRestContextPath(entityPlan, published);
	}

	private void _ensureCustomFields(
			long objectDefinitionId, List<ObjectField> desiredFields,
			long userId)
		throws Exception {

		List<ObjectField> existingFields =
			_objectFieldLocalService.getObjectFields(objectDefinitionId);

		Set<String> existingNames = new HashSet<>();

		boolean hasNonMetadata = false;

		for (ObjectField existingField : existingFields) {
			existingNames.add(
				String.valueOf(existingField.getName()).toLowerCase());

			if (!existingField.isMetadata()) {
				hasNonMetadata = true;
			}
		}

		for (ObjectField desiredField : desiredFields) {
			String name = desiredField.getName();

			if ((name == null) ||
				existingNames.contains(name.toLowerCase())) {

				continue;
			}

			_objectFieldLocalService.addCustomObjectField(
				desiredField.getExternalReferenceCode(), userId,
				desiredField.getListTypeDefinitionId(), objectDefinitionId,
				desiredField.getBusinessType(), desiredField.getDBType(),
				desiredField.isIndexed(), desiredField.isIndexedAsKeyword(),
				GetterUtil.getString(desiredField.getIndexedLanguageId()),
				desiredField.getLabelMap(), desiredField.isLocalized(), name,
				GetterUtil.getString(
					desiredField.getReadOnly(),
					ObjectFieldConstants.READ_ONLY_FALSE),
				GetterUtil.getString(
					desiredField.getReadOnlyConditionExpression()),
				desiredField.isRequired(), desiredField.isState(),
				desiredField.getObjectFieldSettings());

			hasNonMetadata = true;
		}

		if (!hasNonMetadata) {
			throw new IllegalStateException(
				"Draft Object definition " + objectDefinitionId +
					" still has no custom fields to publish");
		}
	}

	private List<ObjectField> _buildObjectFields(
		EntityMigrationPlan entityPlan, long userId) {

		List<ObjectField> objectFields = new ArrayList<>();

		for (FieldMapping fieldMapping : entityPlan.getFieldMappings()) {
			if (!_isCreatableField(fieldMapping)) {
				continue;
			}

			String fieldName = AnalyzeService.sanitizeFieldName(
				fieldMapping.getObjectFieldName());

			// Safety net for plans analyzed before reserved-name rename
			// (e.g. SB column "status" still mapped to Object field "status").
			if (!fieldName.equals(fieldMapping.getObjectFieldName())) {
				_log.info(
					"Renaming reserved Object field '" +
						fieldMapping.getObjectFieldName() + "' → '" +
						fieldName + "' for " + entityPlan.getEntityName());

				fieldMapping.setObjectFieldName(fieldName);
			}

			String label = _toLabel(fieldName);

			ObjectField objectField;

			if (fieldMapping.isPicklist()) {
				objectField = ObjectFieldUtil.createObjectField(
					fieldMapping.getBusinessType(), null,
					fieldMapping.getDbType(), false, false, null, label,
					fieldMapping.getListTypeDefinitionId(), fieldName, null,
					ObjectFieldConstants.READ_ONLY_FALSE, null,
					fieldMapping.isRequired(), false);
			}
			else {
				objectField = ObjectFieldUtil.createObjectField(
					fieldMapping.getBusinessType(), fieldMapping.getDbType(),
					label, fieldName, fieldMapping.isRequired());
			}

			objectField.setUserId(userId);

			objectFields.add(objectField);
		}

		return objectFields;
	}

	private boolean _isCreatableField(FieldMapping fieldMapping) {
		return !fieldMapping.isSkip() &&
			fieldMapping.isObjectFieldCandidate();
	}

	/**
	 * Fail fast with an actionable message when Analyze left every mappable
	 * column skipped (common UX mix-up: checking Skip on business fields).
	 */
	public static void assertCreatableFields(EntityMigrationPlan entityPlan) {
		int creatable = entityPlan.creatableFieldCount();

		if (creatable > 0) {
			return;
		}

		List<String> skippedCandidates =
			entityPlan.getSkippedObjectFieldCandidateNames();

		if (!skippedCandidates.isEmpty()) {
			throw new IllegalStateException(
				"No creatable Object fields for " +
					entityPlan.getEntityName() +
					". These columns are marked Skip on Analyze — uncheck " +
					"Skip (or check Include) for at least one of: " +
					String.join(", ", skippedCandidates) +
					". Then Save Field Mappings and re-run Dry-Run.");
		}

		throw new IllegalStateException(
			"No creatable Object fields for " + entityPlan.getEntityName() +
				". The service.xml only has PK/system/relationship/blocked " +
				"columns — add at least one business column to migrate.");
	}

	private void _setRestContextPath(
		EntityMigrationPlan entityPlan, ObjectDefinition objectDefinition) {

		try {
			entityPlan.setRestContextPath(objectDefinition.getRESTContextPath());
		}
		catch (Exception exception) {
			_log.debug(
				"Unable to resolve REST context path for " +
					objectDefinition.getName(),
				exception);

			String fallback =
				"/c/" + objectDefinition.getName().toLowerCase() + "s";

			entityPlan.setRestContextPath(fallback);
		}
	}

	private ObjectFolder _resolveFolder(
			long objectFolderId, String newFolderName, String namespace,
			long userId, long companyId, ServiceContext serviceContext)
		throws Exception {

		if (objectFolderId > 0) {
			ObjectFolder existing = _objectFolderLocalService.getObjectFolder(
				objectFolderId);

			if (existing.getCompanyId() != companyId) {
				throw new IllegalArgumentException(
					"Object folder does not belong to this company");
			}

			return existing;
		}

		String folderName;

		if (Validator.isNull(newFolderName)) {
			folderName = defaultFolderName(namespace);
		}
		else {
			folderName = sanitizeFolderName(newFolderName);
		}

		ObjectFolder byName = _objectFolderLocalService.fetchObjectFolder(
			companyId, folderName);

		if (byName != null) {
			return byName;
		}

		String folderErc =
			"morphixfolder" + folderName.toLowerCase();

		if (folderErc.length() > 75) {
			folderErc = folderErc.substring(0, 75);
		}

		return _getOrCreateFolder(
			folderName, folderErc, userId, serviceContext);
	}

	private ObjectFolder _getOrCreateFolder(
			String folderName, String folderErc, long userId,
			ServiceContext serviceContext)
		throws Exception {

		try {
			ObjectFolder existing =
				_objectFolderLocalService
					.fetchObjectFolderByExternalReferenceCode(
						folderErc, serviceContext.getCompanyId());

			if (existing != null) {
				return existing;
			}
		}
		catch (Exception exception) {
			_log.debug("fetchFolderByERC not available or error", exception);
		}

		ObjectFolder byName = _objectFolderLocalService.fetchObjectFolder(
			serviceContext.getCompanyId(), folderName);

		if (byName != null) {
			return byName;
		}

		Locale defaultLocale = LocaleUtil.getDefault();

		Map<Locale, String> labelMap = new HashMap<>();

		labelMap.put(defaultLocale, folderName);

		return _objectFolderLocalService.addObjectFolder(
			folderErc, userId, labelMap, folderName);
	}

	// ***** Object relationships ***** //

	/**
	 * Creates Object relationships for every non-skipped RelationshipMapping,
	 * once all Object definitions in the plan have been published. Parent =
	 * fromEntity, child = toEntity (the child receives the auto-generated
	 * relationship field).
	 */
	private void _createRelationships(
		MigrationPlan migrationPlan, long userId, MorphixJob job) {

		for (RelationshipMapping relationshipMapping :
				migrationPlan.getMutableRelationshipMappings()) {

			if (relationshipMapping.isSkip()) {
				continue;
			}

			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			String relationshipName =
				relationshipMapping.getRelationshipName();

			EntityMigrationPlan fromPlan = migrationPlan.findEntityPlan(
				relationshipMapping.getFromEntity());
			EntityMigrationPlan toPlan = migrationPlan.findEntityPlan(
				relationshipMapping.getToEntity());

			if ((fromPlan == null) || (toPlan == null)) {
				_log.warn(
					"Skipping relationship " + relationshipName +
						": unknown entity (" +
							relationshipMapping.getFromEntity() + " -> " +
								relationshipMapping.getToEntity() + ")");

				continue;
			}

			long parentObjectDefinitionId = fromPlan.getObjectDefinitionId();
			long childObjectDefinitionId = toPlan.getObjectDefinitionId();

			if ((parentObjectDefinitionId <= 0) ||
				(childObjectDefinitionId <= 0)) {

				_log.warn(
					"Skipping relationship " + relationshipName +
						": missing Object definition for " +
							relationshipMapping.getFromEntity() + " or " +
								relationshipMapping.getToEntity());

				continue;
			}

			try {
				String erc = _buildRelationshipErc(relationshipName);

				Locale defaultLocale = LocaleUtil.getDefault();

				Map<Locale, String> labelMap = new HashMap<>();

				labelMap.put(defaultLocale, _toLabel(relationshipName));

				String deletionType = relationshipMapping.getDeletionType();

				if (Validator.isNull(deletionType)) {
					deletionType =
						ObjectRelationshipConstants.DELETION_TYPE_PREVENT;
				}

				ObjectRelationship objectRelationship =
					_objectRelationshipLocalService.addObjectRelationship(
						erc, userId, parentObjectDefinitionId,
						childObjectDefinitionId, 0, deletionType, false,
						labelMap, relationshipName, false,
						relationshipMapping.getObjectType(), null);

				relationshipMapping.setObjectRelationshipId(
					objectRelationship.getObjectRelationshipId());

				long objectFieldId2 = objectRelationship.getObjectFieldId2();

				if (objectFieldId2 > 0) {
					ObjectField objectField =
						_objectFieldLocalService.fetchObjectField(
							objectFieldId2);

					if (objectField != null) {
						relationshipMapping.setObjectFieldName(
							objectField.getName());
					}
				}

				_log.info(
					"Created Object relationship " + relationshipName +
						" (" + fromPlan.getEntityName() + " -> " +
							toPlan.getEntityName() + ", type=" +
								relationshipMapping.getObjectType() + ")");
			}
			catch (Exception exception) {
				job.incrementFailed();
				job.addQuarantineEntry(
					relationshipName, "relationship",
					exception.getMessage());

				_log.warn(
					"Unable to create relationship " + relationshipName +
						": " + exception.getMessage(),
					exception);
			}
		}
	}

	private String _buildRelationshipErc(String relationshipName) {
		String erc =
			"morphix-rel-" +
				GetterUtil.getString(relationshipName).toLowerCase();

		if (erc.length() > 75) {
			erc = erc.substring(0, 75);
		}

		return erc;
	}

	// ***** Layout / view scaffolding ***** //

	/**
	 * Best-effort creation of a default Object layout and Object view for
	 * every entity that has a live Object definition. Failures are logged
	 * and swallowed — they must not fail the overall job.
	 */
	private void _scaffoldLayouts(MigrationPlan migrationPlan, long userId) {
		Locale defaultLocale = LocaleUtil.getDefault();

		for (EntityMigrationPlan entityPlan :
				migrationPlan.getEntityPlans()) {

			long objectDefinitionId = entityPlan.getObjectDefinitionId();

			if (objectDefinitionId <= 0) {
				continue;
			}

			Map<Locale, String> nameMap = new HashMap<>();

			nameMap.put(
				defaultLocale, entityPlan.getObjectDefinitionName());

			try {
				_objectLayoutLocalService.addObjectLayout(
					userId, objectDefinitionId, true, nameMap,
					Collections.<ObjectLayoutTab>emptyList());
			}
			catch (Exception exception) {
				_log.info(
					"Unable to create Object layout for " +
						entityPlan.getEntityName() + ": " +
							exception.getMessage());
			}

			try {
				_objectViewLocalService.addObjectView(
					userId, objectDefinitionId, true, nameMap,
					Collections.<ObjectViewColumn>emptyList(),
					Collections.<ObjectViewFilterColumn>emptyList(),
					Collections.<ObjectViewSortColumn>emptyList());
			}
			catch (Exception exception) {
				_log.info(
					"Unable to create Object view for " +
						entityPlan.getEntityName() + ": " +
							exception.getMessage());
			}
		}
	}

	// ***** Data migration ***** //

	/**
	 * Orders entities so that relationship parents (oneToOne / oneToMany)
	 * are migrated before their children, using Kahn's algorithm.
	 * manyToMany relationships do not constrain order — those rows are
	 * associated in a final pass by {@link #_migrateManyToManyRelationships}.
	 * Any cycle remainder is appended in original plan order.
	 */
	private List<EntityMigrationPlan> _orderEntitiesForMigration(
		MigrationPlan migrationPlan) {

		List<EntityMigrationPlan> entityPlans =
			migrationPlan.getEntityPlans();

		Map<String, EntityMigrationPlan> plansByName = new HashMap<>();

		for (EntityMigrationPlan entityPlan : entityPlans) {
			plansByName.put(entityPlan.getEntityName(), entityPlan);
		}

		Map<String, Set<String>> childrenByParent = new HashMap<>();
		Map<String, Integer> inDegree = new HashMap<>();

		for (EntityMigrationPlan entityPlan : entityPlans) {
			inDegree.put(entityPlan.getEntityName(), 0);
		}

		for (RelationshipMapping relationshipMapping :
				migrationPlan.getRelationshipMappings()) {

			if (relationshipMapping.isSkip() ||
				relationshipMapping.isManyToMany()) {

				continue;
			}

			String parent = relationshipMapping.getFromEntity();
			String child = relationshipMapping.getToEntity();

			if (!plansByName.containsKey(parent) ||
				!plansByName.containsKey(child) || parent.equals(child)) {

				continue;
			}

			Set<String> children = childrenByParent.get(parent);

			if (children == null) {
				children = new HashSet<>();

				childrenByParent.put(parent, children);
			}

			if (children.add(child)) {
				inDegree.put(child, inDegree.get(child) + 1);
			}
		}

		Queue<String> queue = new LinkedList<>();

		for (EntityMigrationPlan entityPlan : entityPlans) {
			if (inDegree.get(entityPlan.getEntityName()) == 0) {
				queue.add(entityPlan.getEntityName());
			}
		}

		List<String> orderedNames = new ArrayList<>();
		Set<String> visited = new HashSet<>();

		while (!queue.isEmpty()) {
			String name = queue.poll();

			if (!visited.add(name)) {
				continue;
			}

			orderedNames.add(name);

			Set<String> children = childrenByParent.get(name);

			if (children == null) {
				continue;
			}

			for (String child : children) {
				int remaining = inDegree.get(child) - 1;

				inDegree.put(child, remaining);

				if (remaining == 0) {
					queue.add(child);
				}
			}
		}

		// Cycle remainder (should not normally happen) — keep plan order.
		for (EntityMigrationPlan entityPlan : entityPlans) {
			if (!visited.contains(entityPlan.getEntityName())) {
				orderedNames.add(entityPlan.getEntityName());
			}
		}

		List<EntityMigrationPlan> orderedPlans = new ArrayList<>();

		for (String name : orderedNames) {
			orderedPlans.add(plansByName.get(name));
		}

		return orderedPlans;
	}

	/**
	 * Returns the non-skipped, non-manyToMany relationships for which
	 * {@code entityName} is the child (toEntity) — i.e. the relationships
	 * whose foreign key column lives on this entity's table.
	 */
	private List<RelationshipMapping> _getChildRelationships(
		MigrationPlan migrationPlan, String entityName) {

		List<RelationshipMapping> childRelationships = new ArrayList<>();

		for (RelationshipMapping relationshipMapping :
				migrationPlan.getRelationshipMappings()) {

			if (relationshipMapping.isSkip() ||
				relationshipMapping.isManyToMany()) {

				continue;
			}

			if (entityName.equals(relationshipMapping.getToEntity())) {
				childRelationships.add(relationshipMapping);
			}
		}

		return childRelationships;
	}

	private void _migrateEntityData(
		EntityMigrationPlan entityPlan, long objectDefinitionId, long userId,
		int batchSize, MorphixJob job, ServiceContext serviceContext,
		MigrationPlan migrationPlan, Map<String, Long> legacyKeyToEntryId) {

		String table = entityPlan.getTable();
		String entityName = entityPlan.getEntityName();
		boolean siteScoped = entityPlan.isSiteScoped();

		FieldMapping pkMapping = entityPlan.getPkFieldMapping();
		String pkColumn = (pkMapping != null) ? pkMapping.getColumnName() : null;

		List<FieldMapping> selectMappings = new ArrayList<>();

		for (FieldMapping fm : entityPlan.getFieldMappings()) {
			if (fm.isSkip() || fm.isPrimaryKey() || fm.isSystem() ||
				fm.isRelationship()) {

				continue;
			}

			if (TypeMappingEngine.STATUS_BLOCKED.equals(fm.getStatus())) {
				continue;
			}

			if (Validator.isNull(fm.getBusinessType())) {
				continue;
			}

			selectMappings.add(fm);
		}

		List<RelationshipMapping> childRelationships = _getChildRelationships(
			migrationPlan, entityName);

		List<String> rawColumns = new ArrayList<>();
		Set<String> seenColumns = new HashSet<>();

		_addColumn(rawColumns, seenColumns, pkColumn);

		if (siteScoped) {
			_addColumn(rawColumns, seenColumns, "groupId");
		}

		for (RelationshipMapping relationshipMapping : childRelationships) {
			_addColumn(
				rawColumns, seenColumns,
				relationshipMapping.getColumnName());
		}

		for (FieldMapping fm : selectMappings) {
			_addColumn(rawColumns, seenColumns, fm.getColumnName());
		}

		long totalRows = 0;
		boolean tableExists = true;

		try (Connection connection = DataAccess.getConnection();
			Statement countStatement = connection.createStatement();
			ResultSet countRs = countStatement.executeQuery(
				"SELECT COUNT(*) FROM " + table)) {

			if (countRs.next()) {
				totalRows = countRs.getLong(1);
			}
		}
		catch (Exception exception) {
			tableExists = false;

			_log.info(
				"Source table '" + table +
					"' does not exist or is inaccessible (" +
						exception.getMessage() + ") — skipping data migration for " +
							entityName);
		}

		if (!tableExists) {
			return;
		}

		job.setPendingCount((int)Math.min(totalRows, Integer.MAX_VALUE));

		int offset = 0;

		while (true) {
			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			String sql = _buildSelectSql(
				table, rawColumns, pkColumn, offset, batchSize);

			boolean hasRows = false;

			try (Connection connection = DataAccess.getConnection();
				Statement statement = connection.createStatement();
				ResultSet resultSet = statement.executeQuery(sql)) {

				ResultSetMetaData metaData = resultSet.getMetaData();
				int columnCount = metaData.getColumnCount();

				while (resultSet.next()) {
					hasRows = true;

					Map<String, Integer> colIndexMap = new HashMap<>();

					for (int i = 1; i <= columnCount; i++) {
						colIndexMap.put(
							metaData.getColumnLabel(i).toLowerCase(), i);
					}

					String pkValue = null;

					if (pkColumn != null) {
						Integer pkIdx = colIndexMap.get(
							pkColumn.toLowerCase());

						if (pkIdx != null) {
							Object pkObj = resultSet.getObject(pkIdx);

							pkValue = (pkObj != null)
								? String.valueOf(pkObj) : null;
						}
					}

					long groupId = 0L;

					if (siteScoped) {
						Integer groupIdIdx = colIndexMap.get("groupid");

						if (groupIdIdx != null) {
							groupId = GetterUtil.getLong(
								resultSet.getObject(groupIdIdx));
						}
					}

					Map<String, Serializable> values = new HashMap<>();

					for (RelationshipMapping relationshipMapping :
							childRelationships) {

						String objectFieldName =
							relationshipMapping.getObjectFieldName();

						if (Validator.isNull(objectFieldName)) {
							continue;
						}

						Integer fkIdx = colIndexMap.get(
							relationshipMapping.getColumnName().
								toLowerCase());

						if (fkIdx == null) {
							continue;
						}

						Object fkObj = resultSet.getObject(fkIdx);

						if (fkObj == null) {
							continue;
						}

						String legacyKey =
							relationshipMapping.getFromEntity() + ":" +
								String.valueOf(fkObj);

						Long parentObjectEntryId = legacyKeyToEntryId.get(
							legacyKey);

						if (parentObjectEntryId != null) {
							values.put(
								objectFieldName, parentObjectEntryId);
						}
					}

					for (FieldMapping fm : selectMappings) {
						Integer colIdx = colIndexMap.get(
							fm.getColumnName().toLowerCase());

						if (colIdx == null) {
							continue;
						}

						Object value = resultSet.getObject(colIdx);

						if (value instanceof Serializable) {
							values.put(
								fm.getObjectFieldName(), (Serializable)value);
						}
						else if (value != null) {
							values.put(
								fm.getObjectFieldName(),
								String.valueOf(value));
						}
					}

					String erc = Validator.isNotNull(pkValue)
						? pkValue : StringPool.BLANK;

					try {
						// DXP 2026.Q2:
						// addOrUpdateObjectEntry(String erc, long groupId,
						//   long userId, long objectDefinitionId,
						//   long objectEntryFolderId, Map values,
						//   ServiceContext)
						ObjectEntry objectEntry =
							_objectEntryLocalService.addOrUpdateObjectEntry(
								erc, groupId, userId, objectDefinitionId, 0L,
								values, serviceContext);

						job.incrementCompleted();
						job.addMigratedEntry(
							entityName, erc, objectDefinitionId);

						if (Validator.isNotNull(pkValue)) {
							legacyKeyToEntryId.put(
								entityName + ":" + pkValue,
								objectEntry.getObjectEntryId());
						}
					}
					catch (Exception exception) {
						job.incrementFailed();

						String pv = (pkValue != null) ? pkValue : "?";

						job.addQuarantineEntry(
							entityName, pv, exception.getMessage());

						_log.debug(
							"Quarantined entry pk=" + pv + " for " +
								entityName,
							exception);
					}
				}
			}
			catch (Exception exception) {
				_log.error(
					"JDBC error migrating " + table + " at offset " + offset,
					exception);

				job.addQuarantineEntry(
					entityName, "batch@" + offset, exception.getMessage());
			}

			if (!hasRows) {
				break;
			}

			offset += batchSize;
		}
	}

	private void _addColumn(
		List<String> rawColumns, Set<String> seenColumns, String columnName) {

		if (Validator.isNull(columnName)) {
			return;
		}

		if (seenColumns.add(columnName.toLowerCase())) {
			rawColumns.add(columnName);
		}
	}

	private String _buildSelectSql(
		String table, List<String> rawColumns, String pkColumn, int offset,
		int batchSize) {

		StringBuilder sb = new StringBuilder("SELECT ");

		if (rawColumns.isEmpty()) {
			sb.append('*');
		}
		else {
			boolean first = true;

			for (String columnName : rawColumns) {
				if (!first) {
					sb.append(", ");
				}

				sb.append(columnName);
				first = false;
			}
		}

		sb.append(" FROM ");
		sb.append(table);

		if (Validator.isNotNull(pkColumn)) {
			sb.append(" ORDER BY ");
			sb.append(pkColumn);
		}

		sb.append(" LIMIT ");
		sb.append(batchSize);
		sb.append(" OFFSET ");
		sb.append(offset);

		return sb.toString();
	}

	// ***** Many-to-many mapping table migration ***** //

	/**
	 * Migrates every non-skipped manyToMany RelationshipMapping's mapping
	 * table once all entity data has been migrated (so both sides of the
	 * relationship are already resolvable via legacyKeyToEntryId).
	 */
	private void _migrateManyToManyRelationships(
		MigrationPlan migrationPlan, long userId, MorphixJob job,
		ServiceContext serviceContext, Map<String, Long> legacyKeyToEntryId) {

		for (RelationshipMapping relationshipMapping :
				migrationPlan.getRelationshipMappings()) {

			if (relationshipMapping.isSkip() ||
				!relationshipMapping.isManyToMany()) {

				continue;
			}

			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			_migrateManyToManyRelationship(
				migrationPlan, relationshipMapping, userId, job,
				serviceContext, legacyKeyToEntryId);
		}
	}

	private void _migrateManyToManyRelationship(
		MigrationPlan migrationPlan, RelationshipMapping relationshipMapping,
		long userId, MorphixJob job, ServiceContext serviceContext,
		Map<String, Long> legacyKeyToEntryId) {

		String relationshipName = relationshipMapping.getRelationshipName();

		long objectRelationshipId =
			relationshipMapping.getObjectRelationshipId();

		if (objectRelationshipId <= 0) {
			job.addQuarantineEntry(
				relationshipName, "mappingTable",
				"No Object relationship was created for " +
					relationshipName + " — run Create Objects first");

			return;
		}

		EntityMigrationPlan fromPlan = migrationPlan.findEntityPlan(
			relationshipMapping.getFromEntity());
		EntityMigrationPlan toPlan = migrationPlan.findEntityPlan(
			relationshipMapping.getToEntity());

		FieldMapping fromPk = (fromPlan != null)
			? fromPlan.getPkFieldMapping() : null;
		FieldMapping toPk = (toPlan != null) ? toPlan.getPkFieldMapping() : null;

		if ((fromPk == null) || (toPk == null)) {
			job.addQuarantineEntry(
				relationshipName, "mappingTable",
				"Unable to resolve primary key columns for " +
					relationshipName);

			return;
		}

		String mappingTable = relationshipMapping.getMappingTable();

		if (Validator.isNull(mappingTable)) {
			job.addQuarantineEntry(
				relationshipName, "mappingTable",
				"No mapping table configured for " + relationshipName);

			return;
		}

		String column1 = fromPk.getColumnName();
		String column2 = toPk.getColumnName();

		List<String> tableCandidates = new ArrayList<>();

		tableCandidates.add(mappingTable);
		tableCandidates.add(
			migrationPlan.getNamespace() + StringPool.UNDERLINE +
				mappingTable);

		Exception lastException = null;

		for (String candidateTable : tableCandidates) {
			String sql =
				"SELECT " + column1 + ", " + column2 + " FROM " +
					candidateTable;

			try (Connection connection = DataAccess.getConnection();
				Statement statement = connection.createStatement();
				ResultSet resultSet = statement.executeQuery(sql)) {

				while (resultSet.next()) {
					Object value1 = resultSet.getObject(1);
					Object value2 = resultSet.getObject(2);

					Long objectEntryId1 = legacyKeyToEntryId.get(
						relationshipMapping.getFromEntity() + ":" +
							String.valueOf(value1));
					Long objectEntryId2 = legacyKeyToEntryId.get(
						relationshipMapping.getToEntity() + ":" +
							String.valueOf(value2));

					if ((objectEntryId1 == null) ||
						(objectEntryId2 == null)) {

						job.incrementFailed();
						job.addQuarantineEntry(
							relationshipName, value1 + "-" + value2,
							"Unresolved Object entry for mapping row");

						continue;
					}

					try {
						_objectRelationshipLocalService.
							addObjectRelationshipMappingTableValues(
								userId, objectRelationshipId, objectEntryId1,
								objectEntryId2, serviceContext);

						job.incrementCompleted();
					}
					catch (Exception exception) {
						job.incrementFailed();
						job.addQuarantineEntry(
							relationshipName, value1 + "-" + value2,
							exception.getMessage());
					}
				}

				return;
			}
			catch (Exception exception) {
				lastException = exception;

				_log.debug(
					"Mapping table " + candidateTable + " not usable for " +
						relationshipName,
					exception);
			}
		}

		job.addQuarantineEntry(
			relationshipName, "mappingTable",
			"Unable to query mapping table " + mappingTable +
				((lastException != null)
					? ": " + lastException.getMessage() : ""));
	}

	private String _toLabel(String fieldName) {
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

	private static final Map<String, String> _DEFAULT_PICKLIST_ENTRIES =
		new LinkedHashMap<>();

	static {
		_DEFAULT_PICKLIST_ENTRIES.put("0", "Draft");
		_DEFAULT_PICKLIST_ENTRIES.put("1", "Approved");
		_DEFAULT_PICKLIST_ENTRIES.put("2", "Inactive");
		_DEFAULT_PICKLIST_ENTRIES.put("3", "Pending");
		_DEFAULT_PICKLIST_ENTRIES.put("4", "Rejected");
		_DEFAULT_PICKLIST_ENTRIES.put("5", "Other");
	}

	@Reference
	private ListTypeDefinitionLocalService _listTypeDefinitionLocalService;

	@Reference
	private ListTypeEntryLocalService _listTypeEntryLocalService;

	@Reference
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	@Reference
	private ObjectFieldLocalService _objectFieldLocalService;

	@Reference
	private ObjectFolderLocalService _objectFolderLocalService;

	@Reference
	private ObjectLayoutLocalService _objectLayoutLocalService;

	@Reference
	private ObjectRelationshipLocalService _objectRelationshipLocalService;

	@Reference
	private ObjectViewLocalService _objectViewLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		ObjectMigrationService.class);

}
