package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.List;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;

/**
 * Checks one polygon: its rings, planarity, holes, and the winding of those holes.
 * CityJSON rings do not repeat the first vertex, so a ring that is not closed (103) is
 * not an error.
 */
final class Faces {

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private Faces() {
	}

	static void check(Face[] faces, double[][] xyz, GeometryTolerances tolerances, double eps,
			List<GeometryIssue> issues, String objectId, String where) {
		for (int i = 0; i < faces.length; i++) {
			one(faces[i], xyz, tolerances, eps, issues, objectId, where + " face " + i);
		}
	}

	private static void one(Face face, double[][] xyz, GeometryTolerances tolerances, double eps,
			List<GeometryIssue> issues, String objectId, String where) {
		if (face.ringCount() == 0) {
			issues.add(GeometryIssue.of(GeometryCode.EMPTY_PRIMITIVE, objectId, where + " has no ring"));
			return;
		}
		boolean broken = false;
		for (int i = 0; i < face.ringCount(); i++) {
			broken = ring(face.rings()[i], xyz, eps, issues, objectId, where + " ring " + i) || broken;
		}
		double[][] samples = samples(face, xyz);
		double[] normal = Math3.planeNormal(samples);
		if (normal == null) {
			return;
		}
		double distance = Math3.maxDistance(samples, normal);
		boolean nonPlanar = distance > tolerances.planarityDistance();
		if (nonPlanar) {
			issues.add(GeometryIssue.of(GeometryCode.NON_PLANAR_DISTANCE, objectId,
					where + " is " + distance + " off its plane"));
		}
		Plane plane = new Plane(normal, Math3.centroid(samples));
		if (!broken) {
			relations(face, xyz, plane, eps, issues, objectId, where);
		}
		if (!broken && !nonPlanar) {
			normals(face, xyz, normal, tolerances.normalDegrees(), eps, issues, objectId, where);
		}
	}

	private static boolean ring(int[] indexes, double[][] xyz, double eps, List<GeometryIssue> issues, String objectId,
			String where) {
		if (indexes.length < 3) {
			issues.add(GeometryIssue.of(GeometryCode.TOO_FEW_POINTS, objectId, where + " has fewer than 3 points"));
			return true;
		}
		for (int i = 0; i < indexes.length; i++) {
			if (Math3.near(xyz[indexes[i]], xyz[indexes[(i + 1) % indexes.length]], eps)) {
				issues
					.add(GeometryIssue.of(GeometryCode.CONSECUTIVE_POINTS_SAME, objectId, where + " repeats a point"));
				return true;
			}
		}
		if (selfIntersects(indexes, xyz, eps)) {
			issues.add(GeometryIssue.of(GeometryCode.RING_SELF_INTERSECTION, objectId, where + " crosses itself"));
			return true;
		}
		return false;
	}

	private static boolean selfIntersects(int[] indexes, double[][] xyz, double eps) {
		double[][] samples = new double[indexes.length][];
		for (int i = 0; i < indexes.length; i++) {
			samples[i] = xyz[indexes[i]];
		}
		double[] normal = Math3.planeNormal(samples);
		if (normal == null) {
			return true;
		}
		double[] origin = Math3.centroid(samples);
		double[][] axes = Math3.planeAxes(normal);
		double[][] xy = new double[indexes.length][];
		for (int i = 0; i < indexes.length; i++) {
			xy[i] = Math3.project(samples[i], origin, axes[0], axes[1]);
		}
		if (Math.abs(Math3.shoelace(xy)) <= eps) {
			return true;
		}
		return segmentsCross(xy, eps) || collapsed(xy, eps);
	}

