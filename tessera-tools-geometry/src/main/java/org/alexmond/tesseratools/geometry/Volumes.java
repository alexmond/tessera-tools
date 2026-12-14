package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.geometry.core.RegionLocation;
import org.apache.commons.geometry.euclidean.threed.Planes;
import org.apache.commons.geometry.euclidean.threed.RegionBSPTree3D;
import org.apache.commons.geometry.euclidean.threed.Triangle3D;
import org.apache.commons.geometry.euclidean.threed.Vector3D;
import org.apache.commons.numbers.core.Precision;

/**
 * Inside and outside a closed shell, using an Apache Commons Geometry volume. The shell
 * faces must wind outward: the volume's interior is the minus side of those faces.
 */
final class Volumes {

	private Volumes() {
	}

	/**
	 * A volume for these triangles, or null when none of them span a plane.
	 */
	static RegionBSPTree3D tree(int[][] tris, double[][] xyz, double eps) {
		Precision.DoubleEquivalence precision = Precision.doubleEquivalenceOfEpsilon(eps);
		List<Triangle3D> faces = new ArrayList<>();
		double volume = 0;
		for (int[] tri : tris) {
			Vector3D a = point(xyz[tri[0]]);
			Vector3D b = point(xyz[tri[1]]);
			Vector3D c = point(xyz[tri[2]]);
			try {
				faces.add(Planes.triangleFromVertices(a, b, c, precision));
				volume += a.dot(b.cross(c));
			}
			catch (IllegalArgumentException ex) {
				continue;
			}
		}
		if (faces.isEmpty()) {
			return null;
		}
		RegionBSPTree3D tree = RegionBSPTree3D.from(faces);
		// Triangulation can reverse a face. A negative volume would leave the solid
		// outside.
		if (volume < 0) {
			tree.complement();
		}
		return tree;
	}

	/**
	 * Where {@code point} sits in {@code tree}. A point on a triangle is
	 * {@link Triangles.Where#BOUNDARY} before the volume is asked.
	 */
	static Triangles.Where locate(RegionBSPTree3D tree, double[] point, int[][] tris, double[][] xyz, double eps) {
		if (Triangles.boundary(point, tris, xyz, eps)) {
			return Triangles.Where.BOUNDARY;
		}
		RegionLocation location = tree.classify(point(point));
		if (location == RegionLocation.INSIDE) {
			return Triangles.Where.INSIDE;
		}
		if (location == RegionLocation.BOUNDARY) {
			return Triangles.Where.BOUNDARY;
		}
		return Triangles.Where.OUTSIDE;
	}

	private static Vector3D point(double[] xyz) {
		return Vector3D.of(xyz[0], xyz[1], xyz[2]);
	}

}
