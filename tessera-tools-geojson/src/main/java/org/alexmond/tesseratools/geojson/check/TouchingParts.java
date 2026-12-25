package org.alexmond.tesseratools.geojson.check;

import java.util.ArrayList;
import java.util.List;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.util.AffineTransformation;
import org.locationtech.jts.operation.overlayng.OverlayNG;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;
import org.locationtech.jts.operation.union.UnaryUnionOp;

/**
 * Whether the polygons of one MultiPolygon only touch. Two polygons touch when they share
 * an edge, or overlap in a strip no wider than one step of the 7th decimal (1e-7 degree)
 * in longitude and in latitude: two copies of one point, each rounded to 7 decimals,
 * differ by no more than that.
 */
final class TouchingParts {

	private static final double STEPS_PER_DEGREE = 1e7;

	/**
	 * Half a step, and a little more: a strip of exactly one step still counts after the
	 * rounding of the numbers themselves.
	 */
	private static final double HALF = 0.5005;

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private TouchingParts() {
	}

	/**
	 * Tests every pair.
	 * @param polygons the polygons, each valid by itself
	 * @return true when no two overlap by more than one step
	 */
	static boolean only(List<Polygon> polygons) {
		for (int first = 0; first < polygons.size(); first++) {
			for (int second = first + 1; second < polygons.size(); second++) {
				if (overlap(polygons.get(first), polygons.get(second))) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean overlap(Polygon first, Polygon second) {
		Envelope box = first.getEnvelopeInternal().intersection(second.getEnvelopeInternal());
		if (box.isNull()) {
			return false;
		}
		// Steps from a nearby corner: small numbers keep their digits.
		AffineTransformation steps = AffineTransformation.translationInstance(-box.getMinX(), -box.getMinY())
			.scale(STEPS_PER_DEGREE, STEPS_PER_DEGREE);
		Geometry shared = OverlayNGRobust.overlay(steps.transform(first), steps.transform(second),
				OverlayNG.INTERSECTION);
		for (int index = 0; index < shared.getNumGeometries(); index++) {
			if (shared.getGeometryN(index) instanceof Polygon piece && wide(piece)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether a square of one step fits in the piece: something is left of it after half
	 * a step is taken off along its whole edge, in longitude and in latitude.
	 */
	private static boolean wide(Polygon piece) {
		if (piece.getEnvelopeInternal().getWidth() <= 2 * HALF || piece.getEnvelopeInternal().getHeight() <= 2 * HALF) {
			return false;
		}
		List<Geometry> edge = new ArrayList<>();
		band(piece.getExteriorRing(), edge);
		for (int hole = 0; hole < piece.getNumInteriorRing(); hole++) {
			band(piece.getInteriorRingN(hole), edge);
		}
		return OverlayNGRobust.overlay(piece, UnaryUnionOp.union(edge), OverlayNG.DIFFERENCE).getArea() > 0;
	}

	/**
	 * The area a square of one step covers when its centre moves along each line of the
	 * ring.
	 */
	private static void band(LineString ring, List<Geometry> out) {
		Coordinate[] points = ring.getCoordinates();
		for (int index = 1; index < points.length; index++) {
			List<Coordinate> corners = new ArrayList<>();
			for (Coordinate point : List.of(points[index - 1], points[index])) {
				corners.add(new Coordinate(point.x - HALF, point.y - HALF));
				corners.add(new Coordinate(point.x + HALF, point.y - HALF));
				corners.add(new Coordinate(point.x + HALF, point.y + HALF));
				corners.add(new Coordinate(point.x - HALF, point.y + HALF));
			}
			out.add(FACTORY.createMultiPointFromCoords(corners.toArray(Coordinate[]::new)).convexHull());
		}
	}

}
