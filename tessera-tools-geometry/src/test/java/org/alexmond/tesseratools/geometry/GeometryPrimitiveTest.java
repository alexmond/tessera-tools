package org.alexmond.tesseratools.geometry;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeometryPrimitiveTest {

	@Test
	void aFileThatIsNotCityJsonIsRejected() {
		assertThat(Cities.check("[]").has(GeometryCode.INVALID_INPUT)).isTrue();
		assertThat(Cities.check("{\"type\":\"Feature\"}").has(GeometryCode.INVALID_INPUT)).isTrue();
		assertThat(Cities.check("{").has(GeometryCode.INVALID_INPUT)).isTrue();
	}

	@Test
	void anEmptySolidAndABadIndexAreRejected() {
		assertThat(code("Solid", "[]", "[0,0,0]")).isEqualTo(GeometryCode.EMPTY_PRIMITIVE);
		assertThat(code("MultiSurface", "[[[0,5]]]", "[0,0,0],[1,0,0]")).isEqualTo(GeometryCode.INVALID_INPUT);
	}

	@Test
	void ringsNeedThreeDistinctPointsAndMustNotCross() {
		assertThat(code("MultiSurface", "[[[0,1]]]", "[0,0,0],[1,0,0]")).isEqualTo(GeometryCode.TOO_FEW_POINTS);
		assertThat(code("MultiSurface", "[[[0,1,1,2]]]", "[0,0,0],[1,0,0],[0,1,0]"))
			.isEqualTo(GeometryCode.CONSECUTIVE_POINTS_SAME);
		assertThat(code("MultiSurface", "[[[0,1,2,3]]]", "[0,0,0],[1,0,0],[0,1,0],[1,1,0]"))
			.isEqualTo(GeometryCode.RING_SELF_INTERSECTION);
	}

	@Test
	void aFaceMustBePlanarAndAFoldIsCaughtWhenThePointsAreClose() {
		assertThat(code("MultiSurface", "[[[0,1,2,3]]]", "[0,0,0],[1,0,0],[1,1,0],[0,1,1]"))
			.isEqualTo(GeometryCode.NON_PLANAR_DISTANCE);
		GeometryReport fold = Cities.check(Cities.city(Cities.geometry("s", "MultiSurface", "[[[0,1,2,3]]]"),
				"[0,0,0],[0.002,0,0],[0.002,0.002,0.002],[0,0.002,0]"));
		assertThat(fold.has(GeometryCode.NON_PLANAR_DISTANCE)).isFalse();
		assertThat(fold.has(GeometryCode.NON_PLANAR_NORMALS)).isTrue();
	}

	@Test
	void holesMustSitInsideTheOuterRingAndWindTheOtherWay() {
		String outer = "[0,0,0],[4,0,0],[4,4,0],[0,4,0]";
		String hole = "[1,1,0],[1,2,0],[2,2,0],[2,1,0]";
		assertThat(code("MultiSurface", "[[[0,1,2,3],[4,5,6,7],[4,5,6,7]]]", outer + "," + hole))
			.isEqualTo(GeometryCode.DUPLICATED_RINGS);
		assertThat(code("MultiSurface", "[[[0,1,2,3],[4,5,6,7]]]", outer + ",[10,10,0],[10,11,0],[11,11,0],[11,10,0]"))
			.isEqualTo(GeometryCode.INNER_RING_OUTSIDE);
		String crossing = "[0,0,0],[3,0,0],[3,3,0],[0,3,0],[2,1,0],[2,2,0],[4,2,0],[4,1,0]";
		assertThat(code("MultiSurface", "[[[0,1,2,3],[4,5,6,7]]]", crossing))
			.isEqualTo(GeometryCode.INTERSECTION_RINGS);
		assertThat(code("MultiSurface", "[[[0,1,2,3],[4,5,6,7]]]", outer + ",[1,1,0],[2,1,0],[2,2,0],[1,2,0]"))
			.isEqualTo(GeometryCode.ORIENTATION_RINGS_SAME);
	}

	@Test
	void aHoleInsideAnotherHoleIsRejected() {
		String vertices = "[0,0,0],[6,0,0],[6,6,0],[0,6,0],[1,1,0],[1,5,0],[5,5,0],[5,1,0],[2,2,0],[2,3,0],[3,3,0],[3,2,0]";
		assertThat(code("MultiSurface", "[[[0,1,2,3],[4,5,6,7],[8,9,10,11]]]", vertices))
			.isEqualTo(GeometryCode.INNER_RINGS_NESTED);
	}

	@Test
	void theTransformIsAppliedBeforeThePlanarityDistance() {
		String vertices = "[0,0,0],[1000,0,0],[1000,1000,0],[0,1000,5]";
		String face = Cities.geometry("s", "MultiSurface", "[[[0,1,2,3]]]");
		GeometryReport scaled = Cities
			.check(Cities.city(face, vertices, "{\"scale\":[0.001,0.001,0.001],\"translate\":[0,0,0]}"));
		assertThat(scaled.getIssues()).isEmpty();
		assertThat(Cities.check(Cities.city(face, vertices)).has(GeometryCode.NON_PLANAR_DISTANCE)).isTrue();
	}

	@Test
	void pointsLinesAndTemplatesAreLeftAlone() {
		String objects = "\"p\":{\"type\":\"Building\",\"geometry\":[{\"type\":\"MultiPoint\",\"boundaries\":[0]}]}";
		assertThat(Cities.check(Cities.city(objects, "[0,0,0]")).getIssues()).isEmpty();
		String template = "\"g\":{\"type\":\"Building\",\"geometry\":[{\"type\":\"GeometryInstance\",\"template\":0,\"boundaries\":[0]}]}";
		assertThat(Cities.check(Cities.city(template, Cities.CUBE_VERTICES)).getIssues()).isEmpty();
	}

	@Test
	void aStandardAttributeDoesNotChangeTheGeometryResult() {
		String objects = "\"b\":{\"type\":\"Building\",\"attributes\":{\"name\":\"hall\"},\"geometry\":[{\"type\":\"Solid\",\"boundaries\":["
				+ Cities.CUBE_SHELL + "]}]}";
		GeometryReport report = Cities.check(Cities.city(objects, Cities.CUBE_VERTICES));
		assertThat(report.getIssues()).isEmpty();
		assertThat(report.notChecked()).containsExactly(205, 404, 501, 503, 601);
	}

	@Test
	void negativeTolerancesAreRejected() {
		assertThatThrownBy(() -> GeometryTolerances.of(-1, 20)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> GeometryValidator.validate((JsonNode) null, null))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private static GeometryCode code(String type, String boundaries, String vertices) {
		GeometryReport report = Cities.check(Cities.city(Cities.geometry("s", type, boundaries), vertices));
		assertThat(report.getIssues()).isNotEmpty();
		return report.getIssues().get(0).getCode();
	}

}
