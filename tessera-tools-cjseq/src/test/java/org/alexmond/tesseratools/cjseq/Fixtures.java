package org.alexmond.tesseratools.cjseq;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

final class Fixtures {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Fixtures() {
	}

	static JsonNode parse(String json) {
		return MAPPER.readTree(json);
	}

	static ObjectNode json(String json) {
		JsonNode node = parse(json);
		if (!node.isObject()) {
			throw new IllegalArgumentException("JSON object required");
		}
		return (ObjectNode) node;
	}

	static JsonNode at(JsonNode node, String pointer) {
		return node.at(pointer);
	}

}
