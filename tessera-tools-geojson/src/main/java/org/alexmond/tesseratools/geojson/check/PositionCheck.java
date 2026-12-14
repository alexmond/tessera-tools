package org.alexmond.tesseratools.geojson.check;

import java.util.List;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;

import tools.jackson.databind.JsonNode;

/**
 * Longitude and latitude ranges, edges that jump the antimeridian, and one position
 * length for every position in a geometry.
 */
final class PositionCheck {

	private PositionCheck() {
	}

	static void check(JsonNode geometry, String path, List<GeoJsonIssue> issues) {
		JsonNode coordinates = geometry.get("coordinates");
		if (coordinates != null) {
			String at = path + "/coordinates";
			walk(coordinates, at, issues);
			sameLength(coordinates, at, issues);
		}
	}

	private static void walk(JsonNode node, String path, List<GeoJsonIssue> issues) {
		if (Positions.isPosition(node)) {
			range(node, path, issues);
			return;
		}
		if (node == null || !node.isArray() || node.isEmpty()) {
			return;
		}
		if (Positions.isPosition(node.get(0))) {
			line(node, path, issues);
			return;
		}
		int index = 0;
		for (JsonNode child : node) {
			walk(child, path + "/" + index, issues);
			index++;
		}
	}

	private static void line(JsonNode line, String path, List<GeoJsonIssue> issues) {
		JsonNode previous = null;
		int index = 0;
		for (JsonNode position : line) {
			String at = path + "/" + index;
			if (Positions.isPosition(position)) {
				range(position, at, issues);
				jump(previous, position, at, issues);
				repeated(line, previous, position, index, at, issues);
			}
			previous = position;
			index++;
		}
	}

	private static void range(JsonNode position, String path, List<GeoJsonIssue> issues) {
		double longitude = Positions.longitude(position);
		double latitude = Positions.latitude(position);
		if (longitude < -180.0 || longitude > 180.0) {
			issues.add(GeoJsonIssue.error("position", path, "longitude " + longitude + " is outside -180..180"));
		}
		if (latitude < -90.0 || latitude > 90.0) {
			issues.add(GeoJsonIssue.error("position", path, "latitude " + latitude + " is outside -90..90"));
		}
	}

	private static void jump(JsonNode previous, JsonNode position, String path, List<GeoJsonIssue> issues) {
		if (previous == null || !Positions.isPosition(previous)) {
			return;
		}
		double span = Math.abs(Positions.longitude(position) - Positions.longitude(previous));
		if (span > 180.0) {
			issues.add(GeoJsonIssue.warning("antimeridian", path,
					"edge spans " + span + " degrees of longitude and crosses the antimeridian"));
		}
	}

	private static void repeated(JsonNode line, JsonNode previous, JsonNode position, int index, String path,
			List<GeoJsonIssue> issues) {
		if (previous == null || !Positions.isPosition(previous) || !Positions.same(previous, position)) {
			return;
		}
		boolean ringClose = line.size() >= 4 && index == line.size() - 1 && Positions.same(line.get(0), position);
		if (!ringClose) {
			issues.add(GeoJsonIssue.warning("duplicate-vertex", path, "position repeats the previous position"));
		}
	}

	private static void sameLength(JsonNode node, String path, List<GeoJsonIssue> issues) {
		int expected = firstLength(node);
		if (expected < 0) {
			return;
		}
		String at = differentLength(node, path, expected);
		if (at != null) {
			issues.add(GeoJsonIssue.error("dimension", at, "position length differs from " + expected
					+ "; every position in one geometry must have the same number of elements"));
		}
	}

	private static int firstLength(JsonNode node) {
		if (Positions.isPosition(node)) {
			return node.size();
		}
		if (node == null || !node.isArray()) {
			return -1;
		}
		for (JsonNode child : node) {
			int length = firstLength(child);
			if (length >= 0) {
				return length;
			}
		}
		return -1;
	}

	private static String differentLength(JsonNode node, String path, int expected) {
		if (Positions.isPosition(node)) {
			return (node.size() == expected) ? null : path;
		}
		if (node == null || !node.isArray()) {
			return null;
		}
		int index = 0;
		for (JsonNode child : node) {
			String at = differentLength(child, path + "/" + index, expected);
			if (at != null) {
				return at;
			}
			index++;
		}
		return null;
	}

}
