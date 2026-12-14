package org.alexmond.tesseratools.cjseq;

import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Vertex indexes stored in a geometry {@code boundaries} array. Every integer leaf is a
 * vertex index. Semantics and texture values are not boundaries.
 */
final class Boundaries {

	private Boundaries() {
	}

	static void remapToLocal(JsonNode node, Map<Long, Integer> map, ArrayNode source, ArrayNode local) {
		if (node == null || !node.isArray()) {
			return;
		}
		ArrayNode array = (ArrayNode) node;
		for (int i = 0; i < array.size(); i++) {
			JsonNode child = array.get(i);
			if (child.isNumber()) {
				array.set(i, Jsons.number(localIndex(child.asLong(), map, source, local)));
			}
			else if (child.isArray()) {
				remapToLocal(child, map, source, local);
			}
		}
	}

	static void offset(JsonNode node, int delta) {
		if (node == null || !node.isArray() || delta == 0) {
			return;
		}
		ArrayNode array = (ArrayNode) node;
		for (int i = 0; i < array.size(); i++) {
			JsonNode child = array.get(i);
			if (child.isNumber()) {
				array.set(i, Jsons.number(child.asLong() + delta));
			}
			else if (child.isArray()) {
				offset(child, delta);
			}
		}
	}

	static void replace(JsonNode node, int[] remap) {
		if (node == null || !node.isArray()) {
			return;
		}
		ArrayNode array = (ArrayNode) node;
		for (int i = 0; i < array.size(); i++) {
			JsonNode child = array.get(i);
			if (child.isNumber()) {
				int old = index(child.asLong());
				if (old >= remap.length) {
					throw new IllegalArgumentException("Vertex index " + old + " is outside the vertex list");
				}
				array.set(i, Jsons.number(remap[old]));
			}
			else if (child.isArray()) {
				replace(child, remap);
			}
		}
	}

	private static int localIndex(long old, Map<Long, Integer> map, ArrayNode source, ArrayNode local) {
		Integer known = map.get(old);
		if (known != null) {
			return known;
		}
		int index = index(old);
		if (index >= source.size()) {
			throw new IllegalArgumentException("Vertex index " + old + " is outside the vertex list");
		}
		int neu = local.size();
		map.put(old, neu);
		local.add(source.get(index).deepCopy());
		return neu;
	}

	private static int index(long value) {
		if (value < 0 || value > Integer.MAX_VALUE) {
			throw new IllegalArgumentException("Vertex index " + value + " is invalid");
		}
		return (int) value;
	}

}
