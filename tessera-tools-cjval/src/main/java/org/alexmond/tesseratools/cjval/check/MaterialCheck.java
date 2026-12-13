package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Material value indexes exist, and {@code values} matches {@code boundaries}.
 */
public final class MaterialCheck {

	private MaterialCheck() {
	}

	public static List<String> check(JsonNode city) {
		List<String> errors = new ArrayList<>();
		int max = length(Jsons.array(Jsons.object(city, "appearance"), "materials"));
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return errors;
		}
		objects.properties().forEach((entry) -> oneObject(entry.getKey(), entry.getValue(), max, errors));
		return errors;
	}

	private static void oneObject(String id, JsonNode object, int max, List<String> errors) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries == null) {
			return;
		}
		int index = 0;
		for (JsonNode geometry : geometries) {
			if (geometry.get("material") != null) {
				oneGeometry(id, index, geometry, max, errors);
			}
			index++;
		}
	}

	private static void oneGeometry(String id, int geom, JsonNode geometry, int max, List<String> errors) {
		String type = Jsons.text(geometry, "type");
		ObjectNode material = Jsons.object(geometry, "material");
		ArrayNode boundaries = Jsons.array(geometry, "boundaries");
		if (type == null || material == null || boundaries == null) {
			return;
		}
		material.properties()
			.forEach((entry) -> oneMaterial(id, geom, type, boundaries, entry.getKey(), entry.getValue(), max, errors));
	}

	private static void oneMaterial(String id, int geom, String type, ArrayNode boundaries, String name, JsonNode theme,
			int max, List<String> errors) {
		ArrayNode values = (theme.get("values") != null && theme.get("values").isArray())
				? (ArrayNode) theme.get("values") : null;
		Long single = Jsons.longOrNull(theme.get("value"));
		if (isSurface(type)) {
			surface(id, geom, name, boundaries, values, max, errors);
		}
		else if ("Solid".equals(type)) {
			nested(id, geom, name, List.of(lengths(boundaries)), values, 1, max, errors, single == null);
		}
		else if (isMultiSolid(type)) {
			nested(id, geom, name, nestedLengths(boundaries), values, 2, max, errors, single == null);
		}
		if (single != null && single > max - 1) {
			errors.add("Material \"value\" overflow; #" + id + " / geom-#" + geom + " / material-\"" + name + "\"");
		}
	}

	private static void surface(String id, int geom, String name, ArrayNode boundaries, ArrayNode values, int max,
			List<String> errors) {
		if (values == null) {
			return;
		}
		if (values.size() != boundaries.size()) {
			errors.add(dimension(id, geom, name));
		}
		for (JsonNode value : values) {
			overflow(id, geom, name, value, max, errors);
		}
	}

	private static void nested(String id, int geom, String name, List<List<Integer>> expected, ArrayNode values,
			int depth, int max, List<String> errors, boolean compareShape) {
		List<List<Integer>> actual = new ArrayList<>();
		if (values != null) {
			walk(values, depth, id, geom, name, max, errors, actual);
		}
		if (compareShape && !expected.equals(actual)) {
			errors.add(dimension(id, geom, name));
		}
	}

	private static void walk(ArrayNode node, int depth, String id, int geom, String name, int max, List<String> errors,
			List<List<Integer>> actual) {
		if (depth == 1) {
			List<Integer> row = new ArrayList<>();
			for (JsonNode value : node) {
				row.add(value.isArray() ? value.size() : 0);
				if (value.isArray()) {
					for (JsonNode inner : value) {
						overflow(id, geom, name, inner, max, errors);
					}
				}
			}
			actual.add(row);
			return;
		}
		for (JsonNode child : node) {
			if (child.isArray()) {
				walk((ArrayNode) child, depth - 1, id, geom, name, max, errors, actual);
			}
		}
	}

	private static void overflow(String id, int geom, String name, JsonNode value, int max, List<String> errors) {
		Long number = Jsons.longOrNull(value);
		if (number != null && number > max - 1) {
			errors.add("Reference in material \"values\" overflows (max=" + (max - 1) + "); #" + id + " and geom-#"
					+ geom + " / material-\"" + name + "\"");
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

	private static String dimension(String id, int geom, String name) {
		return "Material \"values\" not same dimension as \"boundaries\"; #" + id + " / geom-#" + geom
				+ " / material-\"" + name + "\"";
	}

	private static boolean isSurface(String type) {
		return "MultiSurface".equals(type) || "CompositeSurface".equals(type);
	}

	private static boolean isMultiSolid(String type) {
		return "MultiSolid".equals(type) || "CompositeSolid".equals(type);
	}

	private static int length(ArrayNode array) {
		return (array != null) ? array.size() : 0;
	}

}
