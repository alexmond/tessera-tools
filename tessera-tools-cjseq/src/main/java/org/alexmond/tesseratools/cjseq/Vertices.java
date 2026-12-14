package org.alexmond.tesseratools.cjseq;

import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class Vertices {

	private Vertices() {
	}

	static void append(ArrayNode target, JsonNode source, Transform base, Transform correction) {
		if (source == null || !source.isArray()) {
			return;
		}
		for (JsonNode vertex : source) {
			ArrayNode point = point(vertex);
			ArrayNode next = Jsons.array();
			for (int axis = 0; axis < 3; axis++) {
				next.add(Transform.correct(point.get(axis).asLong(), axis, base, correction));
			}
			target.add(next);
		}
	}

	static void deduplicate(ObjectNode city) {
		ArrayNode vertices = vertices(city);
		Map<String, Integer> seen = new LinkedHashMap<>();
		int[] remap = new int[vertices.size()];
		ArrayNode unique = Jsons.array();
		for (int i = 0; i < vertices.size(); i++) {
			ArrayNode point = point(vertices.get(i));
			String key = point.get(0).asLong() + " " + point.get(1).asLong() + " " + point.get(2).asLong();
			Integer known = seen.get(key);
			if (known == null) {
				known = unique.size();
				seen.put(key, known);
				unique.add(point.deepCopy());
			}
			remap[i] = known;
		}
		city.set(Names.VERTICES, unique);
		replace(city, remap);
	}

	static void shiftToOrigin(ObjectNode city) {
		ArrayNode vertices = vertices(city);
		if (vertices.isEmpty()) {
			return;
		}
		long[] min = minimum(vertices);
		ArrayNode shifted = Jsons.array();
		for (JsonNode vertex : vertices) {
			ArrayNode point = point(vertex);
			ArrayNode next = Jsons.array();
			for (int axis = 0; axis < 3; axis++) {
				next.add(point.get(axis).asLong() - min[axis]);
			}
			shifted.add(next);
		}
		city.set(Names.VERTICES, shifted);
		writeTranslate(city, min);
	}

	static void geographicalExtent(ObjectNode city) {
		JsonNode metadata = city.get(Names.METADATA);
		if (metadata == null || !metadata.isObject() || !metadata.has(Names.GEO_EXTENT)) {
			return;
		}
		if (!metadata.get(Names.GEO_EXTENT).isArray() || vertices(city).isEmpty()) {
			return;
		}
		((ObjectNode) metadata).set(Names.GEO_EXTENT, extent(vertices(city), Transform.read(city)));
	}

	private static void writeTranslate(ObjectNode city, long[] min) {
		Transform transform = Transform.read(city);
		ArrayNode translate = Jsons.array();
		for (int axis = 0; axis < 3; axis++) {
			translate.add((min[axis] * transform.scale[axis]) + transform.translate[axis]);
		}
		Transform.ensure(city).set(Names.TRANSLATE, translate);
	}

	private static ArrayNode extent(ArrayNode vertices, Transform transform) {
		double[] min = { Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY };
		double[] max = { Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY };
		for (JsonNode vertex : vertices) {
			ArrayNode point = point(vertex);
			for (int axis = 0; axis < 3; axis++) {
				double world = (point.get(axis).asDouble() * transform.scale[axis]) + transform.translate[axis];
				min[axis] = Math.min(min[axis], world);
				max[axis] = Math.max(max[axis], world);
			}
		}
		ArrayNode extent = Jsons.array();
		for (double value : min) {
			extent.add(value);
		}
		for (double value : max) {
			extent.add(value);
		}
		return extent;
	}

	private static long[] minimum(ArrayNode vertices) {
		long[] min = { Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE };
		for (JsonNode vertex : vertices) {
			ArrayNode point = point(vertex);
			for (int axis = 0; axis < 3; axis++) {
				min[axis] = Math.min(min[axis], point.get(axis).asLong());
			}
		}
		return min;
	}

	private static void replace(ObjectNode city, int[] remap) {
		JsonNode objects = city.get(Names.CITY_OBJECTS);
		if (objects == null || !objects.isObject()) {
			return;
		}
		((ObjectNode) objects).properties().forEach((entry) -> replaceObject(entry.getValue(), remap));
	}

	private static void replaceObject(JsonNode cityObject, int[] remap) {
		if (!cityObject.isObject()) {
			return;
		}
		JsonNode geometry = cityObject.get(Names.GEOMETRY);
		if (geometry == null || !geometry.isArray()) {
			return;
		}
		for (JsonNode each : geometry) {
			if (each.isObject()) {
				Boundaries.replace(each.get(Names.BOUNDARIES), remap);
			}
		}
	}

	private static ArrayNode vertices(ObjectNode city) {
		JsonNode vertices = city.get(Names.VERTICES);
		if (vertices == null || !vertices.isArray()) {
			throw new IllegalArgumentException("vertices is missing");
		}
		return (ArrayNode) vertices;
	}

	private static ArrayNode point(JsonNode vertex) {
		if (vertex == null || !vertex.isArray() || vertex.size() < 3) {
			throw new IllegalArgumentException("A vertex must have three coordinates");
		}
		for (int axis = 0; axis < 3; axis++) {
			if (!vertex.get(axis).isNumber()) {
				throw new IllegalArgumentException("A vertex must have three coordinates");
			}
		}
		return (ArrayNode) vertex;
	}

}
