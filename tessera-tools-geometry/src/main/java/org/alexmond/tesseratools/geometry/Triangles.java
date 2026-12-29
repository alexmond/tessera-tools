package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.triangulate.polygon.PolygonTriangulator;

/**
 * Triangle tests used by the shell checks. An intersection that is only a shared edge or
 * vertex is not an error.
 */
final class Triangles {

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private Triangles() {
	}

	/** Vertex-index triangles of every face. Null when a face cannot be triangulated. */
	static int[][] triangulate(Face[] faces, double[][] xyz, double eps) {
		List<int[]> all = new ArrayList<>();
		for (Face face : faces) {
			int[][] part = triangulateFace(face, xyz, eps);
			if (part == null) {
				return null;
			}
			all.addAll(Arrays.asList(part));
		}
		return all.toArray(int[][]::new);
	}

	/**
	 * Whether any two triangles meet in more than a shared edge or vertex. Only pairs
	 * whose boxes touch are tested, in the order of their lowest x: triangles that are
	 * apart cannot meet, and a large surface has few that are not. The two of a pair keep
	 * the order of the list, on which a borderline result can depend.
	 */
	static boolean anyProperIntersection(int[][] tris, double[][] xyz, double eps) {
		double[][] boxes = new double[tris.length][];
		for (int i = 0; i < tris.length; i++) {
			boxes[i] = box(xyz[tris[i][0]], xyz[tris[i][1]], xyz[tris[i][2]], i);
		}
		Arrays.sort(boxes, Comparator.comparingDouble((box) -> box[0]));
		double margin = 4 * eps;
		for (int i = 0; i < boxes.length; i++) {
			double[] one = boxes[i];
			for (int j = i + 1; j < boxes.length && boxes[j][0] <= one[3] + margin; j++) {
				if (!touch(one, boxes[j], margin)) {
					continue;
				}
				int[] s = tris[(int) Math.min(one[6], boxes[j][6])];
				int[] t = tris[(int) Math.max(one[6], boxes[j][6])];
				if (proper(xyz[s[0]], xyz[s[1]], xyz[s[2]], xyz[t[0]], xyz[t[1]], xyz[t[2]], eps)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * The lowest x, y and z of a triangle, the highest ones, and its place in the list.
	 */
	private static double[] box(double[] a, double[] b, double[] c, int index) {
		return new double[] { min(a[0], b[0], c[0]), min(a[1], b[1], c[1]), min(a[2], b[2], c[2]),
				max(a[0], b[0], c[0]), max(a[1], b[1], c[1]), max(a[2], b[2], c[2]), index };
	}

	private static boolean touch(double[] one, double[] two, double margin) {
		return one[1] <= two[4] + margin && two[1] <= one[4] + margin && one[2] <= two[5] + margin
				&& two[2] <= one[5] + margin;
	}

	static boolean shellsIntersect(int[][] outer, int[][] inner, double[][] xyz, double eps) {
		for (int[] a : outer) {
			for (int[] b : inner) {
				if (proper(xyz[a[0]], xyz[a[1]], xyz[a[2]], xyz[b[0]], xyz[b[1]], xyz[b[2]], eps)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Where a point sits relative to a closed shell. {@code UNKNOWN} means the triangles
	 * did not produce a volume.
	 */
	enum Where {

		INSIDE, OUTSIDE, BOUNDARY, UNKNOWN

	}

	private static int[][] triangulateFace(Face face, double[][] xyz, double eps) {
		if (face.ringCount() == 0 || face.rings()[0].length < 3) {
			return new int[0][];
		}
		double[][] samples = samples(face, xyz);
		double[] normal = Math3.planeNormal(samples);
		if (normal == null) {
			return null;
		}
		double[] origin = Math3.centroid(samples);
		double[][] axes = Math3.planeAxes(normal);
		try {
			Projected projected = project(face, xyz, origin, axes[0], axes[1]);
			Geometry pieces = PolygonTriangulator.triangulate(projected.polygon());
			return readTriangles(pieces, projected, eps);
		}
		catch (RuntimeException ex) {
			return null;
		}
	}

	private static int[][] readTriangles(Geometry pieces, Projected projected, double eps) {
		List<int[]> tris = new ArrayList<>();
		for (int i = 0; i < pieces.getNumGeometries(); i++) {
			Coordinate[] coords = pieces.getGeometryN(i).getCoordinates();
			if (coords.length < 3) {
				continue;
			}
			int a = projected.match(coords[0], eps);
			int b = projected.match(coords[1], eps);
			int c = projected.match(coords[2], eps);
			if (a < 0 || b < 0 || c < 0) {
				return null;
			}
			if (a != b && b != c && a != c) {
				tris.add(new int[] { a, b, c });
			}
		}
		return tris.toArray(int[][]::new);
	}

	private static Projected project(Face face, double[][] xyz, double[] origin, double[] u, double[] v) {
		List<Integer> indexes = new ArrayList<>();
		List<double[]> xy = new ArrayList<>();
		LinearRing[] rings = new LinearRing[face.ringCount()];
		int r = 0;
		for (int[] ring : face.rings()) {
			Coordinate[] coords = new Coordinate[ring.length + 1];
			for (int i = 0; i < ring.length; i++) {
				double[] point = Math3.project(xyz[ring[i]], origin, u, v);
				indexes.add(ring[i]);
				xy.add(point);
				coords[i] = new Coordinate(point[0], point[1], ring[i]);
			}
			coords[ring.length] = coords[0];
			rings[r++] = FACTORY.createLinearRing(coords);
		}
		LinearRing[] holes = new LinearRing[rings.length - 1];
		System.arraycopy(rings, 1, holes, 0, holes.length);
		return new Projected(FACTORY.createPolygon(rings[0], holes), indexes, xy);
	}

	private static double[][] samples(Face face, double[][] xyz) {
		int n = 0;
		for (int[] ring : face.rings()) {
			n += ring.length;
		}
		double[][] points = new double[n][];
		int k = 0;
		for (int[] ring : face.rings()) {
			for (int index : ring) {
				points[k++] = xyz[index];
			}
		}
		return points;
	}

	private static boolean proper(double[] a, double[] b, double[] c, double[] d, double[] e, double[] f, double eps) {
		if (shareTwo(a, b, c, d, e, f, eps)) {
			return false;
		}
		double[] n1 = Math3.normalize(Math3.cross(Math3.sub(b, a), Math3.sub(c, a)));
		double[] n2 = Math3.normalize(Math3.cross(Math3.sub(e, d), Math3.sub(f, d)));
		if (Math3.len(n1) == 0 || Math3.len(n2) == 0) {
			return false;
		}
		double sd = Math3.dot(n1, Math3.sub(d, a));
		double se = Math3.dot(n1, Math3.sub(e, a));
		double sf = Math3.dot(n1, Math3.sub(f, a));
		double sa = Math3.dot(n2, Math3.sub(a, d));
		double sb = Math3.dot(n2, Math3.sub(b, d));
		double sc = Math3.dot(n2, Math3.sub(c, d));
		if (separated(sd, se, sf, eps) || separated(sa, sb, sc, eps)) {
			return false;
		}
		if (flat(sd, se, sf, eps) && flat(sa, sb, sc, eps)) {
			return coplanarOverlap(a, b, c, d, e, f, n1, eps);
		}
		return segmentsOverlap(a, b, c, sa, sb, sc, d, e, f, sd, se, sf, n1, n2, eps);
	}

	private static boolean shareTwo(double[] a, double[] b, double[] c, double[] d, double[] e, double[] f,
			double eps) {
		int shared = 0;
		for (double[] p : new double[][] { a, b, c }) {
			if (Math3.near(p, d, eps) || Math3.near(p, e, eps) || Math3.near(p, f, eps)) {
				shared++;
			}
		}
		return shared >= 2;
	}

	private static boolean separated(double p, double q, double r, double eps) {
		return (p > eps && q > eps && r > eps) || (p < -eps && q < -eps && r < -eps);
	}

	private static boolean flat(double p, double q, double r, double eps) {
		return Math.abs(p) <= eps && Math.abs(q) <= eps && Math.abs(r) <= eps;
	}

	private static boolean coplanarOverlap(double[] a, double[] b, double[] c, double[] d, double[] e, double[] f,
			double[] normal, double eps) {
		int axis = Math3.dominantAxis(normal);
		if (!mayOverlap(flat2(a, axis), flat2(b, axis), flat2(c, axis), flat2(d, axis), flat2(e, axis), flat2(f, axis),
				eps)) {
			return false;
		}
		try {
			Polygon left = flatTriangle(a, b, c, axis);
			Polygon right = flatTriangle(d, e, f, axis);
			return left.intersection(right).getArea() > eps;
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	/**
	 * False only when the overlap area of two flat triangles cannot be above {@code eps}:
	 * their boxes overlap in an area of at most {@code eps}, or an edge line keeps them
	 * apart (touching counts as apart, since the shared part has no area). Otherwise the
	 * caller computes the area. This saves a JTS overlay for most pairs.
	 */
	static boolean mayOverlap(double[] a, double[] b, double[] c, double[] d, double[] e, double[] f, double eps) {
		double w = Math.min(max(a[0], b[0], c[0]), max(d[0], e[0], f[0]))
				- Math.max(min(a[0], b[0], c[0]), min(d[0], e[0], f[0]));
		double h = Math.min(max(a[1], b[1], c[1]), max(d[1], e[1], f[1]))
				- Math.max(min(a[1], b[1], c[1]), min(d[1], e[1], f[1]));
		if (w <= 0 || h <= 0 || w * h <= eps) {
			return false;
		}
		double[][] first = { a, b, c };
		double[][] second = { d, e, f };
		return !edgeSeparates(first, second) && !edgeSeparates(second, first);
	}

	private static boolean edgeSeparates(double[][] edges, double[][] other) {
		for (int i = 0; i < 3; i++) {
			double[] p = edges[i];
			double[] q = edges[(i + 1) % 3];
			double nx = q[1] - p[1];
			double ny = p[0] - q[0];
			double lo = Double.POSITIVE_INFINITY;
			double hi = Double.NEGATIVE_INFINITY;
			for (double[] t : edges) {
				double s = nx * t[0] + ny * t[1];
				lo = Math.min(lo, s);
				hi = Math.max(hi, s);
			}
			double olo = Double.POSITIVE_INFINITY;
			double ohi = Double.NEGATIVE_INFINITY;
			for (double[] t : other) {
				double s = nx * t[0] + ny * t[1];
				olo = Math.min(olo, s);
				ohi = Math.max(ohi, s);
			}
			if (ohi <= lo || olo >= hi) {
				return true;
			}
		}
		return false;
	}

	private static double min(double p, double q, double r) {
		return Math.min(p, Math.min(q, r));
	}

	private static double max(double p, double q, double r) {
		return Math.max(p, Math.max(q, r));
	}

	private static double[] flat2(double[] p, int drop) {
		if (drop == 0) {
			return new double[] { p[1], p[2] };
		}
		if (drop == 1) {
			return new double[] { p[0], p[2] };
		}
		return new double[] { p[0], p[1] };
	}

	private static Polygon flatTriangle(double[] a, double[] b, double[] c, int drop) {
		Coordinate[] coords = { flat(a, drop), flat(b, drop), flat(c, drop), flat(a, drop) };
		return FACTORY.createPolygon(coords);
	}

	private static Coordinate flat(double[] p, int drop) {
		if (drop == 0) {
			return new Coordinate(p[1], p[2]);
		}
		if (drop == 1) {
			return new Coordinate(p[0], p[2]);
		}
		return new Coordinate(p[0], p[1]);
	}

	private static boolean segmentsOverlap(double[] a, double[] b, double[] c, double sa, double sb, double sc,
			double[] d, double[] e, double[] f, double sd, double se, double sf, double[] n1, double[] n2, double eps) {
		List<double[]> first = clip(a, b, c, sa, sb, sc, eps);
		List<double[]> second = clip(d, e, f, sd, se, sf, eps);
		if (first.size() < 2 || second.size() < 2) {
			return false;
		}
		double[] dir = Math3.cross(n1, n2);
		int axis = Math3.dominantAxis(dir);
		double a0 = span(first, axis, true);
		double a1 = span(first, axis, false);
		double b0 = span(second, axis, true);
		double b1 = span(second, axis, false);
		return Math.min(a1, b1) - Math.max(a0, b0) > eps;
	}

	private static double span(List<double[]> points, int axis, boolean min) {
		double value = points.get(0)[axis];
		for (double[] p : points) {
			value = min ? Math.min(value, p[axis]) : Math.max(value, p[axis]);
		}
		return value;
	}

	private static List<double[]> clip(double[] a, double[] b, double[] c, double da, double db, double dc,
			double eps) {
		List<double[]> hits = new ArrayList<>();
		addHit(a, b, da, db, eps, hits);
		addHit(b, c, db, dc, eps, hits);
		addHit(c, a, dc, da, eps, hits);
		return hits;
	}

	private static void addHit(double[] p, double[] q, double dp, double dq, double eps, List<double[]> hits) {
		boolean pz = Math.abs(dp) <= eps;
		boolean qz = Math.abs(dq) <= eps;
		if (pz) {
			hits.add(Math3.copy(p));
		}
		if (qz) {
			hits.add(Math3.copy(q));
		}
		if (!pz && !qz && dp * dq < 0) {
			double t = dp / (dp - dq);
			hits.add(new double[] { p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1]), p[2] + t * (q[2] - p[2]) });
		}
	}

	static boolean boundary(double[] point, int[][] tris, double[][] xyz, double eps) {
		for (int[] tri : tris) {
			if (onTriangle(point, xyz[tri[0]], xyz[tri[1]], xyz[tri[2]], eps)) {
				return true;
			}
		}
		return false;
	}

	private static boolean onTriangle(double[] p, double[] a, double[] b, double[] c, double eps) {
		double[] n = Math3.cross(Math3.sub(b, a), Math3.sub(c, a));
		double area = Math3.len(n);
		if (area == 0) {
			return false;
		}
		if (Math.abs(Math3.dot(Math3.sub(p, a), n)) / area > eps) {
			return false;
		}
		double[] na = Math3.cross(Math3.sub(b, p), Math3.sub(c, p));
		double[] nb = Math3.cross(Math3.sub(c, p), Math3.sub(a, p));
		double[] nc = Math3.cross(Math3.sub(a, p), Math3.sub(b, p));
		return Math3.dot(na, n) >= -eps * area && Math3.dot(nb, n) >= -eps * area && Math3.dot(nc, n) >= -eps * area;
	}

	/** A face projected onto its plane, with each 2D point still pointing at a vertex. */
	private static final class Projected {

		private final Polygon polygon;

		private final List<Integer> indexes;

		private final List<double[]> xy;

		private Projected(Polygon polygon, List<Integer> indexes, List<double[]> xy) {
			this.polygon = polygon;
			this.indexes = List.copyOf(indexes);
			this.xy = List.copyOf(xy);
		}

		private Polygon polygon() {
			return this.polygon;
		}

		private int match(Coordinate coord, double eps) {
			if (!Double.isNaN(coord.getZ())) {
				int index = (int) Math.round(coord.getZ());
				if (this.indexes.contains(index)) {
					return index;
				}
			}
			double best = eps * eps * 4 + 1e-12;
			int found = -1;
			for (int i = 0; i < this.indexes.size(); i++) {
				double dx = coord.getX() - this.xy.get(i)[0];
				double dy = coord.getY() - this.xy.get(i)[1];
				double d2 = dx * dx + dy * dy;
				if (d2 <= best) {
					best = d2;
					found = this.indexes.get(i);
				}
			}
			return found;
		}

	}

}
