package org.alexmond.tesseratools.cjseq;

import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.node.ArrayNode;

/**
 * The vertex list of one CityJSONFeature. Indexes are assigned in the order the
 * boundaries are walked.
 */
final class VertexLocals {

	private final Map<Long, Integer> map = new LinkedHashMap<>();

	private final ArrayNode source;

	private final ArrayNode local = Jsons.array();

	VertexLocals(ArrayNode source) {
		this.source = source;
	}

	Map<Long, Integer> map() {
		return this.map;
	}

	ArrayNode source() {
		return this.source;
	}

	ArrayNode local() {
		return this.local;
	}

}
