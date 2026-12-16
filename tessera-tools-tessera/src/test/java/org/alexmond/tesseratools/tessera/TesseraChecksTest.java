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
