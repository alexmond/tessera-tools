package org.alexmond.tesseratools.geometry;

/**
 * Distances for the planarity checks. The defaults match the usual val3dity settings: 1
 * cm from the fitted plane, and 20 degrees between triangle normals.
 */
public final class GeometryTolerances {

	private final double planarityDistance;

	private final double normalDegrees;

	private GeometryTolerances(double planarityDistance, double normalDegrees) {
		this.planarityDistance = planarityDistance;
		this.normalDegrees = normalDegrees;
	}

	public static GeometryTolerances defaults() {
		return new GeometryTolerances(0.01, 20.0);
	}

	/**
	 * Tolerances with the given limits.
	 * @param planarityDistance maximum distance from a vertex to the fitted plane, in the
	 * file's units
	 * @param normalDegrees maximum angle between a triangle normal and the fitted plane
	 * @return the tolerances
	 */
	public static GeometryTolerances of(double planarityDistance, double normalDegrees) {
		if (planarityDistance < 0 || normalDegrees < 0 || Double.isNaN(planarityDistance)
				|| Double.isNaN(normalDegrees)) {
			throw new IllegalArgumentException("Tolerances must be zero or positive");
		}
		return new GeometryTolerances(planarityDistance, normalDegrees);
	}

	double planarityDistance() {
		return this.planarityDistance;
	}

	double normalDegrees() {
		return this.normalDegrees;
	}

}
