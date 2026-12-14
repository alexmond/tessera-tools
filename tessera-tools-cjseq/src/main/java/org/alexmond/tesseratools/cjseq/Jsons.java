package org.alexmond.tesseratools.cjseq;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class Jsons {

	static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Jsons() {
	}

	static ObjectNode object() {
		return MAPPER.createObjectNode();
	}

	static ArrayNode array() {
		return MAPPER.createArrayNode();
	}

	static JsonNode number(long value) {
		return MAPPER.getNodeFactory().numberNode(value);
	}

	static void copy(ObjectNode from, ObjectNode to, String field) {
		JsonNode value = from.get(field);
		if (value != null && !value.isNull()) {
			to.set(field, value.deepCopy());
		}
	}

}
