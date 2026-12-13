package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Vertex indexes point into {@code vertices}, and unused vertices are warned.
 */
public final class VertexCheck {

	private static final Set<String> ADDRESS_TYPES = Set.of("Building", "BuildingPart", "BuildingUnit", "Bridge",
			"BridgePart");

	private VertexCheck() {
	}

	public static List<String> wrong(JsonNode city) {
		List<String> errors = new ArrayList<>();
		int max = length(Jsons.array(city, "vertices"));
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects != null) {
			objects.properties().forEach((entry) -> oneObject(entry.getKey(), entry.getValue(), max, errors));
		}
		templates(city, errors);
		return errors;
	}

	public static List<String> duplicates(JsonNode city) {
		List<String> warnings = new ArrayList<>();
		ArrayNode vertices = Jsons.array(city, "vertices");
		if (vertices == null) {
			return warnings;
		}
		Set<String> seen = new HashSet<>();
		for (JsonNode vertex : vertices) {
			String key = vertex.get(0).toString() + vertex.get(1).toString() + vertex.get(2).toString();
			if (!seen.add(key)) {
				warnings.add("Vertex (" + vertex.get(0) + ", " + vertex.get(1) + ", " + vertex.get(2) + ") duplicated");
			}
		}
		return warnings;
	}

	public static List<String> unused(JsonNode city) {
		List<String> warnings = new ArrayList<>();
		ArrayNode vertices = Jsons.array(city, "vertices");
		if (vertices == null) {
			return warnings;
		}
		Set<Integer> used = new HashSet<>();
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects != null) {
			objects.properties().forEach((entry) -> collectObject(entry.getValue(), used));
		}
		int orphans = vertices.size() - used.size();
		if (orphans > 5) {
			warnings.add(orphans + " vertices are unused");
		}
		else if (orphans > 0) {
			for (int index = 0; index < vertices.size(); index++) {
				if (!used.contains(index)) {
					warnings.add("Vertex #" + index + " is unused");
				}
			}
		}
		return warnings;
	}

	private static void oneObject(String id, JsonNode object, int max, List<String> errors) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries != null) {
			for (JsonNode geometry : geometries) {
				geometryIndexes(id, geometry, max, "vertices", errors);
			}
		}
		address(object, max, errors);
	}

	private static void geometryIndexes(String id, JsonNode geometry, int max, String which, List<String> errors) {
		String type = Jsons.text(geometry, "type");
		JsonNode boundaries = geometry.get("boundaries");
		if (type == null || boundaries == null) {
			return;
		}
		if ("MultiPoint".equals(type) || "MultiLineString".equals(type)) {
			flat(boundaries, max, which, errors);
		}
		else if ("GeometryInstance".equals(type)) {
			instance(id, boundaries, max, which, errors);
		}
		else if (isSurface(type) || "Solid".equals(type) || isMultiSolid(type)) {
			List<Integer> over = Jsons.overMax(boundaries, max);
			if (!over.isEmpty()) {
				errors.add(Jsons.missing(which, over));
			}
		}
	}

	private static void flat(JsonNode boundaries, int max, String which, List<String> errors) {
		String label = "vertices".equals(which) ? "Vertices" : which;
		Jsons.eachIndex(boundaries, (index) -> {
			if (index >= max) {
				errors.add(label + " " + index + " don't exist");
			}
		});
	}

	private static void instance(String id, JsonNode boundaries, int max, String which, List<String> errors) {
		Jsons.eachIndex(boundaries, (index) -> {
			if (index < max) {
				return;
			}
			if ("vertices".equals(which)) {
				errors.add("Vertex " + index + " doesn't exist (in #" + id + ")");
			}
			else {
				errors.add(which + " " + index + " doesn't exist");
			}
		});
	}

	private static void address(JsonNode object, int max, List<String> errors) {
		if (!ADDRESS_TYPES.contains(Jsons.text(object, "type"))) {
			return;
		}
		ArrayNode addresses = Jsons.array(object, "address");
		if (addresses == null) {
			return;
		}
		for (JsonNode address : addresses) {
			JsonNode boundaries = address.at("/location/boundaries");
			if (boundaries.isArray() && !boundaries.isEmpty()) {
				int index = boundaries.get(0).asInt();
				if (index >= max) {
					errors.add("Vertices " + index + " don't exist");
				}
			}
		}
	}

	private static void templates(JsonNode city, List<String> errors) {
		ObjectNode templates = Jsons.object(city, "geometry-templates");
		if (templates == null) {
			return;
		}
		int max = length(Jsons.array(templates, "vertices-templates"));
		ArrayNode items = Jsons.array(templates, "templates");
		if (items == null) {
			return;
		}
		for (JsonNode template : items) {
			geometryIndexes("", template, max, "vertices-templates", errors);
		}
	}

	private static void collectObject(JsonNode object, Set<Integer> used) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries != null) {
			for (JsonNode geometry : geometries) {
				Jsons.eachIndex(geometry.get("boundaries"), used::add);
			}
		}
		if (!ADDRESS_TYPES.contains(Jsons.text(object, "type"))) {
			return;
		}
		ArrayNode addresses = Jsons.array(object, "address");
		if (addresses == null) {
			return;
		}
		for (JsonNode address : addresses) {
			JsonNode boundaries = address.at("/location/boundaries");
			if (boundaries.isArray() && !boundaries.isEmpty()) {
				used.add(boundaries.get(0).asInt());
			}
		}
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
