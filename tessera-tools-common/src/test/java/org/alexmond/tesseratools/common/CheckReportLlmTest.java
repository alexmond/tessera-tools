package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckReportLlmTest {

	private static final CheckReportLlm.Labels LABELS = CheckReportLlm.Labels.of("geometry",
			Map.of("405", "wrong orientation shell"));

	@Test
	void aVerdictThenCountsThenOneSectionPerRule() {
		SequenceResult result = result(
				CheckResult.of("geometry",
						List.of(Finding.error("405", "b", "points the wrong way"),
								Finding.error("405", "a", "points the wrong way"),
								Finding.error("102", "a", "face 0 repeats a point")),
						List.of("205")),
				CheckResult.of("cjval",
						List.of(Finding.warning("duplicate_vertices", "", "Vertex (1, 2, 3) duplicated")), List.of()));
		assertThat(CheckReportLlm.lines("m.city.json", result, LABELS, CheckReportLlm.Limits.DEFAULT)).containsExactly(
				"m.city.json: INVALID, 3 errors, 1 warning",
				"counts: geometry 102 1, geometry 405 2, cjval duplicate_vertices (warning) 1",
				"not checked: geometry (205)", "error geometry 102: 1", "  a: face 0 repeats a point",
				"error geometry 405 (wrong orientation shell): 2", "  points the wrong way: 2 objects: a, b",
				"warning cjval duplicate_vertices: 1", "  Vertex (1, 2, 3) duplicated");
	}

	@Test
	void aValidFileIsOneLineAndASkippedCheckIsNamed() {
		assertThat(CheckReportLlm.lines("ok.json", result(CheckResult.of("cjval", List.of(), List.of())),
				CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT))
			.containsExactly("ok.json: VALID, 0 errors, 0 warnings");
		SequenceResult skipped = result(
				CheckResult.of("cjval", List.of(Finding.error("schema", "", "not CityJSON")), List.of()),
				CheckResult.notRun("geometry"));
		assertThat(CheckReportLlm.lines("x.json", skipped, null, CheckReportLlm.Limits.DEFAULT))
			.contains("not run, because an earlier check failed: geometry");
	}

	@Test
	void manyObjectsWithOneMessageAreOneLineWithTheRestCounted() {
		List<Finding> findings = new ArrayList<>();
		for (int i = 12; i >= 0; i--) {
			findings
				.add(Finding.error("sources-resolve", "o" + (char) ('a' + i), "cites S1, which is not in +sources"));
		}
		List<String> lines = CheckReportLlm.lines("c.json", result(CheckResult.of("tessera", findings, List.of())),
				CheckReportLlm.Labels.NONE, new CheckReportLlm.Limits(3, 200));
		assertThat(lines).contains("error tessera sources-resolve: 13",
				"  cites S1, which is not in +sources: 13 objects: oa, ob, oc, ... +10 more");
	}

	@Test
	void theSameMessageWithoutAnObjectIsCountedAndOneObjectIsNamedOnce() {
		List<String> lines = CheckReportLlm.lines("c.json",
				result(CheckResult.of("x",
						List.of(Finding.error("c", "", "m"), Finding.error("c", "", "m"), Finding.error("d", "o", "n"),
								Finding.error("d", "o", "n")),
						List.of())),
				CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT);
		assertThat(lines).contains("  m (2 times)", "  o: n (2 times)");
	}

	@Test
	void longMessagesThatDifferPastTheCutAreNotMerged() {
		String start = "x".repeat(CheckReportLlm.MESSAGE_CHARS + 10);
		List<String> lines = CheckReportLlm.lines("c.json", result(CheckResult.of("x",
				List.of(Finding.error("c", "a", start + " one"), Finding.error("c", "b", start + " two")), List.of())),
				CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT);
		assertThat(lines).filteredOn((line) -> line.startsWith("  ")).hasSize(2);
	}

	@Test
	void anObjectWithTheSameMessageTwiceIsCountedAsFindings() {
		List<String> lines = CheckReportLlm.lines("c.json",
				result(CheckResult.of("x",
						List.of(Finding.error("c", "a", "m"), Finding.error("c", "a", "m"),
								Finding.error("c", "b", "m")),
						List.of())),
				CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT);
		assertThat(lines).contains("error x c: 3", "  m: 2 objects (3 findings): a, b");
	}

	@Test
	void theOptionsTakeASpaceOrAnEqualsSign() {
		LlmOptions options = new LlmOptions();
		String[] args = { "--format=llm", "--max-ids", "4", "--max-lines=9", "file" };
		assertThat(options.take(args, 0)).isZero();
		assertThat(options.take(args, 1)).isEqualTo(2);
		assertThat(options.take(args, 3)).isEqualTo(3);
		assertThat(options.take(args, 4)).isEqualTo(-1);
		assertThat(options.llm()).isTrue();
		assertThat(options.limits()).isEqualTo(new CheckReportLlm.Limits(4, 9));
		assertThat(options.error(false, false)).isNull();
		assertThat(options.error(true, false)).contains("drop --report");
		LlmOptions text = new LlmOptions();
		text.take(new String[] { "--format=text" }, 0);
		assertThat(text.llm()).isFalse();
		assertThat(text.error(true, true)).isNull();
	}

	@Test
	void aCutKeepsEveryHeaderAndSaysSo() {
		List<Finding> findings = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			findings.add(Finding.error("a", "o" + i, "message " + i));
		}
		findings.add(Finding.error("b", "p", "other"));
		List<String> lines = CheckReportLlm.lines("c.json", result(CheckResult.of("x", findings, List.of())),
				CheckReportLlm.Labels.NONE, new CheckReportLlm.Limits(10, 6));
		assertThat(lines).hasSize(7)
			.contains("error x a: 20 [lines cut]", "error x b: 1 [lines cut]")
			.last()
			.isEqualTo(
					"cut: 19 finding lines over the limit of 6 lines; every rule's header and fix line are kept; --report lists every finding");
	}

	@Test
	void everyFindingIsShownUncut() {
		List<Finding> findings = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			findings.add(Finding.error("r" + (i % 3), "o" + i, "message " + (i % 7)));
		}
		List<String> lines = CheckReportLlm.lines("c.json", result(CheckResult.of("x", findings, List.of())),
				CheckReportLlm.Labels.NONE, new CheckReportLlm.Limits(1000, 1000));
		String text = String.join("\n", lines);
		for (Finding finding : findings) {
			assertThat(text).contains(finding.getPath());
		}
		assertThat(lines.get(0)).isEqualTo("c.json: INVALID, 50 errors, 0 warnings");
		assertThat(lines).noneMatch((line) -> line.contains("cut"));
	}

	@Test
	void codesAreInNaturalOrder() {
		List<String> lines = CheckReportLlm.lines("c.json",
				result(CheckResult.of("geometry",
						List.of(Finding.error("word", "", "w"), Finding.error("1000", "", "m"),
								Finding.error("99", "", "n")),
						List.of())),
				CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT);
		assertThat(lines.get(1)).isEqualTo("counts: geometry 99 1, geometry 1000 1, geometry word 1");
	}

	@Test
	void longFloatTailsAreTrimmedUnlessTheyAreTheFinding() {
		assertThat(CheckReportLlm.display("the base is 0.10000000000000009 m above, more than 0.05 m"))
			.isEqualTo("the base is 0.100 m above, more than 0.05 m");
		assertThat(CheckReportLlm.display("the lowest point is 0.050000000000000044 m away, more than 0.05 m"))
			.isEqualTo("the lowest point is 0.050000000000000044 m away, more than 0.05 m");
		assertThat(CheckReportLlm.display("the lowest point is -0.050000000000000044 m from pad, more than 0.05 m"))
			.isEqualTo("the lowest point is -0.050000000000000044 m from pad, more than 0.05 m");
		assertThat(CheckReportLlm.display("the lowest point is -0.30000000000000004 m from pad, more than 0.05 m"))
			.isEqualTo("the lowest point is -0.300 m from pad, more than 0.05 m");
		assertThat(CheckReportLlm.display("format 0.3.0, id v1.0000000000001x, 12.5 m"))
			.isEqualTo("format 0.3.0, id v1.0000000000001x, 12.5 m");
	}

	@Test
	void aMessageIsOneLineAndALongOneIsCutWithTheCutStated() {
		assertThat(CheckReportLlm.display(" first\n  second\r\nthird ")).isEqualTo("first / second / third");
		String cut = CheckReportLlm.display("x".repeat(CheckReportLlm.MESSAGE_CHARS + 25));
		assertThat(cut).endsWith(" ... (+25 characters; --report has the whole message)");
	}

	@Test
	void labelsCombineAndTheValidatorFileIsDropped() {
		CheckReportLlm.Labels labels = CheckReportLlm.Labels.of("a", Map.of("1", "one"))
			.or(CheckReportLlm.Labels.of("b", Map.of("1", "uno")));
		assertThat(labels.label("a", "1")).isEqualTo("one");
		assertThat(labels.label("b", "1")).isEqualTo("uno");
		assertThat(labels.label("c", "1")).isNull();
		assertThat(CheckReportLlm.base("geojson model.geojson")).isEqualTo("geojson");
		assertThat(CheckReportLlm.base("cjval")).isEqualTo("cjval");
		assertThatThrownBy(() -> new CheckReportLlm.Limits(0, 1)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CheckReportLlm.lines("f", null, null, CheckReportLlm.Limits.DEFAULT))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aFixLineFollowsItsHeaderAndIsKeptByACut() {
		CheckReportLlm.Labels labels = CheckReportLlm.Labels.of("x", Map.of("a", "rule a"),
				Map.of("a", "fix: do this\nthen that"));
		List<Finding> findings = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			findings.add(Finding.error("a", "o" + i, "message " + i));
		}
		findings.add(Finding.error("b", "p", "other"));
		SequenceResult result = result(CheckResult.of("x", findings, List.of()));
		assertThat(CheckReportLlm.lines("c.json", result, labels, CheckReportLlm.Limits.DEFAULT)).containsExactly(
				"c.json: INVALID, 6 errors, 0 warnings", "counts: x a 5, x b 1", "error x a (rule a): 5",
				"  fix: do this / then that", "  o0: message 0", "  o1: message 1", "  o2: message 2",
				"  o3: message 3", "  o4: message 4", "error x b: 1", "  p: other");
		List<String> cut = CheckReportLlm.lines("c.json", result, labels, new CheckReportLlm.Limits(10, 7));
		assertThat(cut).containsExactly("c.json: INVALID, 6 errors, 0 warnings", "counts: x a 5, x b 1",
				"error x a (rule a): 5 [lines cut]", "  fix: do this / then that", "  o0: message 0", "  o1: message 1",
				"error x b: 1 [lines cut]",
				"cut: 4 finding lines over the limit of 7 lines; every rule's header and fix line are kept; --report lists every finding");
	}

	@Test
	void fixLinesCombineLikeNames() {
		CheckReportLlm.Labels labels = CheckReportLlm.Labels.of("a", Map.of("1", "one"))
			.or(CheckReportLlm.Labels.of("b", Map.of(), Map.of("1", "fix: b1")))
			.or((check, code) -> "c".equals(check) ? "named only" : null);
		assertThat(labels.fix("a", "1")).isNull();
		assertThat(labels.fix("b", "1")).isEqualTo("fix: b1");
		assertThat(labels.label("c", "1")).isEqualTo("named only");
		assertThat(labels.fix("c", "1")).isNull();
		assertThat(CheckReportLlm.Labels.NONE.fix("a", "1")).isNull();
		String longFix = "fix: " + "x".repeat(600);
		CheckReportLlm.Labels longLabels = CheckReportLlm.Labels.of("x", Map.of(), Map.of("a", longFix));
		assertThat(CheckReportLlm.lines("c.json",
				result(CheckResult.of("x", List.of(Finding.error("a", "o", "m")), List.of())), longLabels,
				CheckReportLlm.Limits.DEFAULT))
			.contains("  " + longFix);
	}

	private static SequenceResult result(CheckResult... results) {
		return new SequenceResult(List.of(results));
	}

}
