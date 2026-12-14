package org.alexmond.tesseratools.geometry;

/** One polygon: the first ring is the exterior, and any further rings are holes. */
final class Face {

	private final int[][] rings;

	Face(int[][] rings) {
		this.rings = new int[rings.length][];
		for (int i = 0; i < rings.length; i++) {
			this.rings[i] = rings[i].clone();
		}
	}

	int[][] rings() {
		int[][] copy = new int[this.rings.length][];
		for (int i = 0; i < this.rings.length; i++) {
			copy[i] = this.rings[i].clone();
		}
		return copy;
	}

	int ringCount() {
		return this.rings.length;
	}

}
