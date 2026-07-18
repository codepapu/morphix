package com.morphix.web.discover;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of parsing an uploaded service.xml.
 */
public class ServiceXmlDiscovery implements Serializable {

	public ServiceXmlDiscovery(
		String fileName, String packagePath, String namespace,
		List<DiscoveredEntity> entities, List<String> warnings) {

		_fileName = fileName;
		_packagePath = packagePath;
		_namespace = namespace;
		_entities = new ArrayList<>(entities);
		_warnings = new ArrayList<>(warnings);
	}

	public List<DiscoveredEntity> getEntities() {
		return Collections.unmodifiableList(_entities);
	}

	public String getFileName() {
		return _fileName;
	}

	public String getNamespace() {
		return _namespace;
	}

	public String getPackagePath() {
		return _packagePath;
	}

	public List<String> getWarnings() {
		return Collections.unmodifiableList(_warnings);
	}

	public static class DiscoveredColumn implements Serializable {

		public DiscoveredColumn(
			String name, String type, boolean primary, boolean localized,
			String relatedEntity, String mappingTable) {

			_name = name;
			_type = type;
			_primary = primary;
			_localized = localized;
			_relatedEntity = relatedEntity;
			_mappingTable = mappingTable;
		}

		public String getMappingTable() {
			return _mappingTable;
		}

		public String getName() {
			return _name;
		}

		public String getRelatedEntity() {
			return _relatedEntity;
		}

		public String getType() {
			return _type;
		}

		public boolean isLocalized() {
			return _localized;
		}

		public boolean isPrimary() {
			return _primary;
		}

		private final boolean _localized;
		private final String _mappingTable;
		private final String _name;
		private final boolean _primary;
		private final String _relatedEntity;
		private final String _type;

	}

	public static class DiscoveredEntity implements Serializable {

		public DiscoveredEntity(
			String name, String table, boolean localService,
			boolean remoteService, boolean uuid, List<DiscoveredColumn> columns) {

			_name = name;
			_table = table;
			_localService = localService;
			_remoteService = remoteService;
			_uuid = uuid;
			_columns = new ArrayList<>(columns);
		}

		public List<DiscoveredColumn> getColumns() {
			return Collections.unmodifiableList(_columns);
		}

		public String getName() {
			return _name;
		}

		public String getTable() {
			return _table;
		}

		public boolean isLocalService() {
			return _localService;
		}

		public boolean isRemoteService() {
			return _remoteService;
		}

		public boolean isUuid() {
			return _uuid;
		}

		private final List<DiscoveredColumn> _columns;
		private final boolean _localService;
		private final String _name;
		private final boolean _remoteService;
		private final String _table;
		private final boolean _uuid;

	}

	private final List<DiscoveredEntity> _entities;
	private final String _fileName;
	private final String _namespace;
	private final String _packagePath;
	private final List<String> _warnings;

}