	private static boolean collapsed(double[][] xy, double eps) {
		for (int i = 0; i < xy.length; i++) {
			for (int j = i + 2; j < xy.length; j++) {
				if (i == 0 && j == xy.length - 1) {
					continue;
				}
				if (Math3.near(pad(xy[i]), pad(xy[j]), eps)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean segmentsCross(double[][] xy, double eps) {
		int n = xy.length;
		for (int i = 0; i < n; i++) {
			for (int j = i + 1; j < n; j++) {
				if (adjacent(i, j, n)) {
					continue;
				}
				if (cross(xy[i], xy[(i + 1) % n], xy[j], xy[(j + 1) % n], eps)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean adjacent(int i, int j, int n) {
		return j == i + 1 || (i == 0 && j == n - 1);
	}

	private static boolean cross(double[] a, double[] b, double[] c, double[] d, double eps) {
		double d1 = orient(c, d, a);
		double d2 = orient(c, d, b);
		double d3 = orient(a, b, c);
		double d4 = orient(a, b, d);
		if (Math.abs(d1) <= eps && Math.abs(d2) <= eps) {
			return overlap(a, b, c, d, eps);
		}
		return d1 * d2 < 0 && d3 * d4 < 0;
	}

	private static boolean overlap(double[] a, double[] b, double[] c, double[] d, double eps) {
		int axis = (Math.abs(b[0] - a[0]) >= Math.abs(b[1] - a[1])) ? 0 : 1;
		double a0 = Math.min(a[axis], b[axis]);
		double a1 = Math.max(a[axis], b[axis]);
		double b0 = Math.min(c[axis], d[axis]);
		double b1 = Math.max(c[axis], d[axis]);
		return Math.min(a1, b1) - Math.max(a0, b0) > eps;
	}

	private static double orient(double[] a, double[] b, double[] c) {
		return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
	}

	private static void relations(Face face, double[][] xyz, Plane plane, double eps, List<GeometryIssue> issues,
			String objectId, String where) {
		List<LineString> lines = new ArrayList<>();
		double[] areas = new double[face.ringCount()];
		for (int i = 0; i < face.ringCount(); i++) {
			double[][] xy = project(face.rings()[i], xyz, plane);
			areas[i] = Math3.shoelace(xy);
			lines.add(line(xy));
			for (int j = 0; j < i; j++) {
				if (sameCycle(project(face.rings()[j], xyz, plane), xy, eps)) {
					issues.add(GeometryIssue.of(GeometryCode.DUPLICATED_RINGS, objectId, where + " repeats a ring"));
				}
			}
		}
		if (lines.size() < 2) {
			return;
		}
		holes(lines, areas, issues, objectId, where);
	}

	private static void holes(List<LineString> lines, double[] areas, List<GeometryIssue> issues, String objectId,
			String where) {
		Geometry exterior = FACTORY.createPolygon(lines.get(0).getCoordinates());
		for (int i = 1; i < lines.size(); i++) {
			if (areas[0] * areas[i] > 0) {
				issues.add(GeometryIssue.of(GeometryCode.ORIENTATION_RINGS_SAME, objectId,
						where + " hole " + i + " winds the same way as the exterior"));
			}
			Geometry hole = FACTORY.createPolygon(lines.get(i).getCoordinates());
			if (!lines.get(0).intersection(lines.get(i)).isEmpty()) {
				issues.add(GeometryIssue.of(GeometryCode.INTERSECTION_RINGS, objectId,
						where + " hole " + i + " meets another ring"));
			}
			else if (!exterior.covers(hole)) {
				issues.add(GeometryIssue.of(GeometryCode.INNER_RING_OUTSIDE, objectId,
						where + " hole " + i + " is outside"));
			}
			nested(lines, i, hole, issues, objectId, where);
		}
	}

	private static void nested(List<LineString> lines, int i, Geometry hole, List<GeometryIssue> issues,
			String objectId, String where) {
		for (int j = 1; j < i; j++) {
			Geometry other = FACTORY.createPolygon(lines.get(j).getCoordinates());
			boolean touch = !lines.get(i).intersection(lines.get(j)).isEmpty();
			if (!touch && (other.covers(hole) || hole.covers(other))) {
				issues.add(GeometryIssue.of(GeometryCode.INNER_RINGS_NESTED, objectId,
						where + " holes " + j + " and " + i + " are nested"));
			}
			else if (touch) {
				issues.add(GeometryIssue.of(GeometryCode.INTERSECTION_RINGS, objectId,
						where + " holes " + j + " and " + i + " meet"));
			}
		}
	}

	private static void normals(Face face, double[][] xyz, double[] planeNormal, double limit, double eps,
			List<GeometryIssue> issues, String objectId, String where) {
		int[][] tris = Triangles.triangulate(new Face[] { face }, xyz, eps);
		if (tris == null) {
			return;
		}
		double worst = 0;
		for (int[] tri : tris) {
			double[] n = Math3.cross(Math3.sub(xyz[tri[1]], xyz[tri[0]]), Math3.sub(xyz[tri[2]], xyz[tri[0]]));
			worst = Math.max(worst, Math3.angleDegrees(n, planeNormal));
		}
		if (worst > limit) {
			issues.add(GeometryIssue.of(GeometryCode.NON_PLANAR_NORMALS, objectId,
					where + " folds by " + worst + " degrees"));
		}
	}

	private static boolean sameCycle(double[][] a, double[][] b, double eps) {
		if (a.length != b.length) {
			return false;
		}
		for (int dir = -1; dir <= 1; dir += 2) {
			for (int start = 0; start < b.length; start++) {
				if (matches(a, b, start, dir, eps)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean matches(double[][] a, double[][] b, int start, int dir, double eps) {
		for (int i = 0; i < a.length; i++) {
			int j = Math.floorMod(start + dir * i, b.length);
			if (!Math3.near(pad(a[i]), pad(b[j]), eps)) {
				return false;
			}
		}
		return true;
	}

	private static double[][] project(int[] ring, double[][] xyz, Plane plane) {
		double[][] xy = new double[ring.length][];
		for (int i = 0; i < ring.length; i++) {
			xy[i] = Math3.project(xyz[ring[i]], plane.origin(), plane.u(), plane.v());
		}
		return xy;
	}

	private static LineString line(double[][] xy) {
		Coordinate[] coords = new Coordinate[xy.length + 1];
		for (int i = 0; i < xy.length; i++) {
			coords[i] = new Coordinate(xy[i][0], xy[i][1]);
		}
		coords[xy.length] = coords[0];
		return FACTORY.createLineString(coords);
	}

	private static double[][] samples(Face face, double[][] xyz) {
		int n = 0;
		for (int[] ring : face.rings()) {
			n += ring.length;
		}
		double[][] points = new double[Math.max(n, 1)][];
		int k = 0;
		for (int[] ring : face.rings()) {
			for (int index : ring) {
				points[k++] = xyz[index];
			}
		}
		if (k == 0) {
			return new double[0][];
		}
		return points;
	}

	private static double[] pad(double[] xy) {
		return new double[] { xy[0], xy[1], 0 };
	}

	private record Plane(double[] normal, double[] origin, double[] u, double[] v) {

		private Plane(double[] normal, double[] origin) {
			this(normal, origin, Math3.planeAxes(normal)[0], Math3.planeAxes(normal)[1]);
		}

	}

}
