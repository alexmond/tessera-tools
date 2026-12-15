package org.alexmond.tesseratools.geometry;

import java.util.Random;

import org.junit.jupiter.api.Test;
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
