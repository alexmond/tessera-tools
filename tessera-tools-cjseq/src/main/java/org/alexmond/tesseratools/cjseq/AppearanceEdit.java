package org.alexmond.tesseratools.cjseq;

import java.util.function.IntUnaryOperator;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Rewrites material and texture indexes inside one geometry. The first integer of a
 * texture tuple is a texture index. The rest are {@code vertices-texture} indexes.
 */
final class AppearanceEdit {

	private AppearanceEdit() {
	}

	static void remapMaterial(JsonNode material, IntUnaryOperator mapper) {
		if (material == null || !material.isObject()) {
			return;
		}
		((ObjectNode) material).properties().forEach((entry) -> remapTheme(entry.getValue(), mapper));
	}

	static void remapTexture(JsonNode texture, IntUnaryOperator images, IntUnaryOperator texels) {
		if (texture == null || !texture.isObject()) {
			return;
		}
		((ObjectNode) texture).properties().forEach((entry) -> {
			if (entry.getValue().isObject()) {
				walkTuples(entry.getValue().get(Names.VALUES), images, texels);
			}
		});
	}

	private static void remapTheme(JsonNode theme, IntUnaryOperator mapper) {
		if (!theme.isObject()) {
			return;
		}
		ObjectNode object = (ObjectNode) theme;
		JsonNode value = object.get(Names.VALUE);
		if (value != null && value.isNumber()) {
			object.put(Names.VALUE, mapper.applyAsInt(value.asInt()));
		}
		JsonNode values = object.get(Names.VALUES);
		if (values != null && values.isArray()) {
			walkMaterial((ArrayNode) values, mapper);
		}
	}

	private static void walkMaterial(ArrayNode array, IntUnaryOperator mapper) {
		for (int i = 0; i < array.size(); i++) {
			JsonNode child = array.get(i);
			if (child.isNumber()) {
				array.set(i, Jsons.number(mapper.applyAsInt(child.asInt())));
			}
			else if (child.isArray()) {
				walkMaterial((ArrayNode) child, mapper);
			}
		}
	}

	private static void walkTuples(JsonNode node, IntUnaryOperator images, IntUnaryOperator texels) {
		if (node == null || !node.isArray()) {
			return;
		}
		ArrayNode array = (ArrayNode) node;
		if (isTuple(array)) {
			remapTuple(array, images, texels);
			return;
		}
		for (JsonNode child : array) {
			if (child.isArray()) {
				walkTuples(child, images, texels);
			}
		}
	}

	private static boolean isTuple(ArrayNode array) {
		if (array.isEmpty()) {
			return false;
		}
		for (JsonNode child : array) {
			if (!child.isNumber() && !child.isNull()) {
				return false;
			}
		}
		return true;
	}

	private static void remapTuple(ArrayNode tuple, IntUnaryOperator images, IntUnaryOperator texels) {
		for (int i = 0; i < tuple.size(); i++) {
			JsonNode child = tuple.get(i);
			if (!child.isNumber()) {
				continue;
			}
			int mapped = (i == 0) ? images.applyAsInt(child.asInt()) : texels.applyAsInt(child.asInt());
			tuple.set(i, Jsons.number(mapped));
		}
	}

}
