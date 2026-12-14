package org.alexmond.tesseratools.cjseq;

import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Remembers the old indexes a feature uses, in the order they are first seen, and
 * compacts them to {@code 0 .. n-1}.
 */
final class IndexMap {

	private final Map<Integer, Integer> oldToNew = new LinkedHashMap<>();

	int map(int old) {
		Integer neu = this.oldToNew.get(old);
		if (neu != null) {
			return neu;
		}
		neu = this.oldToNew.size();
		this.oldToNew.put(old, neu);
		return neu;
	}

	boolean isEmpty() {
		return this.oldToNew.isEmpty();
	}

	ArrayNode slice(JsonNode source, String name) {
		if (source == null || !source.isArray()) {
			throw new IllegalArgumentException(name + " is missing");
		}
		ArrayNode from = (ArrayNode) source;
		JsonNode[] placed = new JsonNode[this.oldToNew.size()];
		for (Map.Entry<Integer, Integer> entry : this.oldToNew.entrySet()) {
			int old = entry.getKey();
			if (old < 0 || old >= from.size()) {
				throw new IllegalArgumentException(name + " index " + old + " is outside the list");
			}
			placed[entry.getValue()] = from.get(old).deepCopy();
		}
		ArrayNode to = Jsons.array();
		for (JsonNode node : placed) {
			to.add(node);
		}
		return to;
	}

}
