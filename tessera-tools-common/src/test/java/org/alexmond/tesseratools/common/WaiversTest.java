package org.alexmond.tesseratools.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WaiversTest {

	private static final String WHO = "\"who\": \"alex\", \"date\": \"2026-12-16\"";

	@TempDir
	Path directory;

	@Test
	void aWaivedErrorIsReportedButTheFileIsValid() {
		Waivers waivers = Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"w-*\", " + WHO
				+ ", \"reason\": \"from the 1932 plan\"}]}");
		SequenceResult result = sequence(List.of(Finding.error("a", "w-half", "half inside"),
				Finding.error("a", "w-out", "outside"), Finding.warning("b", "", "note")))
			.withWaivers(waivers)
			.run("{}");
		assertThat(result.isValid()).isTrue();
		assertThat(result.hasWarnings()).isTrue();
		assertThat(result.hasWaived()).isTrue();
		assertThat(result.getResults()).hasSize(1);
		Finding waived = result.getResults().get(0).getFindings().get(0);
		assertThat(waived.isWaived()).isTrue();
		assertThat(waived.getWaiver()).isEqualTo(new Waiver("alex", "2026-12-16", "from the 1932 plan"));
		assertThat(CheckReportText.lines(result))
			.contains("x: a w-half: half inside [waived: from the 1932 plan (alex, 2026-12-16)]");
		assertThat(CheckReportText.status(result)).isEqualTo("File is valid but has warnings, with waived findings");
		JsonNode json = JsonMapper.builder().build().readTree(CheckReportJson.text("f", result));
		assertThat(json.get("valid").asBoolean()).isTrue();
		assertThat(json.get("has_waived").asBoolean()).isTrue();
		assertThat(json.get("validators").get(0).get("has_waived").asBoolean()).isTrue();
		JsonNode finding = json.get("validators").get(0).get("findings").get(0);
		assertThat(finding.get("waived").get("reason").asString()).isEqualTo("from the 1932 plan");
		assertThat(json.get("validators").get(0).get("findings").get(2).has("waived")).isFalse();
	}

	@Test
	void onlyMatchingFindingsAreWaivedAndTheRestStillFail() {
		Waivers waivers = Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"w-half\", " + WHO
				+ ", \"reason\": \"r\"}]}");
		SequenceResult result = sequence(List.of(Finding.error("a", "w-half", "m"), Finding.error("a", "w-out", "m"),
				Finding.error("c", "w-half", "m")))
			.withWaivers(waivers)
			.run("{}");
		assertThat(result.isValid()).isFalse();
		assertThat(result.getResults().get(0).getFindings()).extracting(Finding::isWaived)
			.containsExactly(true, false, false);
	}

	@Test
	void aWaiverWithoutAPathCoversTheCodeAndTheValidatorFileIsDropped() {
		Waivers waivers = Waivers
			.parse("{\"waive\": [{\"check\": \"geojson\", \"code\": \"a\", " + WHO + ", \"reason\": \"r\"}]}");
		Check check = new Fixed("geojson m.geojson",
				List.of(Finding.error("a", "/features/0", "m"), Finding.error("a", "", "n")));
		assertThat(CheckSequence.of(check).withWaivers(waivers).run("{}").isValid()).isTrue();
	}

	@Test
	void aSkippedRuleIsDroppedAndListedAsNotChecked() {
		Waivers waivers = Waivers
			.parse("{\"skip\": [{\"check\": \"x\", \"code\": \"a\", " + WHO + ", \"reason\": \"not ours to fix\"}]}");
		SequenceResult result = sequence(List.of(Finding.error("a", "o", "m"), Finding.warning("b", "", "note")))
			.withWaivers(waivers)
			.run("{}");
		assertThat(result.isValid()).isTrue();
		CheckResult check = result.getResults().get(0);
		assertThat(check.getFindings()).extracting(Finding::getCode).containsExactly("b");
		assertThat(check.notChecked()).containsExactly("a: skipped, not ours to fix (alex, 2026-12-16)");
		assertThat(sequence(List.of()).withWaivers(waivers).run("{}").getResults().get(0).notChecked())
			.as("listed whether or not the file has such a finding")
			.containsExactly("a: skipped, not ours to fix (alex, 2026-12-16)");
	}

	@Test
	void aWaiverThatMatchesNothingIsAWarning() {
		Waivers waivers = Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"gone\", " + WHO
				+ ", \"reason\": \"r\"}], \"skip\": [{\"check\": \"x\", \"code\": \"z\", " + WHO
				+ ", \"reason\": \"s\"}]}");
		SequenceResult result = sequence(List.of()).withWaivers(waivers).run("{}");
		assertThat(result.isValid()).isTrue();
		CheckResult unused = result.result(Waivers.CHECK);
		assertThat(unused.getFindings()).singleElement().satisfies((finding) -> {
			assertThat(finding.isWarning()).isTrue();
			assertThat(finding.getCode()).isEqualTo(Waivers.UNUSED);
			assertThat(finding.getMessage()).isEqualTo("no finding matched waive x a gone: r (alex, 2026-12-16)");
		});
	}

	@Test
	void overlappingEntriesAreBothUsedAndOtherValidatorsEntriesAreNotUnused() {
		Waivers waivers = Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"w-*\", " + WHO
				+ ", \"reason\": \"wide\"}, {\"check\": \"x\", \"code\": \"a\", \"path\": \"w-half\", " + WHO
				+ ", \"reason\": \"narrow\"}, {\"check\": \"tessera\", \"code\": \"stamp\", " + WHO
				+ ", \"reason\": \"not run here\"}]}");
		SequenceResult result = sequence(List.of(Finding.error("a", "w-half", "m"))).withWaivers(waivers).run("{}");
		assertThat(result.result(Waivers.CHECK)).isNull();
		assertThat(result.getResults().get(0).getFindings().get(0).getWaiver().reason()).isEqualTo("wide");
		assertThat(waivers.checks()).containsExactly("x", "tessera");
	}

	@Test
	void aWaivedErrorDoesNotStopTheNextCheck() {
		Waivers waivers = Waivers
			.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", " + WHO + ", \"reason\": \"r\"}]}");
		SequenceResult result = CheckSequence
			.of(new Fixed("x", List.of(Finding.error("a", "o", "m"))), new Fixed("y", List.of()))
			.stopWhenInvalid()
			.withWaivers(waivers)
			.run("{}");
		assertThat(result.result("y").ran()).isTrue();
		assertThat(result.isValid()).isTrue();
	}

	@Test
	void theLlmFormatHasAWaivedSectionWithItsReason() {
		Waivers waivers = Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"w-*\", " + WHO
				+ ", \"reason\": \"from the plan\"}]}");
		SequenceResult result = sequence(List.of(Finding.error("a", "w-2", "outside"),
				Finding.error("a", "w-1", "outside"), Finding.warning("b", "", "note")))
			.withWaivers(waivers)
			.run("{}");
		assertThat(CheckReportLlm.lines("c.json", result, CheckReportLlm.Labels.NONE, CheckReportLlm.Limits.DEFAULT))
			.containsExactly("c.json: VALID, 0 errors, 1 warning, 2 waived", "counts: x b (warning) 1, x a (waived) 2",
					"warning x b: 1", "  note", "waived x a: 2", "  waived: from the plan (alex, 2026-12-16)",
					"  outside: 2 objects: w-1, w-2");
	}

	@Test
	void aBrokenFileIsRefusedWithWhatIsWrong() throws IOException {
		assertThatThrownBy(() -> Waivers.parse("{")).hasMessageContaining("not JSON");
		assertThatThrownBy(() -> Waivers.parse("[]")).hasMessageContaining("not an object");
		assertThatThrownBy(() -> Waivers.parse("{\"ignore\": []}")).hasMessageContaining("unknown key \"ignore\"");
		assertThatThrownBy(() -> Waivers.parse("{\"waive\": {}}")).hasMessageContaining("\"waive\" is not a list");
		assertThatThrownBy(() -> Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", " + WHO + "}]}"))
			.hasMessageContaining("waive 0: \"reason\" is required");
		assertThatThrownBy(() -> Waivers.parse(
				"{\"skip\": [{\"check\": \"x\", \"code\": \"a\", \"path\": \"p\", " + WHO + ", \"reason\": \"r\"}]}"))
			.hasMessageContaining("skip 0: unknown key \"path\"");
		assertThatThrownBy(() -> Waivers.parse("{\"waive\": [{\"check\": \"x\", \"code\": \"a\", \"who\": \"alex\", "
				+ "\"date\": \"16 Dec 2026\", \"reason\": \"r\"}]}"))
			.hasMessageContaining("is not YYYY-MM-DD");
		Path broken = Files.writeString(this.directory.resolve("waivers.json"), "{");
		assertThatThrownBy(() -> Waivers.read(broken)).isInstanceOf(IOException.class)
			.hasMessageContaining("Cannot use " + broken);
		assertThatThrownBy(() -> Waivers.read(this.directory.resolve("none.json")))
			.hasMessageContaining("Cannot read file");
		assertThatThrownBy(() -> Waivers
			.parse("{\"skip\": [{\"check\": \"tessera\", \"code\": \"json_syntax\", " + WHO + ", \"reason\": \"r\"}]}"))
			.hasMessageContaining("skip 0: json_syntax cannot be waived or skipped");
		assertThatThrownBy(() -> Waivers.parse(
				"{\"waive\": [{\"check\": \"geojson\", \"code\": \"json-syntax\", " + WHO + ", \"reason\": \"r\"}]}"))
			.hasMessageContaining("waive 0: json-syntax cannot be waived or skipped");
		assertThatThrownBy(() -> Waivers.parse("{\"waive\": [{\"check\": \"geometry\", \"code\": \"901\", "
				+ "\"path\": \"b\", " + WHO + ", \"reason\": \"r\"}]}"))
			.hasMessageContaining("waive 0: geometry 901 cannot be waived or skipped");
		assertThat(Waivers
			.parse("{\"waive\": [{\"check\": \"geometry\", \"code\": \"902\", " + WHO
					+ ", \"reason\": \"an empty test shell\"}]}")
			.checks()).containsExactly("geometry");
		assertThat(Waivers.parse("{}").isEmpty()).isTrue();
		Waivers shared = Waivers.parse("{\"ship\": {\"waive\": [{\"check\": \"check_flat_surfaces\", " + WHO
				+ ", \"reason\": \"the core's own\"}]}, \"waive\": [{\"check\": \"x\", \"code\": \"a\", " + WHO
				+ ", \"reason\": \"r\"}]}");
		assertThat(shared.checks()).as("the core's ship entries are not read").containsExactly("x");
	}

	@Test
	void aYamlFileReadsLikeTheJsonOne() throws IOException {
		Path yaml = Files.writeString(this.directory.resolve("waivers.yaml"), """
				# the city's one waiver file
				ship:
				  waive:
				    - {check: check_flat_surfaces, who: alex, date: 2026-12-16, reason: the core's own}
				waive:
				  - check: x
				    code: a
				    path: w-*
				    who: alex
				    date: 2026-12-16
				    reason: from the plan
				skip:
				  - {check: x, code: z, who: alex, date: 2026-12-16, reason: not ours}
				""");
		Waivers waivers = Waivers.read(yaml);
		assertThat(waivers.checks()).containsExactly("x");
		SequenceResult result = sequence(List.of(Finding.error("a", "w-1", "m"), Finding.error("z", "o", "n")))
			.withWaivers(waivers)
			.run("{}");
		assertThat(result.isValid()).isTrue();
		assertThat(result.getResults().get(0).getFindings()).singleElement()
			.satisfies((finding) -> assertThat(finding.getWaiver())
				.isEqualTo(new Waiver("alex", "2026-12-16", "from the plan")));
		Waivers numbers = Waivers
			.parseYaml("waive: [{check: x, code: 102, path: 7, who: alex, date: 2026-12-16, " + "reason: unquoted}]");
		assertThat(sequence(List.of(Finding.error("102", "7", "m"))).withWaivers(numbers).run("{}").isValid()).isTrue();
		assertThatThrownBy(
				() -> Waivers.parseYaml("skip: [{check: geometry, code: 901, who: alex, date: 2026-12-16, reason: r}]"))
			.hasMessageContaining("geometry 901 cannot be waived or skipped");
		Path yml = Files.writeString(this.directory.resolve("w.YML"), "waive: [{check: x, code: a}]");
		assertThatThrownBy(() -> Waivers.read(yml)).hasMessageContaining("waive 0: \"date\" is required");
		Path broken = Files.writeString(this.directory.resolve("broken.yaml"), "waive: [");
		assertThatThrownBy(() -> Waivers.read(broken)).hasMessageContaining("is not YAML");
		Path empty = Files.writeString(this.directory.resolve("empty.yaml"), "");
		assertThatThrownBy(() -> Waivers.read(empty)).hasMessageContaining("not an object");
		Path json = Files.writeString(this.directory.resolve("waivers.json"), "waive: []");
		assertThatThrownBy(() -> Waivers.read(json)).as("a .json file is read as JSON")
			.hasMessageContaining("not JSON");
	}

	@Test
	void theOptionTakesASpaceOrAnEqualsSign() throws IOException {
		Path file = Files.writeString(this.directory.resolve("w.json"), "{}");
		WaiverOptions spaced = new WaiverOptions();
		assertThat(spaced.take(new String[] { "--waivers", file.toString() }, 0)).isEqualTo(1);
		assertThat(spaced.waivers().isEmpty()).isTrue();
		WaiverOptions equals = new WaiverOptions();
		assertThat(equals.take(new String[] { "--waivers=" + file }, 0)).isZero();
		assertThat(equals.file()).isEqualTo(file);
		WaiverOptions missing = new WaiverOptions();
		missing.take(new String[] { "--waivers" }, 0);
		assertThat(missing.error()).isEqualTo("--waivers needs a file");
		assertThat(new WaiverOptions().take(new String[] { "--report" }, 0)).isEqualTo(-1);
		assertThat(new WaiverOptions().waivers()).isSameAs(Waivers.NONE);
	}

	private static CheckSequence sequence(List<Finding> findings) {
		return CheckSequence.of(new Fixed("x", findings));
	}

	private record Fixed(String name, List<Finding> findings) implements Check {

		@Override
		public CheckResult check(String text) {
			return CheckResult.of(this.name, this.findings, List.of());
		}

	}

}
