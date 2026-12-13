package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Semantic {@code values} match the shape of {@code boundaries} and stay in range.
 */
public final class SemanticsCheck {

	private SemanticsCheck() {
	}

	public static List<String> check(JsonNode city) {
		List<String> errors = new ArrayList<>();
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return errors;
		}
		objects.properties().forEach((entry) -> oneObject(entry.getKey(), entry.getValue(), errors));
		return errors;
	}

	private static void oneObject(String id, JsonNode object, List<String> errors) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries == null) {
			return;
		}
		int index = 0;
		for (JsonNode geometry : geometries) {
			if (geometry.get("semantics") != null) {
				oneGeometry(id, index, geometry, errors);
			}
			index++;
		}
	}

	private static void oneGeometry(String id, int geom, JsonNode geometry, List<String> errors) {
		String type = Jsons.text(geometry, "type");
		JsonNode semantics = geometry.get("semantics");
		ArrayNode values = (semantics != null && semantics.get("values") != null && semantics.get("values").isArray())
				? (ArrayNode) semantics.get("values") : null;
		ArrayNode surfaces = (semantics != null && semantics.get("surfaces") != null
				&& semantics.get("surfaces").isArray()) ? (ArrayNode) semantics.get("surfaces") : null;
		ArrayNode boundaries = Jsons.array(geometry, "boundaries");
		if (type == null || values == null || surfaces == null || boundaries == null) {
			return;
		}
		int limit = surfaces.size() - 1;
		if (isFlat(type)) {
			flat(id, geom, boundaries, values, limit, errors);
		}
		if ("Solid".equals(type)) {
			solid(id, geom, boundaries, values, limit, errors);
		}
		if (isMultiSolid(type)) {
			multiSolid(id, geom, boundaries, values, limit, errors);
		}
	}

	private static void flat(String id, int geom, ArrayNode boundaries, ArrayNode values, int limit,
			List<String> errors) {
		if (boundaries.size() != values.size()) {
			errors.add(dimension(id, geom));
		}
		for (JsonNode value : values) {
			overflow(id, geom, value, limit, errors);
		}
	}

	private static void solid(String id, int geom, ArrayNode boundaries, ArrayNode values, int limit,
			List<String> errors) {
		if (!lengths(boundaries).equals(lengths(values))) {
			errors.add(dimension(id, geom));
		}
		for (JsonNode shell : values) {
			if (shell.isArray()) {
				for (JsonNode value : shell) {
					overflow(id, geom, value, limit, errors);
				}
			}
		}
	}

	private static void multiSolid(String id, int geom, ArrayNode boundaries, ArrayNode values, int limit,
			List<String> errors) {
		if (!nestedLengths(boundaries).equals(nestedLengths(values))) {
			errors.add(dimension(id, geom));
		}
		for (JsonNode solid : values) {
			if (!solid.isArray()) {
				continue;
			}
			for (JsonNode shell : solid) {
				if (!shell.isArray()) {
					continue;
				}
				for (JsonNode value : shell) {
					overflow(id, geom, value, limit, errors);
				}
			}
		}
	}

	private static void overflow(String id, int geom, JsonNode value, int limit, List<String> errors) {
		Long number = Jsons.longOrNull(value);
		if (number != null && number > limit) {
			errors.add("Reference in semantic \"values\" overflows; #" + id + " and geom-#" + geom);
		}
	}

	private static List<Integer> lengths(ArrayNode arrays) {
		List<Integer> lengths = new ArrayList<>();
		for (JsonNode array : arrays) {
			lengths.add(array.isArray() ? array.size() : 0);
		}
		return lengths;
	}

	private static List<List<Integer>> nestedLengths(ArrayNode solids) {
		List<List<Integer>> all = new ArrayList<>();
		for (JsonNode solid : solids) {
			all.add(solid.isArray() ? lengths((ArrayNode) solid) : List.of());
		}
		return all;
	}

	private static String dimension(String id, int geom) {
		return "Semantic \"values\" not same dimension as \"boundaries\"; #" + id + " and geom-#" + geom;
	}

	private static boolean isFlat(String type) {
		return "MultiPoint".equals(type) || "MultiLineString".equals(type) || "MultiSurface".equals(type)
				|| "CompositeSurface".equals(type);
	}

	private static boolean isMultiSolid(String type) {
		return "MultiSolid".equals(type) || "CompositeSolid".equals(type);
	}

}
