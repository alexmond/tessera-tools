package org.alexmond.tesseratools.geojson.check;

import java.util.List;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;

import tools.jackson.databind.JsonNode;

/**
 * Linear rings must be closed. Winding is a warning: RFC 7946 tells readers not to reject
 * it.
 */
final class RingCheck {

	private RingCheck() {
	}

	static void check(JsonNode geometry, String path, List<GeoJsonIssue> issues) {
		String type = GeometryChecks.text(geometry);
		JsonNode coordinates = geometry.get("coordinates");
		if (coordinates == null || !coordinates.isArray()) {
			return;
		}
		if ("Polygon".equals(type)) {
			rings(coordinates, path + "/coordinates", issues);
		}
		else if ("MultiPolygon".equals(type)) {
			int index = 0;
			for (JsonNode polygon : coordinates) {
				rings(polygon, path + "/coordinates/" + index, issues);
				index++;
			}
		}
	}

	private static void rings(JsonNode rings, String path, List<GeoJsonIssue> issues) {
		if (rings == null || !rings.isArray()) {
			return;
		}
		int index = 0;
		for (JsonNode ring : rings) {
			one(ring, path + "/" + index, index == 0, issues);
			index++;
		}
	}

	private static void one(JsonNode ring, String path, boolean exterior, List<GeoJsonIssue> issues) {
		if (!Positions.isPosition(ring.get(0)) || ring.size() < 4) {
			return;
		}
		if (!Positions.same(ring.get(0), ring.get(ring.size() - 1))) {
			issues.add(GeoJsonIssue.error("ring", path, "linear ring is not closed"));
			return;
		}
		double area = shoelace(ring);
		if (Math.abs(area) < 1e-12) {
			issues.add(GeoJsonIssue.warning("zero-area", path, "linear ring has no area"));
			return;
		}
		boolean counterClockwise = area > 0.0;
		if (exterior && !counterClockwise) {
			issues.add(GeoJsonIssue.warning("winding", path,
					"exterior ring is clockwise; RFC 7946 asks for counter-clockwise"));
		}
		else if (!exterior && counterClockwise) {
			issues.add(GeoJsonIssue.warning("winding", path, "hole is counter-clockwise; RFC 7946 asks for clockwise"));
		}
	}

	private static double shoelace(JsonNode ring) {
		double sum = 0.0;
		int last = ring.size() - 1;
		for (int index = 0; index < last; index++) {
			double x1 = Positions.longitude(ring.get(index));
			double y1 = Positions.latitude(ring.get(index));
			double x2 = Positions.longitude(ring.get(index + 1));
			double y2 = Positions.latitude(ring.get(index + 1));
			sum += (x1 * y2) - (x2 * y1);
		}
		return sum;
	}

}
