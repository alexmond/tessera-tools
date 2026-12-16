package org.alexmond.tesseratools.tessera;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

import static org.assertj.core.api.Assertions.assertThat;

class TesseraChecksTest {

	@Test
	void eachRuleBecomesAFindingWithItsCodeAndObject() {
		FormatReport report = new FormatReport(Map.of("f1", List.of("g")), Map.of("o2", List.of("c")),
				Map.of("t5", List.of("t")), List.of("s"), Map.of("o3", List.of("p")), List.of("j"),
				List.of("o4: a door is a part of a Building, not of Road", "no colon"));
		List<Finding> findings = TesseraChecks.findings(report);
		assertThat(findings).extracting(Finding::getCode)
			.containsExactly("schema-geojson", "schema-cityjson", "copy", "twin", "stamp", "cjval", "tree", "tree");
		assertThat(findings).extracting(Finding::getPath).containsExactly("f1", "o2", "o3", "t5", "", "", "o4", "");
		assertThat(findings.get(6).getMessage()).isEqualTo("a door is a part of a Building, not of Road");
		assertThat(report.ok()).isFalse();
	}

	@Test
	void cjvalWarningsArePassedOnAsWarningsOfTheMainFileAndOfACopy() throws Exception {
		String reds;
		try (java.io.InputStream in = TesseraChecksTest.class.getResourceAsStream("/g02-geometry-reds.city.json")) {
			reds = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		TesseraValidator validator = new TesseraValidator();
		CheckResult main = TesseraChecks.file(validator, null).check(reds);
		assertThat(main.getFindings()).filteredOn(Finding::isWarning).hasSize(4).allSatisfy((finding) -> {
			assertThat(finding.getCode()).isEqualTo("cjval-warning");
			assertThat(finding.getMessage()).startsWith("duplicate_vertices: Vertex (23000, ");
		});
		assertThat(main.hasWarnings()).isTrue();
		CheckResult copy = TesseraChecks
			.copy(validator, org.alexmond.tesseratools.cjval.json.Jsons.mapper().readTree(reds))
			.check(reds);
		assertThat(copy.getFindings()).filteredOn(Finding::isWarning)
			.extracting(Finding::getCode)
			.containsExactly("cjval-warning", "cjval-warning", "cjval-warning", "cjval-warning");
		FormatReport warned = new FormatReport(Map.of(), Map.of(), Map.of(), List.of(), Map.of(), List.of(), List.of(),
				List.of(), List.of("unused_vertices: 3 vertices are unused"));
		assertThat(warned.ok()).as("a warning does not fail the check").isTrue();
		assertThat(TesseraChecks.findings(warned)).singleElement().satisfies((finding) -> {
			assertThat(finding.isWarning()).isTrue();
			assertThat(finding.getCode()).as("not the errors' code, so a waiver keeps them apart")
				.isEqualTo("cjval-warning");
		});
	}

	@Test
	void brokenJsonIsASyntaxFinding() {
		TesseraValidator validator = new TesseraValidator();
		CheckResult main = TesseraChecks.file(validator, null).check("{");
		assertThat(main.getName()).isEqualTo("tessera");
		assertThat(main.getFindings().get(0).getCode()).isEqualTo("json_syntax");
		CheckResult copy = TesseraChecks.copy(validator, validator.stamp()).check("[");
		assertThat(copy.getName()).isEqualTo("tessera-copy");
		assertThat(copy.isValid()).isFalse();
	}

}
