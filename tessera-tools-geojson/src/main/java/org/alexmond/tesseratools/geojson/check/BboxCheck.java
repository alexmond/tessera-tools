package org.alexmond.tesseratools.geojson.check;

import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;

import tools.jackson.databind.JsonNode;

/**
 * A {@code bbox} must have one pair of bounds per dimension and must contain the
 * coordinates. When west is greater than east, the box crosses the antimeridian. Latitude
 * does not wrap.
 */
final class BboxCheck {

	private BboxCheck() {
	}

	static void check(JsonNode object, String path, List<GeoJsonIssue> issues) {
		JsonNode bbox = object.get("bbox");
		if (bbox == null || !bbox.isArray()) {
			return;
		}
		List<JsonNode> positions = new ArrayList<>();
		collect(object, positions);
		int dimensions = dimensions(positions);
		String at = path + "/bbox";
		if (bbox.size() != dimensions * 2) {
			issues.add(GeoJsonIssue.error("bbox", at, "bbox length " + bbox.size() + " is not " + (dimensions * 2)));
			return;
		}
		for (JsonNode position : positions) {
			contains(bbox, position, dimensions, at, issues);
		}
	}

	private static int dimensions(List<JsonNode> positions) {
		if (positions.isEmpty()) {
			return 2;
		}
		for (JsonNode position : positions) {
			if (Positions.hasAltitude(position)) {
				return 3;
			}
		}
		return 2;
	}

	private static void contains(JsonNode bbox, JsonNode position, int dimensions, String path,
			List<GeoJsonIssue> issues) {
		double longitude = Positions.longitude(position);
		double latitude = Positions.latitude(position);
		int eastIndex = (dimensions == 2) ? 2 : 3;
		int northIndex = (dimensions == 2) ? 3 : 4;
		double west = bbox.get(0).asDouble();
		double south = bbox.get(1).asDouble();
		double east = bbox.get(eastIndex).asDouble();
		double north = bbox.get(northIndex).asDouble();
		if (!longitudeInside(longitude, west, east) || latitude < south || latitude > north) {
			issues.add(GeoJsonIssue.error("bbox", path, "position is outside the bbox"));
		}
		if (dimensions == 3 && Positions.hasAltitude(position)) {
			double altitude = Positions.altitude(position);
			if (altitude < bbox.get(2).asDouble() || altitude > bbox.get(5).asDouble()) {
				issues.add(GeoJsonIssue.error("bbox", path, "altitude is outside the bbox"));
			}
		}
	}

	/**
	 * RFC 7946 section 5.2. West greater than east is the antimeridian crossing, so a
	 * longitude is inside when it is at or east of west, or at or west of east.
	 */
	private static boolean longitudeInside(double longitude, double west, double east) {
		if (west <= east) {
			return longitude >= west && longitude <= east;
		}
		return longitude >= west || longitude <= east;
	}

	private static void collect(JsonNode node, List<JsonNode> positions) {
		if (node == null || !node.isObject()) {
			return;
		}
		String type = GeometryChecks.text(node);
		if ("Feature".equals(type)) {
			collect(node.get("geometry"), positions);
		}
		else if ("FeatureCollection".equals(type)) {
			each(node.get("features"), positions);
		}
		else if ("GeometryCollection".equals(type)) {
			each(node.get("geometries"), positions);
		}
		else {
			gather(node.get("coordinates"), positions);
		}
	}

	private static void each(JsonNode array, List<JsonNode> positions) {
		if (array == null || !array.isArray()) {
			return;
		}
		for (JsonNode child : array) {
			collect(child, positions);
		}
	}

	private static void gather(JsonNode node, List<JsonNode> positions) {
		if (Positions.isPosition(node)) {
			positions.add(node);
			return;
		}
		if (node != null && node.isArray()) {
			for (JsonNode child : node) {
				gather(child, positions);
			}
		}
	}

}
