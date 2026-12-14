package org.alexmond.tesseratools.cjseq;

import java.util.HashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class Collect {

	private Collect() {
	}

	static ObjectNode collect(Iterable<JsonNode> records) {
		if (records == null) {
			throw new IllegalArgumentException("CityJSONSeq records are required");
		}
		ObjectNode base = null;
		Transform correction = null;
		for (JsonNode record : records) {
			ObjectNode object = object(record);
			String type = type(object);
			if (Names.CITY_JSON.equals(type)) {
				if (base == null) {
					base = object.deepCopy();
					ensure(base);
				}
				else {
					correction = Transform.read(object);
				}
			}
			else if (Names.FEATURE.equals(type)) {
				if (base == null) {
					throw new IllegalArgumentException("A CityJSONSeq stream must start with a CityJSON object");
				}
				addFeature(base, object, correction);
			}
			else {
				throw new IllegalArgumentException("CityJSONSeq record type is not CityJSON or CityJSONFeature");
			}
		}
		if (base == null) {
			throw new IllegalArgumentException("A CityJSONSeq stream has no CityJSON object");
		}
		Vertices.deduplicate(base);
		Vertices.shiftToOrigin(base);
		Vertices.geographicalExtent(base);
		return base;
	}

	private static void addFeature(ObjectNode base, ObjectNode feature, Transform correction) {
		ObjectNode objects = featureObjects(feature);
		ArrayNode vertices = (ArrayNode) base.get(Names.VERTICES);
		int vertexOffset = vertices.size();
		Map<Integer, Integer> materials = new HashMap<>();
		Map<Integer, Integer> textures = new HashMap<>();
		int textureOffset = mergeAppearance(base, feature, materials, textures);
		objects.properties()
			.forEach((entry) -> addObject(base, entry.getKey(), entry.getValue(), vertexOffset, materials, textures,
					textureOffset));
		Vertices.append(vertices, feature.get(Names.VERTICES), Transform.read(base), correction);
	}

	private static void addObject(ObjectNode base, String id, JsonNode cityObject, int vertexOffset,
			Map<Integer, Integer> materials, Map<Integer, Integer> textures, int textureOffset) {
		if (!cityObject.isObject()) {
			throw new IllegalArgumentException("CityObject " + id + " is not an object");
		}
		ObjectNode copy = (ObjectNode) cityObject.deepCopy();
		offsetGeometry(copy, vertexOffset, materials, textures, textureOffset);
		((ObjectNode) base.get(Names.CITY_OBJECTS)).set(id, copy);
	}

	private static void offsetGeometry(ObjectNode cityObject, int vertexOffset, Map<Integer, Integer> materials,
			Map<Integer, Integer> textures, int textureOffset) {
		JsonNode geometry = cityObject.get(Names.GEOMETRY);
		if (geometry == null || !geometry.isArray()) {
			return;
		}
		for (JsonNode each : geometry) {
			if (each.isObject()) {
				offsetOne((ObjectNode) each, vertexOffset, materials, textures, textureOffset);
			}
		}
	}

	private static void offsetOne(ObjectNode geometry, int vertexOffset, Map<Integer, Integer> materials,
			Map<Integer, Integer> textures, int textureOffset) {
		Boundaries.offset(geometry.get(Names.BOUNDARIES), vertexOffset);
		AppearanceEdit.remapMaterial(geometry.get(Names.MATERIAL), (old) -> materials.getOrDefault(old, old));
		AppearanceEdit.remapTexture(geometry.get(Names.TEXTURE), (old) -> textures.getOrDefault(old, old),
				(old) -> old + textureOffset);
	}

	private static int mergeAppearance(ObjectNode base, ObjectNode feature, Map<Integer, Integer> materials,
			Map<Integer, Integer> textures) {
		JsonNode appearance = feature.get(Names.APPEARANCE);
		if (appearance == null || !appearance.isObject() || !hasAppearanceList((ObjectNode) appearance)) {
			return textureCount(base);
		}
		ObjectNode target = ensureAppearance(base);
		mergeList(target, (ObjectNode) appearance, Names.MATERIALS, materials);
		mergeList(target, (ObjectNode) appearance, Names.TEXTURES, textures);
		return appendTextureVertices(target, (ObjectNode) appearance);
	}

	private static boolean hasAppearanceList(ObjectNode appearance) {
		return isArray(appearance.get(Names.MATERIALS)) || isArray(appearance.get(Names.TEXTURES))
				|| isArray(appearance.get(Names.VERTICES_TEXTURE));
	}

	private static boolean isArray(JsonNode node) {
		return node != null && node.isArray();
	}

	private static ObjectNode ensureAppearance(ObjectNode base) {
		JsonNode appearance = base.get(Names.APPEARANCE);
		if (appearance != null && appearance.isObject()) {
			return (ObjectNode) appearance;
		}
		ObjectNode created = Jsons.object();
		base.set(Names.APPEARANCE, created);
		return created;
	}

	private static void mergeList(ObjectNode target, ObjectNode source, String field, Map<Integer, Integer> map) {
		JsonNode incoming = source.get(field);
		if (incoming == null || !incoming.isArray()) {
			return;
		}
		ArrayNode list = ensureArray(target, field);
		int index = 0;
		for (JsonNode item : incoming) {
			map.put(index, indexOf(list, item));
			index++;
		}
	}

	private static int appendTextureVertices(ObjectNode target, ObjectNode source) {
		JsonNode incoming = source.get(Names.VERTICES_TEXTURE);
		if (incoming == null || !incoming.isArray()) {
			return textureCountOf(target);
		}
		ArrayNode list = ensureArray(target, Names.VERTICES_TEXTURE);
		int offset = list.size();
		for (JsonNode vertex : incoming) {
			list.add(vertex.deepCopy());
		}
		return offset;
	}

	private static int textureCountOf(ObjectNode appearance) {
		JsonNode vertices = appearance.get(Names.VERTICES_TEXTURE);
		return (vertices != null && vertices.isArray()) ? vertices.size() : 0;
	}

	private static int textureCount(ObjectNode base) {
		JsonNode appearance = base.get(Names.APPEARANCE);
		if (appearance == null || !appearance.isObject()) {
			return 0;
		}
		JsonNode vertices = appearance.get(Names.VERTICES_TEXTURE);
		return (vertices != null && vertices.isArray()) ? vertices.size() : 0;
	}

	private static ArrayNode ensureArray(ObjectNode object, String field) {
		JsonNode value = object.get(field);
		if (value != null && value.isArray()) {
			return (ArrayNode) value;
		}
		ArrayNode created = Jsons.array();
		object.set(field, created);
		return created;
	}

	private static int indexOf(ArrayNode list, JsonNode item) {
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).equals(item)) {
				return i;
			}
		}
		list.add(item.deepCopy());
		return list.size() - 1;
	}

	private static ObjectNode featureObjects(ObjectNode feature) {
		JsonNode objects = feature.get(Names.CITY_OBJECTS);
		if (objects == null || !objects.isObject()) {
			throw new IllegalArgumentException("CityJSONFeature CityObjects is missing");
		}
		return (ObjectNode) objects;
	}

	private static void ensure(ObjectNode city) {
		requireContainer(city, Names.CITY_OBJECTS, false);
		requireContainer(city, Names.VERTICES, true);
	}

	private static void requireContainer(ObjectNode city, String field, boolean array) {
		JsonNode value = city.get(field);
		if (value == null || value.isNull()) {
			city.set(field, array ? Jsons.array() : Jsons.object());
			return;
		}
		if (array && !value.isArray()) {
			throw new IllegalArgumentException(field + " is not an array");
		}
		if (!array && !value.isObject()) {
			throw new IllegalArgumentException(field + " is not an object");
		}
	}

	private static ObjectNode object(JsonNode record) {
		if (record == null || !record.isObject()) {
			throw new IllegalArgumentException("CityJSONSeq record is not a JSON object");
		}
		return (ObjectNode) record;
	}

	private static String type(ObjectNode object) {
		JsonNode type = object.get(Names.TYPE);
		return (type != null && type.isString()) ? type.asString() : "";
	}

}
