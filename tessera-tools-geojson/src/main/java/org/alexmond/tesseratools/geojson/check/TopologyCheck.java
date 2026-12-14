package org.alexmond.tesseratools.geojson.check;

import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.operation.valid.IsValidOp;
import org.locationtech.jts.operation.valid.TopologyValidationError;

import tools.jackson.databind.JsonNode;

/**
 * Polygon topology that the GeoJSON schema does not express: self-intersections, holes,
 * and overlaps.
 */
final class TopologyCheck {

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private TopologyCheck() {
	}

	static void check(JsonNode geometry, String path, List<GeoJsonIssue> issues) {
		String type = GeometryChecks.text(geometry);
		JsonNode coordinates = geometry.get("coordinates");
		if (coordinates == null || !coordinates.isArray()) {
			return;
		}
		if ("Polygon".equals(type)) {
			polygon(coordinates, path, issues);
		}
		else if ("MultiPolygon".equals(type)) {
			multi(coordinates, path, issues);
		}
	}

	private static void multi(JsonNode coordinates, String path, List<GeoJsonIssue> issues) {
		List<Polygon> polygons = new ArrayList<>();
		int index = 0;
		for (JsonNode part : coordinates) {
			Polygon polygon = polygon(part, path + "/coordinates/" + index, issues);
			if (polygon != null) {
				polygons.add(polygon);
			}
			index++;
		}
		if (polygons.size() > 1) {
			report(FACTORY.createMultiPolygon(polygons.toArray(Polygon[]::new)), path, issues);
		}
	}

	private static Polygon polygon(JsonNode rings, String path, List<GeoJsonIssue> issues) {
		if (rings == null || !rings.isArray() || rings.isEmpty() || !usable(rings.get(0))) {
			return null;
		}
		LinearRing shell = ring(rings.get(0));
		List<LinearRing> holes = new ArrayList<>();
		for (int index = 1; index < rings.size(); index++) {
			if (!usable(rings.get(index))) {
				return null;
			}
			holes.add(ring(rings.get(index)));
		}
		Polygon polygon = FACTORY.createPolygon(shell, holes.toArray(LinearRing[]::new));
		report(polygon, path, issues);
		return polygon;
	}

	private static boolean usable(JsonNode ring) {
		return ring != null && ring.isArray() && ring.size() >= 4 && Positions.isPosition(ring.get(0))
				&& Positions.same(ring.get(0), ring.get(ring.size() - 1));
	}

	private static LinearRing ring(JsonNode ring) {
		Coordinate[] coordinates = new Coordinate[ring.size()];
		for (int index = 0; index < ring.size(); index++) {
			JsonNode position = ring.get(index);
			coordinates[index] = new Coordinate(Positions.longitude(position), Positions.latitude(position));
		}
		return FACTORY.createLinearRing(coordinates);
	}

	private static void report(org.locationtech.jts.geom.Geometry geometry, String path, List<GeoJsonIssue> issues) {
		IsValidOp op = new IsValidOp(geometry);
		if (op.isValid()) {
			return;
		}
		TopologyValidationError error = op.getValidationError();
		issues.add(issue(error, path));
	}

	private static GeoJsonIssue issue(TopologyValidationError error, String path) {
		String message = error.getMessage();
		int type = error.getErrorType();
		if (type == TopologyValidationError.REPEATED_POINT) {
			return GeoJsonIssue.warning("duplicate-vertex", path, message);
		}
		if (type == TopologyValidationError.HOLE_OUTSIDE_SHELL || type == TopologyValidationError.NESTED_HOLES) {
			return GeoJsonIssue.error("hole-outside", path, message);
		}
		if (type == TopologyValidationError.SELF_INTERSECTION
				|| type == TopologyValidationError.RING_SELF_INTERSECTION) {
			return GeoJsonIssue.error("self-intersection", path, message);
		}
		if (type == TopologyValidationError.NESTED_SHELLS || type == TopologyValidationError.DUPLICATE_RINGS) {
			return GeoJsonIssue.error("overlapping-parts", path, message);
		}
		return GeoJsonIssue.error("topology", path, message);
	}

}
