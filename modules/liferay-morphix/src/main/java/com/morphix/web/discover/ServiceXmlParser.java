package com.morphix.web.discover;

import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.discover.ServiceXmlDiscovery.DiscoveredColumn;
import com.morphix.web.discover.ServiceXmlDiscovery.DiscoveredEntity;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Lightweight service.xml parser for Morphix Discover.
 */
public final class ServiceXmlParser {

	public static final int MAX_BYTES = 2 * 1024 * 1024;

	public static ServiceXmlDiscovery parse(String fileName, byte[] bytes)
		throws Exception {

		if ((bytes == null) || (bytes.length == 0)) {
			throw new IllegalArgumentException("Empty service.xml upload");
		}

		if (bytes.length > MAX_BYTES) {
			throw new IllegalArgumentException(
				"service.xml exceeds " + MAX_BYTES + " bytes");
		}

		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();

		factory.setFeature(
			"http://apache.org/xml/features/disallow-doctype-decl", false);
		factory.setFeature(
			"http://xml.org/sax/features/external-general-entities", false);
		factory.setFeature(
			"http://xml.org/sax/features/external-parameter-entities", false);
		factory.setExpandEntityReferences(false);
		factory.setNamespaceAware(false);
		factory.setValidating(false);

		DocumentBuilder builder = factory.newDocumentBuilder();

		Document document;

		try (InputStream inputStream = new ByteArrayInputStream(bytes)) {
			document = builder.parse(inputStream);
		}

		Element root = document.getDocumentElement();

		if ((root == null) ||
			!"service-builder".equals(root.getTagName())) {

			throw new IllegalArgumentException(
				"Root element must be <service-builder>");
		}

		String packagePath = root.getAttribute("package-path");
		String namespace = _childText(root, "namespace");

		List<String> warnings = new ArrayList<>();

		if (Validator.isNull(namespace)) {
			warnings.add("Missing <namespace> element");
		}

		if (Validator.isNotNull(packagePath) &&
			packagePath.startsWith("com.liferay.")) {

			warnings.add(
				"Portal-core package-path detected (" + packagePath +
					"). Morphix blocks migrating com.liferay.* modules.");
		}

		List<DiscoveredEntity> entities = new ArrayList<>();

		NodeList entityNodes = root.getElementsByTagName("entity");

		for (int i = 0; i < entityNodes.getLength(); i++) {
			Node node = entityNodes.item(i);

			if (node.getNodeType() != Node.ELEMENT_NODE) {
				continue;
			}

			Element entityElement = (Element)node;

			String name = entityElement.getAttribute("name");

			if (Validator.isNull(name)) {
				warnings.add("Skipping entity without name attribute");

				continue;
			}

			String table = entityElement.getAttribute("table");

			if (Validator.isNull(table)) {
				// SB convention: when no table attr, table = namespace + "_" + entityName
				table = Validator.isNull(namespace)
					? name : (namespace + "_" + name);
			}

			boolean localService = GetterUtil.getBoolean(
				entityElement.getAttribute("local-service"), true);
			boolean remoteService = GetterUtil.getBoolean(
				entityElement.getAttribute("remote-service"));
			boolean uuid = GetterUtil.getBoolean(
				entityElement.getAttribute("uuid"));

			List<DiscoveredColumn> columns = new ArrayList<>();

			NodeList columnNodes = entityElement.getElementsByTagName(
				"column");

			for (int j = 0; j < columnNodes.getLength(); j++) {
				Node columnNode = columnNodes.item(j);

				if (columnNode.getNodeType() != Node.ELEMENT_NODE) {
					continue;
				}

				if (!entityElement.equals(columnNode.getParentNode())) {
					continue;
				}

				Element columnElement = (Element)columnNode;

				columns.add(
					new DiscoveredColumn(
						columnElement.getAttribute("name"),
						columnElement.getAttribute("type"),
						GetterUtil.getBoolean(
							columnElement.getAttribute("primary")),
						GetterUtil.getBoolean(
							columnElement.getAttribute("localize")),
						columnElement.getAttribute("entity"),
						columnElement.getAttribute("mapping-table")));
			}

			entities.add(
				new DiscoveredEntity(
					name, table, localService, remoteService, uuid, columns));
		}

		if (entities.isEmpty()) {
			warnings.add("No <entity> elements found");
		}

		String safeName = fileName;

		if (Validator.isNull(safeName)) {
			safeName = "service.xml";
		}

		return new ServiceXmlDiscovery(
			safeName, packagePath, namespace, entities, warnings);
	}

	public static ServiceXmlDiscovery parse(String fileName, String xml)
		throws Exception {

		byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);

		return parse(fileName, bytes);
	}

	private static String _childText(Element parent, String tagName) {
		NodeList nodeList = parent.getElementsByTagName(tagName);

		if (nodeList.getLength() == 0) {
			return "";
		}

		Node node = nodeList.item(0);

		return GetterUtil.getString(node.getTextContent()).trim();
	}

	private ServiceXmlParser() {
	}

}
