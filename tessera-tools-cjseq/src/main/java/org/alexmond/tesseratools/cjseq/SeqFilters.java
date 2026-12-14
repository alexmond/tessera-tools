package org.alexmond.tesseratools.cjseq;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiPredicate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

final class SeqFilters {

	private SeqFilters() {
	}

	static List<JsonNode> boundingBox(List<JsonNode> records, double minX, double minY, double maxX, double maxY,
			Keep keep) {
		return filter(records, (feature, transform) -> {
			double[] centroid = centroid(feature, transform);
			boolean inside = centroid[0] > minX && centroid[0] < maxX && centroid[1] > minY && centroid[1] < maxY;
			return decide(inside, keep);
		});
	}

	static List<JsonNode> cityObjectType(List<JsonNode> records, String type, Keep keep) {
		if (type == null) {
			throw new IllegalArgumentException("CityObject type is required");
		}
		return filter(records, (feature, transform) -> decide(type.equals(featureType(feature)), keep));
	}

	static List<JsonNode> radius(List<JsonNode> records, double x, double y, double radius, Keep keep) {
		double limit = radius * radius;
		return filter(records, (feature, transform) -> {
			double[] centroid = centroid(feature, transform);
			double dx = centroid[0] - x;
			double dy = centroid[1] - y;
			return decide((dx * dx) + (dy * dy) <= limit, keep);
		});
	}

	static List<JsonNode> random(List<JsonNode> records, int oneIn, Random random, Keep keep) {
		if (oneIn < 1) {
			throw new IllegalArgumentException("Random factor must be at least 1");
		}
		if (random == null) {
			throw new IllegalArgumentException("Random source is required");
		}
		return filter(records, (feature, transform) -> decide(random.nextInt(oneIn) == 0, keep));
	}

	private static List<JsonNode> filter(List<JsonNode> records, BiPredicate<ObjectNode, Transform> keepFeature) {
		if (records == null) {
			throw new IllegalArgumentException("CityJSONSeq records are required");
		}
		List<JsonNode> kept = new ArrayList<>();
		Transform transform = Transform.identity();
		for (JsonNode record : records) {
			ObjectNode object = object(record);
			String type = type(object);
			if (Names.CITY_JSON.equals(type)) {
				kept.add(record);
				transform = Transform.read(object);
			}
			else if (Names.FEATURE.equals(type)) {
				if (keepFeature.test(object, transform)) {
					kept.add(record);
				}
			}
			else {
				throw new IllegalArgumentException("CityJSONSeq record type is not CityJSON or CityJSONFeature");
			}
		}
		return kept;
	}

	private static boolean decide(boolean matched, Keep keep) {
		if (keep == null) {
			throw new IllegalArgumentException("Keep is required");
		}
		return (keep == Keep.MATCHING) ? matched : !matched;
	}

	private static double[] centroid(ObjectNode feature, Transform transform) {
		JsonNode vertices = feature.get(Names.VERTICES);
		if (vertices == null || !vertices.isArray() || vertices.isEmpty()) {
			return new double[] { Double.NaN, Double.NaN, Double.NaN };
		}
		double[] sum = new double[3];
		int count = 0;
		for (JsonNode vertex : vertices) {
			if (vertex.isArray() && vertex.size() >= 3 && vertex.get(0).isNumber() && vertex.get(1).isNumber()) {
				sum[0] += vertex.get(0).asDouble();
				sum[1] += vertex.get(1).asDouble();
				sum[2] += vertex.get(2).isNumber() ? vertex.get(2).asDouble() : 0.0;
				count++;
			}
		}
		if (count == 0) {
			return new double[] { Double.NaN, Double.NaN, Double.NaN };
		}
		return new double[] { ((sum[0] / count) * transform.scale[0]) + transform.translate[0],
				((sum[1] / count) * transform.scale[1]) + transform.translate[1],
				((sum[2] / count) * transform.scale[2]) + transform.translate[2] };
	}

	private static String featureType(ObjectNode feature) {
		JsonNode id = feature.get(Names.ID);
		JsonNode objects = feature.get(Names.CITY_OBJECTS);
		if (id == null || !id.isString() || objects == null || !objects.isObject()) {
			return "";
		}
		JsonNode cityObject = objects.get(id.asString());
		if (cityObject == null || !cityObject.isObject()) {
			return "";
		}
		JsonNode type = cityObject.get(Names.TYPE);
		return (type != null && type.isString()) ? type.asString() : "";
	}

	private static ObjectNode object(JsonNode record) {
		if (record == null || !record.isObject()) {
			throw new IllegalArgumentException("CityJSONSeq record is not a JSON object");
		}
		return (ObjectNode) record;
	}

	private static String type(ObjectNode object) {
		JsonNode type = object.get(Names.TYPE);
		return (type != null && type.isString()) ? type.asString() : "";
	}

}
