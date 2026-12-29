package org.alexmond.tesseratools.geometry;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The quick overlap test may only say "no" when the JTS overlap area is at most eps.
 */
class TrianglesOverlapTest {

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private static final double EPS = 0.001;

	@Test
	void quickNoAgreesWithJtsOnGridTriangles() {
		// A small grid makes shared vertices, shared edges, and touching pairs common.
		assertAgrees(new Random(7), 4, 1.0, 200_000);
	}

	@Test
	void quickNoAgreesWithJtsOnFineTriangles() {
		assertAgrees(new Random(11), 0, 0.0, 200_000);
	}

	@Test
	void quickTestSkipsMostPairs() {
		double[] a = { 0, 0 };
		double[] b = { 1, 0 };
		double[] c = { 0, 1 };
		assertThat(
				Triangles.mayOverlap(a, b, c, new double[] { 5, 5 }, new double[] { 6, 5 }, new double[] { 5, 6 }, EPS))
			.isFalse();
		assertThat(Triangles.mayOverlap(a, b, c, b, new double[] { 1, 1 }, c, EPS)).isFalse();
		assertThat(Triangles.mayOverlap(a, b, c, new double[] { 0.1, 0.1 }, new double[] { 2, 0.1 },
				new double[] { 0.1, 2 }, EPS))
			.isTrue();
	}

	/**
	 * A surface of two triangles gives what the test of that pair gives. The one
	 * difference allowed: a pair whose boxes are apart does not meet, whatever rounding
	 * makes of two planes that are nearly one.
	 */
	@Test
	void aSurfaceGivesWhatEachPairGives() {
		Random random = new Random(13);
		int[][] first = { { 0, 1, 2 } };
		int[][] second = { { 3, 4, 5 } };
		int[][] both = { first[0], second[0] };
		int meet = 0;
		int wrong = 0;
		for (int n = 0; n < 300_000; n++) {
			double height = (n % 3 == 0) ? 3 : (n % 3 == 1) ? 3 * EPS : 0;
			double[][] p = new double[6][];
			for (int i = 0; i < 6; i++) {
				p[i] = new double[] { random.nextInt(4), random.nextInt(4), height * random.nextDouble() };
			}
			boolean pair = Triangles.shellsIntersect(first, second, p, EPS);
			boolean expected = pair && !apart(p);
			wrong += (pair && !expected) ? 1 : 0;
			assertThat(Triangles.anyProperIntersection(both, p, EPS)).isEqualTo(expected);
			meet += expected ? 1 : 0;
		}
		assertThat(meet).isBetween(30_000, 270_000);
		assertThat(wrong).as("pairs that are apart, which the test of one pair reports").isPositive();
	}

	private static boolean apart(double[][] p) {
		for (int k = 0; k < 3; k++) {
			int axis = k;
			double[] one = Stream.of(p[0], p[1], p[2]).mapToDouble((q) -> q[axis]).sorted().toArray();
			double[] two = Stream.of(p[3], p[4], p[5]).mapToDouble((q) -> q[axis]).sorted().toArray();
			if (one[0] > two[2] + 4 * EPS || two[0] > one[2] + 4 * EPS) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A ground of 80,000 triangles, and the same with one triangle that cuts through it.
	 */
	@Test
	@Timeout(20)
	void aLargeGroundIsTestedInSeconds() {
		int side = 200;
		double[][] xyz = new double[(side + 1) * (side + 1) + 3][];
		for (int i = 0; i < xyz.length - 3; i++) {
			int x = i % (side + 1);
			int y = i / (side + 1);
			xyz[i] = new double[] { x, y, Math.sin(x * 0.1) + Math.cos(y * 0.1) };
		}
		xyz[xyz.length - 3] = new double[] { 150.2, 150.2, -5 };
		xyz[xyz.length - 2] = new double[] { 150.4, 150.2, 5 };
		xyz[xyz.length - 1] = new double[] { 150.3, 150.4, 5 };
		int[][] tris = new int[2 * side * side + 1][];
		int n = 0;
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				int at = y * (side + 1) + x;
				tris[n++] = new int[] { at, at + 1, at + side + 2 };
				tris[n++] = new int[] { at, at + side + 2, at + side + 1 };
			}
		}
		tris[n] = new int[] { xyz.length - 3, xyz.length - 2, xyz.length - 1 };
		assertThat(Triangles.anyProperIntersection(Arrays.copyOf(tris, n), xyz, 1e-6)).isFalse();
		assertThat(Triangles.anyProperIntersection(tris, xyz, 1e-6)).isTrue();
	}

	private static void assertAgrees(Random random, int grid, double step, int pairs) {
		int quickNo = 0;
		for (int n = 0; n < pairs; n++) {
			double[][] p = new double[6][];
			for (int i = 0; i < 6; i++) {
				p[i] = (grid > 0) ? new double[] { random.nextInt(grid) * step, random.nextInt(grid) * step }
						: new double[] { random.nextDouble() * 3, random.nextDouble() * 3 };
			}
			// Production drops zero-area triangles before this test.
			if (twiceArea(p[0], p[1], p[2]) == 0 || twiceArea(p[3], p[4], p[5]) == 0) {
				continue;
			}
			if (Triangles.mayOverlap(p[0], p[1], p[2], p[3], p[4], p[5], EPS)) {
				continue;
			}
			quickNo++;
			assertThat(area(p)).as("pair %d", n).isLessThanOrEqualTo(EPS);
		}
		assertThat(quickNo).isPositive();
	}

	private static double twiceArea(double[] a, double[] b, double[] c) {
		return (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
	}

	private static double area(double[][] p) {
		try {
			return triangle(p[0], p[1], p[2]).intersection(triangle(p[3], p[4], p[5])).getArea();
		}
		catch (IllegalArgumentException ex) {
			return 0;
		}
	}

	private static Polygon triangle(double[] a, double[] b, double[] c) {
		Coordinate[] coords = { new Coordinate(a[0], a[1]), new Coordinate(b[0], b[1]), new Coordinate(c[0], c[1]),
				new Coordinate(a[0], a[1]) };
		return FACTORY.createPolygon(coords);
	}

}
