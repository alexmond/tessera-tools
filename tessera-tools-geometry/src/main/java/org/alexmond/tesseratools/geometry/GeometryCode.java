package org.alexmond.tesseratools.geometry;

/**
 * One geometry failure. The number is the val3dity catalogue number for the same failure.
 * This library does not wrap the val3dity program.
 */
public enum GeometryCode {

	TOO_FEW_POINTS(101), CONSECUTIVE_POINTS_SAME(102), RING_SELF_INTERSECTION(104), INTERSECTION_RINGS(201),
	DUPLICATED_RINGS(202), NON_PLANAR_DISTANCE(203), NON_PLANAR_NORMALS(204), INNER_RING_OUTSIDE(206),
	INNER_RINGS_NESTED(207), ORIENTATION_RINGS_SAME(208), TOO_FEW_POLYGONS(301), SHELL_NOT_CLOSED(302),
	NON_MANIFOLD(303), MULTIPLE_COMPONENTS(305), SHELL_SELF_INTERSECTION(306), POLYGON_WRONG_ORIENTATION(307),
	INTERSECTION_SHELLS(401), DUPLICATED_SHELLS(402), INNER_SHELL_OUTSIDE(403), WRONG_ORIENTATION_SHELL(405),
	DUPLICATED_SOLIDS(502), INVALID_INPUT(901), EMPTY_PRIMITIVE(902);

	private final int number;

	GeometryCode(int number) {
		this.number = number;
	}

	/**
	 * Catalogue number.
	 * @return the val3dity error number for this failure
	 */
	public int getNumber() {
		return this.number;
	}

}
