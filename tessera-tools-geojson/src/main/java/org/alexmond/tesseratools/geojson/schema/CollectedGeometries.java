package org.alexmond.tesseratools.geojson.schema;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Lets a GeometryCollection contain another GeometryCollection.
 * <p>
 * RFC 7946 says implementations should avoid that nesting. The geojson.org schema leaves
 * GeometryCollection out of {@code geometries}, so a nested collection fails the schema
 * and never reaches the warning. This puts the nested form back.
 */
final class CollectedGeometries {

	private static final String REF = "#/definitions/collectedGeometries";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private CollectedGeometries() {
	}

	static void allowNesting(ObjectNode root) {
		ArrayNode members = firstMembers(root.get("oneOf"));
		if (members == null) {
			throw new IllegalStateException("GeoJSON schema has no geometries array");
		}
		members.add(collectionMember());
		ObjectNode collected = root.putObject("definitions").putObject("collectedGeometries");
		collected.put("type", "array");
		collected.putObject("items").set("oneOf", members);
		replaceMemberLists(root.get("oneOf"));
	}

	private static ArrayNode firstMembers(JsonNode node) {
		if (node == null) {
			return null;
		}
		if (node.isObject()) {
			JsonNode geometries = node.get("geometries");
			if (isMemberList(geometries)) {
				JsonNode copy = geometries.get("items").get("oneOf").deepCopy();
				if (copy instanceof ArrayNode array) {
					return array;
				}
				return null;
			}
		}
		for (JsonNode child : node) {
			ArrayNode found = firstMembers(child);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static void replaceMemberLists(JsonNode node) {
		if (node == null) {
			return;
		}
		if (node.isObject()) {
			ObjectNode object = (ObjectNode) node;
			if (isMemberList(object.get("geometries"))) {
				object.set("geometries", ref());
			}
			for (JsonNode child : object) {
				replaceMemberLists(child);
			}
			return;
		}
		if (node.isArray()) {
			for (JsonNode child : node) {
				replaceMemberLists(child);
			}
		}
	}

	private static boolean isMemberList(JsonNode geometries) {
		if (geometries == null || !geometries.isObject()) {
			return false;
		}
		JsonNode items = geometries.get("items");
		return items != null && items.get("oneOf") != null && items.get("oneOf").isArray();
	}

	private static ObjectNode collectionMember() {
		ObjectNode member = MAPPER.createObjectNode();
		member.put("type", "object");
		member.putArray("required").add("type").add("geometries");
		ObjectNode properties = member.putObject("properties");
		ObjectNode type = properties.putObject("type");
		type.put("type", "string");
		type.putArray("enum").add("GeometryCollection");
		properties.putObject("geometries").put("$ref", REF);
		ObjectNode bbox = properties.putObject("bbox");
		bbox.put("type", "array");
		bbox.put("minItems", 4);
		bbox.putObject("items").put("type", "number");
		return member;
	}

	private static ObjectNode ref() {
		ObjectNode ref = MAPPER.createObjectNode();
		ref.put("$ref", REF);
		return ref;
	}

}
