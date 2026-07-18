package com.morphix.web.execute;

import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.object.constants.ObjectFieldConstants;
import com.liferay.object.field.util.ObjectFieldUtil;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectField;
import com.liferay.object.model.ObjectFolder;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.service.ObjectFieldLocalService;
import com.liferay.object.service.ObjectFolderLocalService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.constants.FriendlyURLResolverConstants;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.FieldMapping;
import com.morphix.web.analyze.MigrationPlan;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * OSGi service that creates Liferay Object definitions and migrates data.
 * Only registers when com.liferay.object.api is deployed.
 *
 * API signatures are for DXP 2026.Q2.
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

		int readyCount = 0;

		for (EntityMigrationPlan entityPlan :
				migrationPlan.getMutableEntityPlans()) {

			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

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
						exception.getMessage(),
					exception);
			}
		}

		if (readyCount <= 0) {
			throw new IllegalStateException(
				"No Object definitions were created. Check server logs " +
					"and Object folder permissions.");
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
	 */
	public void migrateData(
		MigrationPlan migrationPlan, long userId, long companyId,
		int batchSize, MorphixJob job) {

		ServiceContext serviceContext = _buildServiceContext(companyId, userId);

		for (EntityMigrationPlan entityPlan : migrationPlan.getEntityPlans()) {
			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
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
				serviceContext);
		}
	}

	private ServiceContext _buildServiceContext(long companyId, long userId) {
		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(companyId);
		serviceContext.setUserId(userId);

		return serviceContext;
	}

	private void _createEntityDefinition(
			EntityMigrationPlan entityPlan, long userId, long companyId,
			long objectFolderId, String existingMode,
			ServiceContext serviceContext)
		throws Exception {

		String objectName = entityPlan.getObjectDefinitionName();
		String objectErc = entityPlan.getObjectDefinitionErc();

		List<ObjectField> objectFields = _buildObjectFields(entityPlan, userId);

		if (objectFields.isEmpty()) {
			throw new IllegalStateException(
				"No creatable Object fields for " + objectName +
					". Unskip at least one supported column on Analyze.");
		}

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

		// Pass fields at create time (required before publish).
		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.addCustomObjectDefinition(
				objectErc, userId, objectFolderId, null, true, false, true,
				false, true, false, false, false, false,
				FriendlyURLResolverConstants.URL_SEPARATOR_Y_OBJECT_ENTRY,
				labelMap, objectName, null, null, pluralLabelMap, true,
				ObjectDefinitionConstants.SCOPE_COMPANY,
				ObjectDefinitionConstants.STORAGE_TYPE_DEFAULT,
				new ArrayList<>(), objectFields, new ArrayList<>(),
				serviceContext);

		long objectDefinitionId = objectDefinition.getObjectDefinitionId();

		entityPlan.setObjectDefinitionId(objectDefinitionId);

		_publishAndBind(entityPlan, userId, objectDefinitionId);

		_log.info(
			"Created and published Object definition: " + objectName +
				" (id=" + objectDefinitionId + ", fields=" +
					objectFields.size() + ")");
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

			String fieldName = fieldMapping.getObjectFieldName();
			String label = _toLabel(fieldName);

			ObjectField objectField = ObjectFieldUtil.createObjectField(
				fieldMapping.getBusinessType(), fieldMapping.getDbType(),
				label, fieldName, fieldMapping.isRequired());

			objectField.setUserId(userId);

			objectFields.add(objectField);
		}

		return objectFields;
	}

	private boolean _isCreatableField(FieldMapping fieldMapping) {
		if (fieldMapping.isSkip() || fieldMapping.isPrimaryKey() ||
			fieldMapping.isSystem()) {

			return false;
		}

		if (TypeMappingEngine.STATUS_BLOCKED.equals(
				fieldMapping.getStatus())) {

			return false;
		}

		return Validator.isNotNull(fieldMapping.getBusinessType()) &&
			Validator.isNotNull(fieldMapping.getDbType()) &&
			Validator.isNotNull(fieldMapping.getObjectFieldName());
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

	private void _migrateEntityData(
		EntityMigrationPlan entityPlan, long objectDefinitionId, long userId,
		int batchSize, MorphixJob job, ServiceContext serviceContext) {

		String table = entityPlan.getTable();

		FieldMapping pkMapping = entityPlan.getPkFieldMapping();
		String pkColumn = (pkMapping != null) ? pkMapping.getColumnName() : null;

		List<FieldMapping> selectMappings = new ArrayList<>();

		if (pkMapping != null) {
			selectMappings.add(pkMapping);
		}

		for (FieldMapping fm : entityPlan.getFieldMappings()) {
			if (fm.isSkip() || fm.isPrimaryKey() || fm.isSystem()) {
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

		long totalRows = 0;

		try (Connection connection = DataAccess.getConnection();
			Statement countStatement = connection.createStatement();
			ResultSet countRs = countStatement.executeQuery(
				"SELECT COUNT(*) FROM " + table)) {

			if (countRs.next()) {
				totalRows = countRs.getLong(1);
			}
		}
		catch (Exception exception) {
			_log.warn(
				"Unable to count rows for " + table + ": " +
					exception.getMessage());
		}

		job.setPendingCount((int)Math.min(totalRows, Integer.MAX_VALUE));

		int offset = 0;

		while (true) {
			if (job.getStatus() == MorphixJob.Status.FAILED) {
				break;
			}

			String sql = _buildSelectSql(
				table, selectMappings, pkColumn, offset, batchSize);

			boolean hasRows = false;

			try (Connection connection = DataAccess.getConnection();
				Statement statement = connection.createStatement();
				ResultSet resultSet = statement.executeQuery(sql)) {

				ResultSetMetaData metaData = resultSet.getMetaData();
				int columnCount = metaData.getColumnCount();

				while (resultSet.next()) {
					hasRows = true;

					String pkValue = null;

					Map<String, Serializable> values = new HashMap<>();

					Map<String, Integer> colIndexMap = new HashMap<>();

					for (int i = 1; i <= columnCount; i++) {
						colIndexMap.put(
							metaData.getColumnLabel(i).toLowerCase(), i);
					}

					if (pkColumn != null) {
						Integer pkIdx = colIndexMap.get(
							pkColumn.toLowerCase());

						if (pkIdx != null) {
							Object pkObj = resultSet.getObject(pkIdx);

							pkValue = (pkObj != null)
								? String.valueOf(pkObj) : null;
						}
					}

					for (FieldMapping fm : selectMappings) {
						if (fm.isPrimaryKey()) {
							continue;
						}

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
						_objectEntryLocalService.addOrUpdateObjectEntry(
							erc, 0L, userId, objectDefinitionId, 0L, values,
							serviceContext);

						job.incrementCompleted();
					}
					catch (Exception exception) {
						job.incrementFailed();

						String pv = (pkValue != null) ? pkValue : "?";

						job.addQuarantineEntry(
							entityPlan.getEntityName(), pv,
							exception.getMessage());

						_log.debug(
							"Quarantined entry pk=" + pv + " for " +
								entityPlan.getEntityName(),
							exception);
					}
				}
			}
			catch (Exception exception) {
				_log.error(
					"JDBC error migrating " + table + " at offset " + offset,
					exception);

				job.addQuarantineEntry(
					entityPlan.getEntityName(), "batch@" + offset,
					exception.getMessage());
			}

			if (!hasRows) {
				break;
			}

			offset += batchSize;
		}
	}

	private String _buildSelectSql(
		String table, List<FieldMapping> selectMappings, String pkColumn,
		int offset, int batchSize) {

		StringBuilder sb = new StringBuilder("SELECT ");

		boolean first = true;

		for (FieldMapping fm : selectMappings) {
			if (!first) {
				sb.append(", ");
			}

			sb.append(fm.getColumnName());
			first = false;
		}

		if (first) {
			sb.append('*');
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

	@Reference
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	@Reference
	private ObjectFieldLocalService _objectFieldLocalService;

	@Reference
	private ObjectFolderLocalService _objectFolderLocalService;

	private static final Log _log = LogFactoryUtil.getLog(
		ObjectMigrationService.class);

}
