package org.alexmond.tesseratools.cjval.json;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Small readers over a CityJSON tree. Package-private on purpose.
 */
public final class Jsons {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Jsons() {
	}

	public static JsonMapper mapper() {
		return MAPPER;
	}

	public static ObjectNode object(JsonNode node, String field) {
		if (node == null || !node.isObject()) {
			return null;
		}
		JsonNode child = node.get(field);
		return (child != null && child.isObject()) ? (ObjectNode) child : null;
	}

	public static ArrayNode array(JsonNode node, String field) {
		if (node == null || !node.isObject()) {
			return null;
		}
		JsonNode child = node.get(field);
		return (child != null && child.isArray()) ? (ArrayNode) child : null;
	}

	public static String text(JsonNode node, String field) {
		if (node == null || !node.isObject()) {
			return null;
		}
		JsonNode child = node.get(field);
		return (child != null && child.isTextual()) ? child.asText() : null;
	}

	public static boolean isPlus(String name) {
		return name != null && !name.isEmpty() && name.charAt(0) == '+';
	}

	public static Long longOrNull(JsonNode node) {
		if (node == null || node.isNull() || !node.isNumber()) {
			return null;
		}
		return node.longValue();
	}

	/**
	 * Visits every integer stored anywhere under a boundaries array.
	 * @param node the boundaries node
	 * @param consumer receives each index
	 */
	public static void eachIndex(JsonNode node, Consumer<Integer> consumer) {
		if (node == null) {
			return;
		}
		if (node.isNumber()) {
			consumer.accept(node.intValue());
			return;
		}
		if (node.isArray()) {
			for (JsonNode child : node) {
				eachIndex(child, consumer);
			}
		}
	}

	public static List<Integer> overMax(JsonNode boundaries, int max) {
		List<Integer> over = new ArrayList<>();
		eachIndex(boundaries, (index) -> {
			if (index >= max) {
				over.add(index);
			}
		});
		return over;
	}

	public static String missing(String which, List<Integer> over) {
		StringBuilder marks = new StringBuilder();
		for (Integer index : over) {
			marks.append('#').append(index).append('/');
		}
		return which + " " + marks + " don't exist";
	}

}
