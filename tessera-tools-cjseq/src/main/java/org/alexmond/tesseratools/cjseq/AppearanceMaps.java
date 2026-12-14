package org.alexmond.tesseratools.cjseq;

import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Compacts the appearance indexes one feature (or the geometry templates) actually uses.
 */
final class AppearanceMaps {

	private final IndexMap materials = new IndexMap();

	private final IndexMap textures = new IndexMap();

	private final IndexMap textureVertices = new IndexMap();

	void remapCityGeometry(ObjectNode geometry, Map<Long, Integer> vertices, ArrayNode source, ArrayNode local) {
		Boundaries.remapToLocal(geometry.get(Names.BOUNDARIES), vertices, source, local);
		remapAppearance(geometry);
	}

	void remapTemplate(ObjectNode geometry) {
		remapAppearance(geometry);
	}

	ObjectNode slice(JsonNode source) {
		ObjectNode out = Jsons.object();
		boolean defaults = copyDefaults(source, out);
		boolean used = putSlice(out, source, Names.MATERIALS, this.materials);
		used = putSlice(out, source, Names.TEXTURES, this.textures) || used;
		used = putSlice(out, source, Names.VERTICES_TEXTURE, this.textureVertices) || used;
		if (!used && !defaults) {
			return null;
		}
		return out;
	}

	private void remapAppearance(ObjectNode geometry) {
		AppearanceEdit.remapMaterial(geometry.get(Names.MATERIAL), this.materials::map);
		AppearanceEdit.remapTexture(geometry.get(Names.TEXTURE), this.textures::map, this.textureVertices::map);
	}

	private static boolean copyDefaults(JsonNode source, ObjectNode out) {
		if (source == null || !source.isObject()) {
			return false;
		}
		ObjectNode appearance = (ObjectNode) source;
		boolean copied = copyString(appearance, out, Names.DEFAULT_THEME_MATERIAL);
		return copyString(appearance, out, Names.DEFAULT_THEME_TEXTURE) || copied;
	}

	private static boolean copyString(ObjectNode source, ObjectNode target, String field) {
		JsonNode value = source.get(field);
		if (value == null || !value.isString()) {
			return false;
		}
		target.set(field, value.deepCopy());
		return true;
	}

	private static boolean putSlice(ObjectNode out, JsonNode source, String field, IndexMap map) {
		if (map.isEmpty()) {
			return false;
		}
		JsonNode list = (source != null) ? source.get(field) : null;
		out.set(field, map.slice(list, field));
		return true;
	}

}
