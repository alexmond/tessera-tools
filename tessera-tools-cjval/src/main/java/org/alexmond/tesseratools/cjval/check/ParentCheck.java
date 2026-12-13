package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Parents and children name each other, and both objects exist.
 */
public final class ParentCheck {

	private ParentCheck() {
	}

	public static List<String> check(JsonNode city) {
		List<String> errors = new ArrayList<>();
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return errors;
		}
		objects.properties().forEach((entry) -> childrenPointBack(objects, entry.getKey(), entry.getValue(), errors));
		objects.properties().forEach((entry) -> parentsExist(objects, entry.getKey(), entry.getValue(), errors));
		return errors;
	}

	private static void childrenPointBack(ObjectNode objects, String id, JsonNode object, List<String> errors) {
		ArrayNode children = Jsons.array(object, "children");
		if (children == null) {
			return;
		}
		for (JsonNode childId : children) {
			String child = childId.asText();
			if (!objects.has(child)) {
				errors.add("CityObject #" + child + " doesn't exist (referenced by #" + id + ")");
				continue;
			}
			ArrayNode parents = Jsons.array(objects.get(child), "parents");
			if (parents == null || !contains(parents, id)) {
				errors.add("CityObject #" + child + " doesn't reference correct parent (#" + id + ")");
			}
		}
	}

	private static void parentsExist(ObjectNode objects, String id, JsonNode object, List<String> errors) {
		ArrayNode parents = Jsons.array(object, "parents");
		if (parents == null) {
			return;
		}
		for (JsonNode parentId : parents) {
			String parent = parentId.asText();
			if (!objects.has(parent)) {
				errors.add("CityObject #" + id + " is an orphan (parent #" + parent + " doesn't exist)");
			}
		}
	}

	private static boolean contains(ArrayNode values, String wanted) {
		for (JsonNode value : values) {
			if (wanted.equals(value.asText())) {
				return true;
			}
		}
		return false;
	}

}
