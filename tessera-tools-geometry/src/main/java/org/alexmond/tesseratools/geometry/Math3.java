package org.alexmond.tesseratools.geometry;

import java.util.Arrays;

/**
 * Small 3D helpers. No geometry library beyond the arithmetic a plane fit and a volume
 * need.
 */
final class Math3 {

	private Math3() {
	}

	static double[] sub(double[] a, double[] b) {
		return new double[] { a[0] - b[0], a[1] - b[1], a[2] - b[2] };
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] cross(double[] a, double[] b) {
		return new double[] { a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0] };
	}

	static double len(double[] a) {
		return Math.sqrt(dot(a, a));
	}

	static double[] normalize(double[] a) {
		double length = len(a);
		if (length == 0) {
			return new double[] { 0, 0, 0 };
		}
		return new double[] { a[0] / length, a[1] / length, a[2] / length };
	}

	static boolean near(double[] a, double[] b, double eps) {
		return dist(a, b) <= eps;
	}

	static double dist(double[] a, double[] b) {
		return len(sub(a, b));
	}

	static double eps(double[][] xyz) {
		double scale = 1;
		for (double[] p : xyz) {
			scale = Math.max(scale, Math.max(Math.abs(p[0]), Math.max(Math.abs(p[1]), Math.abs(p[2]))));
		}
		return 1e-9 * scale;
	}

	/**
	 * Unit normal of the least-squares plane, or null when the points do not span a
	 * plane.
	 */
	static double[] planeNormal(double[][] points) {
		if (points.length < 3) {
			return null;
		}
		double[] c = centroid(points);
		double xx = 0;
		double xy = 0;
		double xz = 0;
		double yy = 0;
		double yz = 0;
		double zz = 0;
		for (double[] p : points) {
			double x = p[0] - c[0];
			double y = p[1] - c[1];
			double z = p[2] - c[2];
			xx += x * x;
			xy += x * y;
			xz += x * z;
			yy += y * y;
			yz += y * z;
			zz += z * z;
		}
		if (xx + yy + zz == 0) {
			return null;
		}
		return normalize(smallestEigenvector(xx, xy, xz, yy, yz, zz));
	}

	static double[] centroid(double[][] points) {
		double x = 0;
		double y = 0;
		double z = 0;
		for (double[] p : points) {
			x += p[0];
			y += p[1];
			z += p[2];
		}
		double n = points.length;
		return new double[] { x / n, y / n, z / n };
	}

	static double maxDistance(double[][] points, double[] unitNormal) {
		double[] c = centroid(points);
		double max = 0;
		for (double[] p : points) {
			max = Math.max(max, Math.abs(dot(sub(p, c), unitNormal)));
		}
		return max;
	}

	/** Two axes on the plane, so a ring can be tested in 2D. */
	static double[][] planeAxes(double[] normal) {
		double hx = (Math.abs(normal[0]) < 0.9) ? 1 : 0;
		double hy = (Math.abs(normal[0]) < 0.9) ? 0 : 1;
		double[] u = normalize(cross(new double[] { hx, hy, 0 }, normal));
		double[] v = cross(normal, u);
		return new double[][] { u, v };
	}

	static double[] project(double[] point, double[] origin, double[] u, double[] v) {
		double[] d = sub(point, origin);
		return new double[] { dot(d, u), dot(d, v) };
	}

	static double shoelace(double[][] xy) {
		double sum = 0;
		for (int i = 0; i < xy.length; i++) {
			double[] p = xy[i];
			double[] q = xy[(i + 1) % xy.length];
			sum += p[0] * q[1] - q[0] * p[1];
		}
		return sum / 2.0;
	}

	/**
	 * Twice the projected area, as a vector. The divergence formula divides the sum by 6.
	 */
	static double[] newell(int[] ring, double[][] xyz) {
		double nx = 0;
		double ny = 0;
		double nz = 0;
		for (int i = 0; i < ring.length; i++) {
			double[] p = xyz[ring[i]];
			double[] q = xyz[ring[(i + 1) % ring.length]];
			nx += (p[1] - q[1]) * (p[2] + q[2]);
			ny += (p[2] - q[2]) * (p[0] + q[0]);
			nz += (p[0] - q[0]) * (p[1] + q[1]);
		}
		return new double[] { nx, ny, nz };
	}

	static double volume(Face[] faces, double[][] xyz) {
		double sum = 0;
		for (Face face : faces) {
			if (face.rings().length == 0 || face.rings()[0].length == 0) {
				continue;
			}
			double[] n = newell(face.rings()[0], xyz);
			for (int h = 1; h < face.rings().length; h++) {
				double[] hole = newell(face.rings()[h], xyz);
				n[0] -= hole[0];
				n[1] -= hole[1];
				n[2] -= hole[2];
			}
			double[] p = xyz[face.rings()[0][0]];
			sum += dot(p, n);
		}
		return sum / 6.0;
	}

	static double angleDegrees(double[] a, double[] b) {
		double denom = len(a) * len(b);
		if (denom == 0) {
			return 0;
		}
		double cos = Math.abs(dot(a, b) / denom);
		cos = Math.min(1, cos);
		return Math.toDegrees(Math.acos(cos));
	}

	private static double[] smallestEigenvector(double xx, double xy, double xz, double yy, double yz, double zz) {
		double[][] m = { { xx, xy, xz }, { xy, yy, yz }, { xz, yz, zz } };
		double[][] v = { { 1, 0, 0 }, { 0, 1, 0 }, { 0, 0, 1 } };
		for (int iter = 0; iter < 16; iter++) {
			int p = 0;
			int q = 1;
			double best = Math.abs(m[0][1]);
			if (Math.abs(m[0][2]) > best) {
				best = Math.abs(m[0][2]);
				p = 0;
				q = 2;
			}
			if (Math.abs(m[1][2]) > best) {
				best = Math.abs(m[1][2]);
				p = 1;
				q = 2;
			}
			if (best < 1e-15) {
				break;
			}
			jacobi(m, v, p, q);
		}
		int axis = 0;
		if (m[1][1] < m[axis][axis]) {
			axis = 1;
		}
		if (m[2][2] < m[axis][axis]) {
			axis = 2;
		}
		return new double[] { v[0][axis], v[1][axis], v[2][axis] };
	}

	private static void jacobi(double[][] m, double[][] v, int p, int q) {
		double apq = m[p][q];
		double tau = (m[q][q] - m[p][p]) / (2 * apq);
		double t = Math.copySign(1.0, tau) / (Math.abs(tau) + Math.sqrt(1 + tau * tau));
		double c = 1 / Math.sqrt(1 + t * t);
		double s = t * c;
		m[p][p] -= t * apq;
		m[q][q] += t * apq;
		m[p][q] = 0;
		m[q][p] = 0;
		for (int k = 0; k < 3; k++) {
			if (k != p && k != q) {
				double mkp = m[k][p];
				double mkq = m[k][q];
				m[k][p] = c * mkp - s * mkq;
				m[p][k] = m[k][p];
				m[k][q] = s * mkp + c * mkq;
				m[q][k] = m[k][q];
			}
			double vp = v[k][p];
			double vq = v[k][q];
			v[k][p] = c * vp - s * vq;
			v[k][q] = s * vp + c * vq;
		}
	}

	static int dominantAxis(double[] v) {
		int axis = 0;
		if (Math.abs(v[1]) > Math.abs(v[axis])) {
			axis = 1;
		}
		if (Math.abs(v[2]) > Math.abs(v[axis])) {
			axis = 2;
		}
		return axis;
	}

	static double[] copy(double[] p) {
		return Arrays.copyOf(p, 3);
	}

}
