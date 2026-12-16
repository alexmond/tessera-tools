package org.alexmond.tesseratools.geometry;

import java.util.List;

import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The closure profile against the Tessera core's red controls (a 1 m cube as a Solid):
 * the good cube passes, a dropped face is 302, a reversed face is 307, a reversed shell
 * is 405, two faces back to back are 301, and two cubes in one shell are 305. Faults the
 * core does not check (planarity, surfaces, self-intersection) are not reported.
 */
class GeometryClosureTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Test
	void theCoresRedControls() {
		assertThat(codes(Cities.solid(Cities.CUBE_SHELL))).isEmpty();
		String dropped = Cities.CUBE_SHELL.replace(",[[1,2,6,5]]]", "]");
		assertThat(codes(Cities.solid(dropped))).contains(302).allMatch(this::closureCode);
		String oneReversed = Cities.CUBE_SHELL.replace("[[1,2,6,5]]", "[[1,5,6,2]]");
		assertThat(codes(Cities.solid(oneReversed))).contains(307).allMatch(this::closureCode);
		assertThat(codes(Cities.solid(Cities.REVERSED_SHELL))).containsExactly(405);
	}

	@Test
	void twoFacesBackToBackAndTwoBodiesInOneShell() {
		assertThat(codes(Cities.solid("[[[0,1,2,3]],[[0,3,2,1]]]"))).contains(301).allMatch(this::closureCode);
		String vertices = Cities.CUBE_VERTICES + ",[3,0,0],[4,0,0],[4,1,0],[3,1,0],[3,0,1],[4,0,1],[4,1,1],[3,1,1]";
		String both = "[[[0,3,2,1]],[[4,5,6,7]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]],[[8,11,10,9]],[[12,13,14,15]],[[8,9,13,12]],[[11,15,14,10]],[[8,12,15,11]],[[9,10,14,13]]]";
		String json = Cities.city(Cities.geometry("b", "Solid", "[" + both + "]"), vertices);
		assertThat(codes(json)).contains(305).allMatch(this::closureCode);
	}

	@Test
	void aFaceFaultDoesNotHideOrAddAClosureFinding() {
		String bent = Cities.CUBE_VERTICES.replace("[1,1,1]", "[1,1,1.3]");
		String json = Cities.city(Cities.geometry("b", "Solid", "[" + Cities.CUBE_SHELL + "]"), bent);
		assertThat(GeometryValidator.validate(json).getIssues()).extracting((i) -> i.getCode().getNumber())
			.contains(203);
		assertThat(codes(json)).isEmpty();
		String bentAndOpen = Cities
			.city(Cities.geometry("b", "Solid", "[" + Cities.CUBE_SHELL.replace(",[[1,2,6,5]]]", "]") + "]"), bent);
		assertThat(codes(bentAndOpen)).contains(302);
	}

	@Test
	void anEmptySolidOrShellDoesNotPass() {
		for (String boundaries : java.util.List.of("[]", "[[]]")) {
			String json = Cities.city(Cities.geometry("b", "Solid", boundaries), Cities.CUBE_VERTICES);
			assertThat(codes(json)).as(boundaries).isNotEmpty();
		}
	}

	@Test
	void surfacesAreNotRead() {
		String bent = Cities.CUBE_VERTICES.replace("[1,1,1]", "[1,1,1.3]");
		String json = Cities.city(Cities.geometry("t", "CompositeSurface", Cities.CUBE_SHELL), bent);
		assertThat(GeometryValidator.validate(json).getIssues()).isNotEmpty();
		assertThat(codes(json)).isEmpty();
	}

	@Test
	void everySolidOfAMultiOrCompositeSolidIsJudged() {
		String multi = "[[" + Cities.CUBE_SHELL + "],[" + Cities.REVERSED_SHELL + "]]";
		for (String type : List.of("MultiSolid", "CompositeSolid")) {
			String json = Cities.city(Cities.geometry("b", type, multi), Cities.CUBE_VERTICES);
			assertThat(codes(json)).as(type).containsExactly(405);
		}
	}

	@Test
	void theCheckIsNamedGeometryAndSaysWhichProfileRan() {
		CheckResult result = GeometryChecks.closure().check(Cities.solid(Cities.REVERSED_SHELL));
		assertThat(result.getName()).isEqualTo("geometry");
		assertThat(result.notChecked()).containsExactly(GeometryChecks.CLOSURE_ONLY);
		assertThat(result.getFindings()).extracting(Finding::getCode).containsExactly("405");
		assertThat(result.getFindings()).extracting(Finding::getPath).containsExactly("b");
		CheckResult broken = GeometryChecks.closure().check("{");
		assertThat(broken.getFindings()).extracting(Finding::getCode).containsExactly("901");
	}

	private boolean closureCode(int code) {
		return code == 301 || code == 302 || code == 303 || code == 305 || code == 307 || code == 405;
	}

	private static List<Integer> codes(String json) {
		return GeometryValidator.closure(MAPPER.readTree(json))
			.getIssues()
			.stream()
			.map((issue) -> issue.getCode().getNumber())
			.toList();
	}

}
