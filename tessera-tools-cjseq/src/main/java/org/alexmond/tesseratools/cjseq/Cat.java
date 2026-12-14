package org.alexmond.tesseratools.cjseq;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class Cat {

	private Cat() {
	}

	static List<JsonNode> cat(JsonNode node, FeatureOrder order) {
		ObjectNode city = requireCity(node);
		if (order == null) {
			throw new IllegalArgumentException("Feature order is required");
		}
		List<JsonNode> lines = new ArrayList<>();
		lines.add(header(city));
		for (String id : ids(city, order)) {
			lines.add(feature(city, id));
		}
		return lines;
	}

	private static ObjectNode requireCity(JsonNode node) {
		if (node == null || !node.isObject()) {
			throw new IllegalArgumentException("Input is not a CityJSON object");
		}
		ObjectNode city = (ObjectNode) node;
		JsonNode type = city.get(Names.TYPE);
		if (type == null || !type.isString() || !Names.CITY_JSON.equals(type.asString())) {
			throw new IllegalArgumentException("Input is not a CityJSON object");
		}
		version(city);
		return city;
	}

	private static void version(ObjectNode city) {
		JsonNode version = city.get(Names.VERSION);
		if (version == null || !version.isString()) {
			throw new IllegalArgumentException("CityJSON version is missing");
		}
		String text = version.asString();
		if (!Names.VERSION_11.equals(text) && !Names.VERSION_20.equals(text)) {
			throw new IllegalArgumentException("CityJSON version " + text + " is not 1.1 or 2.0");
		}
	}

	private static ObjectNode header(ObjectNode city) {
		ObjectNode header = Jsons.object();
		header.put(Names.TYPE, Names.CITY_JSON);
		header.put(Names.VERSION, city.get(Names.VERSION).asString());
		Jsons.copy(city, header, Names.TRANSFORM);
		Jsons.copy(city, header, Names.METADATA);
		Jsons.copy(city, header, Names.EXTENSIONS);
		Templates.copy(city, header);
		Templates.copyUnknown(city, header);
		header.set(Names.CITY_OBJECTS, Jsons.object());
		header.set(Names.VERTICES, Jsons.array());
		return header;
	}

	private static List<String> ids(ObjectNode city, FeatureOrder order) {
		List<String> ids = new ArrayList<>();
		cityObjects(city).properties().forEach((entry) -> {
			if (entry.getValue().isObject() && topLevel(entry.getValue())) {
				ids.add(entry.getKey());
			}
		});
		if (order == FeatureOrder.LEXICOGRAPHICAL) {
			Collections.sort(ids);
		}
		return ids;
	}

	private static boolean topLevel(JsonNode cityObject) {
		JsonNode parents = cityObject.get(Names.PARENTS);
		return parents == null || parents.isNull() || !parents.isArray() || parents.isEmpty();
	}

	private static ObjectNode feature(ObjectNode city, String id) {
		ObjectNode gathered = gather(cityObjects(city), id);
		VertexLocals locals = new VertexLocals(vertices(city));
		AppearanceMaps maps = new AppearanceMaps();
		remap(gathered, locals, maps);
		ObjectNode feature = Jsons.object();
		feature.put(Names.TYPE, Names.FEATURE);
		feature.put(Names.ID, id);
		feature.set(Names.CITY_OBJECTS, gathered);
		feature.set(Names.VERTICES, locals.local());
		ObjectNode appearance = maps.slice(city.get(Names.APPEARANCE));
		if (appearance != null) {
			feature.set(Names.APPEARANCE, appearance);
		}
		return feature;
	}

	private static void remap(ObjectNode gathered, VertexLocals locals, AppearanceMaps maps) {
		gathered.properties().forEach((entry) -> {
			if (entry.getValue().isObject()) {
				remapObject((ObjectNode) entry.getValue(), locals, maps);
			}
		});
	}

	private static void remapObject(ObjectNode cityObject, VertexLocals locals, AppearanceMaps maps) {
		JsonNode geometry = cityObject.get(Names.GEOMETRY);
		if (geometry == null || !geometry.isArray()) {
			return;
		}
		for (JsonNode each : geometry) {
			if (each.isObject()) {
				maps.remapCityGeometry((ObjectNode) each, locals.map(), locals.source(), locals.local());
			}
		}
	}

	private static ObjectNode gather(ObjectNode cityObjects, String id) {
		ObjectNode gathered = Jsons.object();
		add(cityObjects, gathered, id, new HashSet<>());
		return gathered;
	}

	private static void add(ObjectNode cityObjects, ObjectNode gathered, String id, Set<String> seen) {
		if (!seen.add(id)) {
			return;
		}
		JsonNode cityObject = cityObjects.get(id);
		if (cityObject == null || !cityObject.isObject()) {
			throw new IllegalArgumentException("CityObject " + id + " is missing");
		}
		ObjectNode copy = (ObjectNode) cityObject.deepCopy();
		gathered.set(id, copy);
		addChildren(cityObjects, gathered, id, seen, copy.get(Names.CHILDREN));
	}

	private static void addChildren(ObjectNode cityObjects, ObjectNode gathered, String id, Set<String> seen,
			JsonNode children) {
		if (children == null || !children.isArray()) {
			return;
		}
		for (JsonNode child : children) {
			if (!child.isString()) {
				throw new IllegalArgumentException("CityObject " + id + " has a child that is not an id");
			}
			add(cityObjects, gathered, child.asString(), seen);
		}
	}

	private static ObjectNode cityObjects(ObjectNode city) {
		JsonNode objects = city.get(Names.CITY_OBJECTS);
		if (objects == null || !objects.isObject()) {
			throw new IllegalArgumentException("CityObjects is missing");
		}
		return (ObjectNode) objects;
	}

	private static ArrayNode vertices(ObjectNode city) {
		JsonNode vertices = city.get(Names.VERTICES);
		if (vertices == null || !vertices.isArray()) {
			throw new IllegalArgumentException("vertices is missing");
		}
		return (ArrayNode) vertices;
	}

}
