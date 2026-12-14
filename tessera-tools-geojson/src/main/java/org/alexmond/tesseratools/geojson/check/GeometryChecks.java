package org.alexmond.tesseratools.geojson.check;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;

import tools.jackson.databind.JsonNode;

/**
 * Walks a GeoJSON tree after the schema has passed and runs the checks the schema cannot
 * express.
 */
public final class GeometryChecks {

	private GeometryChecks() {
	}

	public static void check(JsonNode node, List<GeoJsonIssue> issues) {
		visit(node, "", issues);
	}

	private static void visit(JsonNode node, String path, List<GeoJsonIssue> issues) {
		if (node == null || !node.isObject()) {
			return;
		}
		String type = text(node);
		if (!known(type)) {
			return;
		}
		if (node.get("crs") != null) {
			issues.add(GeoJsonIssue.warning("crs", path + "/crs", "crs is not part of RFC 7946"));
		}
		BboxCheck.check(node, path, issues);
		if ("FeatureCollection".equals(type)) {
			duplicateIds(node.get("features"), path + "/features", issues);
			each(node.get("features"), path + "/features", issues);
		}
		else if ("Feature".equals(type)) {
			visit(node.get("geometry"), path + "/geometry", issues);
		}
		else if ("GeometryCollection".equals(type)) {
			nestedCollections(node.get("geometries"), path + "/geometries", issues);
			each(node.get("geometries"), path + "/geometries", issues);
		}
		else {
			PositionCheck.check(node, path, issues);
			RingCheck.check(node, path, issues);
			TopologyCheck.check(node, path, issues);
		}
	}

	private static void each(JsonNode array, String path, List<GeoJsonIssue> issues) {
		if (array == null || !array.isArray()) {
			return;
		}
		int index = 0;
		for (JsonNode child : array) {
			visit(child, path + "/" + index, issues);
			index++;
		}
	}

	private static void duplicateIds(JsonNode features, String path, List<GeoJsonIssue> issues) {
		if (features == null || !features.isArray()) {
			return;
		}
		Set<String> seen = new HashSet<>();
		int index = 0;
		for (JsonNode feature : features) {
			String key = idKey(feature);
			if (key != null && !seen.add(key)) {
				issues.add(GeoJsonIssue.warning("duplicate-id", path + "/" + index + "/id",
						"feature id " + idText(feature.get("id")) + " is repeated in this collection"));
			}
			index++;
		}
	}

	private static String idKey(JsonNode feature) {
		if (feature == null || !feature.isObject()) {
			return null;
		}
		JsonNode id = feature.get("id");
		if (id == null) {
			return null;
		}
		if (id.isString()) {
			return "s:" + id.asString();
		}
		if (id.isNumber()) {
			return "n:" + Double.toString(id.asDouble());
		}
		return null;
	}

	private static String idText(JsonNode id) {
		if (id.isString()) {
			return "\"" + id.asString() + "\"";
		}
		return id.asString();
	}

	private static void nestedCollections(JsonNode geometries, String path, List<GeoJsonIssue> issues) {
		if (geometries == null || !geometries.isArray()) {
			return;
		}
		int index = 0;
		for (JsonNode child : geometries) {
			if (child != null && child.isObject() && "GeometryCollection".equals(text(child))) {
				issues.add(GeoJsonIssue.warning("nested-collection", path + "/" + index,
						"GeometryCollection is nested inside a GeometryCollection"));
			}
			index++;
		}
	}

	private static boolean known(String type) {
		return "Feature".equals(type) || "FeatureCollection".equals(type) || "GeometryCollection".equals(type)
				|| "Point".equals(type) || "MultiPoint".equals(type) || "LineString".equals(type)
				|| "MultiLineString".equals(type) || "Polygon".equals(type) || "MultiPolygon".equals(type);
	}

	static String text(JsonNode node) {
		JsonNode type = node.get("type");
		return (type != null && type.isString()) ? type.asString() : null;
	}

}
