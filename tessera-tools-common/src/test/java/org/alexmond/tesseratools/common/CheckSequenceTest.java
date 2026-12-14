package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckSequenceTest {

	@Test
	void runsEveryCheckInOrder() {
		List<String> seen = new ArrayList<>();
		SequenceResult result = CheckSequence.of(named("first", true), named("second", true)).run("text");
		assertThat(result.isValid()).isTrue();
		assertThat(result.getResults()).extracting(CheckResult::getName).containsExactly("first", "second");
		assertThat(result.result("second").ran()).isTrue();
		assertThat(result.result("missing")).isNull();
		CheckSequence.of(record(seen, "a"), record(seen, "b")).run("city");
		assertThat(seen).containsExactly("a", "b");
	}

	@Test
	void anErrorFailsTheFileAndAWarningDoesNot() {
		Check error = fixed("schema",
				CheckResult.of("schema", List.of(Finding.error("syntax", "", "broken")), List.of()));
		SequenceResult failed = CheckSequence.of(error).run("{}");
		assertThat(failed.isValid()).isFalse();
		assertThat(CheckReportText.status(failed)).isEqualTo("File is invalid");
		assertThat(CheckReportText.lines(failed)).containsExactly("schema: syntax: broken");

		Check warning = fixed("schema",
				CheckResult.of("schema", List.of(Finding.warning("extra", "root", "unknown")), List.of("205")));
		SequenceResult warned = CheckSequence.of(warning).run("{}");
		assertThat(warned.isValid()).isTrue();
		assertThat(warned.hasWarnings()).isTrue();
		assertThat(CheckReportText.status(warned)).isEqualTo("File is valid but has warnings");
		assertThat(CheckReportText.lines(warned)).containsExactly("schema: extra root: unknown");
		assertThat(CheckReportText.status(CheckSequence.of(named("ok", true)).run("{}"))).isEqualTo("File is valid");
	}

	@Test
	void stopWhenInvalidSkipsTheRest() {
		List<String> seen = new ArrayList<>();
		SequenceResult result = CheckSequence.of(named("first", false), record(seen, "second"))
			.stopWhenInvalid()
			.run("x");
		assertThat(result.isValid()).isFalse();
		assertThat(result.result("second").ran()).isFalse();
		assertThat(seen).isEmpty();
		assertThat(result.getResults()).hasSize(2);
	}

	@Test
	void reportUsesOneShape() throws Exception {
		SequenceResult result = CheckSequence
			.of(fixed("geometry",
					CheckResult.of("geometry", List.of(Finding.error("302", "b", "open")), List.of("601"))))
			.run("{}");
		JsonNode report = JsonMapper.builder().build().readTree(CheckReportJson.text("city.json", result));
		assertThat(report.get("type").asString()).isEqualTo("check_report");
		assertThat(report.get("file").asString()).isEqualTo("city.json");
		assertThat(report.get("valid").asBoolean()).isFalse();
		JsonNode validator = report.get("validators").get(0);
		assertThat(validator.get("name").asString()).isEqualTo("geometry");
		assertThat(validator.get("ran").asBoolean()).isTrue();
		assertThat(validator.get("findings").get(0).get("code").asString()).isEqualTo("302");
		assertThat(validator.get("findings").get(0).get("path").asString()).isEqualTo("b");
		assertThat(validator.get("findings").get(0).get("warning").asBoolean()).isFalse();
		assertThat(validator.get("not_checked").get(0).asString()).isEqualTo("601");
		assertThat(CheckReportJson.text(null, CheckSequence.of(named("ok", true)).run("")).contains("\"file\" : \"\""))
			.isTrue();
	}

	@Test
	void rejectsEmptyInput() {
		assertThatThrownBy(() -> CheckSequence.of()).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckSequence.of((Check[]) null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckSequence.of((Check) null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckSequence.of(named("ok", true)).run(null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckResult.of("n", null, List.of())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckResult.of("n", List.of(), null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Finding.error("", "", "m")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Finding.error("c", "", null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckReportText.status(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckReportText.lines(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckReportJson.text("f", null)).isInstanceOf(IllegalArgumentException.class);
		Check broken = new Check() {
			@Override
			public String name() {
				return "broken";
			}

			@Override
			public CheckResult check(String text) {
				return null;
			}
		};
		assertThatThrownBy(() -> CheckSequence.of(broken).run("{}")).isInstanceOf(IllegalArgumentException.class);
	}

	private static Check named(String name, boolean valid) {
		Finding finding = Finding.error("x", "", "no");
		List<Finding> findings = valid ? List.of() : List.of(finding);
		return fixed(name, CheckResult.of(name, findings, List.of()));
	}

	private static Check record(List<String> seen, String name) {
		return new Check() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public CheckResult check(String text) {
				seen.add(name);
				return CheckResult.of(name, List.of(), List.of());
			}
		};
	}

	private static Check fixed(String name, CheckResult result) {
		return new Check() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public CheckResult check(String text) {
				return result;
			}
		};
	}

}
