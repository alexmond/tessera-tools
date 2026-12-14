package org.alexmond.tesseratools.geometry;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeometrySolidTest {

	@Test
	void aCubeIsClosedAndOutward() {
		assertThat(Cities.check(Cities.solid(Cities.CUBE_SHELL)).getIssues()).isEmpty();
	}

	@Test
	void anInsideOutCubeAndAnOpenCubeFail() {
		assertThat(Cities.check(Cities.solid(Cities.REVERSED_SHELL)).has(GeometryCode.WRONG_ORIENTATION_SHELL))
			.isTrue();
		String open = "[[[0,3,2,1]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]";
		GeometryReport report = Cities.check(Cities.solid(open));
		assertThat(report.has(GeometryCode.SHELL_NOT_CLOSED)).isTrue();
		assertThat(report.has(GeometryCode.NON_MANIFOLD)).isFalse();
	}

	@Test
	void oneFlippedFaceAndAFinAreNotAManifoldShell() {
		String flipped = "[[[0,3,2,1]],[[4,7,6,5]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]";
		assertThat(Cities.check(Cities.solid(flipped)).has(GeometryCode.POLYGON_WRONG_ORIENTATION)).isTrue();
		String vertices = Cities.CUBE_VERTICES + ",[0,0,-1],[1,0,-1]";
		String shell = Cities.CUBE_SHELL.substring(0, Cities.CUBE_SHELL.length() - 1) + ",[[0,1,9,8]]]";
		GeometryReport fin = Cities.check(Cities.city(Cities.geometry("b", "Solid", "[" + shell + "]"), vertices));
		assertThat(fin.has(GeometryCode.NON_MANIFOLD)).isTrue();
	}

	@Test
	void twoSeparateTetrasInOneShellAreTwoComponents() {
		String vertices = "[0,0,0],[1,0,0],[0,1,0],[0,0,1],[3,0,0],[4,0,0],[3,1,0],[3,0,1]";
		String shell = "[[[0,2,1]],[[0,1,3]],[[1,2,3]],[[2,0,3]],[[4,6,5]],[[4,5,7]],[[5,6,7]],[[6,4,7]]]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "Solid", "[" + shell + "]"), vertices))
			.has(GeometryCode.MULTIPLE_COMPONENTS)).isTrue();
	}

	@Test
	void aShellNeedsFourPolygons() {
		String shell = "[[[0,2,1]],[[0,1,3]],[[1,2,3]]]";
		String vertices = "[0,0,0],[1,0,0],[0,1,0],[0,0,1]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "Solid", "[" + shell + "]"), vertices))
			.has(GeometryCode.TOO_FEW_POLYGONS)).isTrue();
	}

	@Test
	void aShellWhoseFacesCutThroughEachOtherIsRejected() {
		String vertices = Cities.CUBE_VERTICES + ",[0.5,0.5,-1]";
		String shell = "[[[0,3,2,1]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]],[[4,5,8]],[[5,6,8]],[[6,7,8]],[[7,4,8]]]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "Solid", "[" + shell + "]"), vertices))
			.has(GeometryCode.SHELL_SELF_INTERSECTION)).isTrue();
	}

	@Test
	void aCavityMustLieInsideAndPointIntoTheHole() {
		assertThat(Cities.check(cavity(0.2, 0)).getIssues()).isEmpty();
		assertThat(Cities.check(cavity(0.2, 5)).has(GeometryCode.INNER_SHELL_OUTSIDE)).isTrue();
		assertThat(Cities.check(cavity(0.5, 0)).has(GeometryCode.INTERSECTION_SHELLS)).isTrue();
	}

	@Test
	void aRepeatedShellIsADuplicateAndARepeatedSolidIsOnlyAnErrorInAComposite() {
		String twice = "[" + Cities.CUBE_SHELL + "," + Cities.CUBE_SHELL + "]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "Solid", twice), Cities.CUBE_VERTICES))
			.has(GeometryCode.DUPLICATED_SHELLS)).isTrue();
		String multi = "[[" + Cities.CUBE_SHELL + "],[" + Cities.CUBE_SHELL + "]]";
		assertThat(
				Cities.check(Cities.city(Cities.geometry("b", "MultiSolid", multi), Cities.CUBE_VERTICES)).getIssues())
			.isEmpty();
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "CompositeSolid", multi), Cities.CUBE_VERTICES))
			.has(GeometryCode.DUPLICATED_SOLIDS)).isTrue();
	}

	@Test
	void aCompositeSurfaceMayBeOpenAndMustBeOnePiece() {
		String open = "[[[0,3,2,1]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "CompositeSurface", open), Cities.CUBE_VERTICES))
			.getIssues()).isEmpty();
		String split = "[[[0,1,2,3]],[[4,5,6,7]]]";
		String vertices = "[0,0,0],[1,0,0],[1,1,0],[0,1,0],[3,0,0],[4,0,0],[4,1,0],[3,1,0]";
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "CompositeSurface", split), vertices))
			.has(GeometryCode.MULTIPLE_COMPONENTS)).isTrue();
		assertThat(Cities.check(Cities.city(Cities.geometry("b", "MultiSurface", split), vertices)).getIssues())
			.isEmpty();
	}

	private static String cavity(double low, double shift) {
		double high = low + 0.6;
		String inner = v(low + shift, low, low) + "," + v(high + shift, low, low) + "," + v(high + shift, high, low)
				+ "," + v(low + shift, high, low) + "," + v(low + shift, low, high) + "," + v(high + shift, low, high)
				+ "," + v(high + shift, high, high) + "," + v(low + shift, high, high);
		// Wound so the inner volume is negative: normals point into the cavity.
		String innerShell = "[[[8,9,10,11]],[[12,15,14,13]],[[8,12,13,9]],[[11,10,14,15]],[[8,11,15,12]],[[9,13,14,10]]]";
		String boundaries = "[" + Cities.CUBE_SHELL + "," + innerShell + "]";
		return Cities.city(Cities.geometry("b", "Solid", boundaries), Cities.CUBE_VERTICES + "," + inner);
	}

	private static String v(double x, double y, double z) {
		return "[" + x + "," + y + "," + z + "]";
	}

}
