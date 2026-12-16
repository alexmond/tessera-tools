package org.alexmond.tesseratools.geojson.cli;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class GeoJsonCommandTest {

	@TempDir
	Path directory;

	@Test
	void reportForAPoint() throws Exception {
		Path file = directory.resolve("point.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[10,20]}");
		Result result = run(file.toString(), "--report");
		assertThat(result.code).isZero();
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("type").asString()).isEqualTo("check_report");
		assertThat(report.get("file").asString()).isEqualTo("point.geojson");
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(report.get("has_warnings").asBoolean()).isFalse();
		assertThat(report.get("validators").get(0).get("name").asString()).isEqualTo("geojson");
		assertThat(report.get("validators").get(0).get("findings")).isEmpty();
	}

	@Test
	void aClockwiseRingIsAWarning() throws Exception {
		Path file = directory.resolve("ring.geojson");
		Files.writeString(file, "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[0,1],[1,1],[1,0],[0,0]]]}");
		Result result = run("-s", file.toString());
		assertThat(result.code).isZero();
		assertThat(result.out).contains("warnings");
	}

	@Test
	void aLatitudeOutsideTheRangeIsInvalid() throws Exception {
		Path file = directory.resolve("bad.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[0,91]}");
		Result result = run(file.toString());
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).contains("File is invalid");
		assertThat(result.out).contains("position");
	}

	@Test
	void aWaivedFindingKeepsTheFileValid() throws Exception {
		Path file = directory.resolve("bad.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[0,91]}");
		Path waivers = directory.resolve("waivers.json");
		Files.writeString(waivers, "{\"waive\": [{\"check\": \"geojson\", \"code\": \"position\", "
				+ "\"who\": \"alex\", \"date\": \"2026-12-16\", \"reason\": \"a test point\"}]}");
		Result result = run(file.toString(), "--format", "llm", "--waivers", waivers.toString());
		assertThat(result.code).isZero();
		assertThat(result.out).startsWith("bad.geojson: VALID, 0 errors, 0 warnings, 1 waived")
			.contains("waived geojson position: 1\n  waived: a test point (alex, 2026-12-16)");
		Files.writeString(waivers, "{\"waive\": [{}]}");
		Result broken = run(file.toString(), "--waivers=" + waivers);
		assertThat(broken.code).isEqualTo(2);
		assertThat(broken.err).contains("Cannot use " + waivers);
		assertThat(run(file.toString(), "--waivers").err).contains("--waivers needs a file");
	}

	@Test
	void theLlmFormatGivesTheVerdictAndTheFinding() throws Exception {
		Path file = directory.resolve("bad.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[0,91]}");
		Result result = run(file.toString(), "--format", "llm");
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).startsWith("bad.geojson: INVALID, 1 error, 0 warnings")
			.contains("error geojson position: 1");
		Path ring = directory.resolve("ring.geojson");
		Files.writeString(ring, "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[0,1],[1,1],[1,0],[0,0]]]}");
		Result warned = run(ring.toString(), "--format=llm");
		assertThat(warned.code).isZero();
		assertThat(warned.out).startsWith("ring.geojson: VALID, 0 errors, 1 warning").contains("warning geojson ");
		assertThat(run(file.toString(), "--format", "llm", "-r").code).isEqualTo(2);
	}

	@Test
	void reportIncludesAnIssue() throws Exception {
		Path file = directory.resolve("bad.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[0,91]}");
		Result result = run(file.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		JsonNode finding = report.get("validators").get(0).get("findings").get(0);
		assertThat(finding.get("code").asString()).isEqualTo("position");
		assertThat(finding.get("warning").asBoolean()).isFalse();
	}

	@Test
	void unknownOptionAndASecondFileFail() throws Exception {
		Path file = directory.resolve("point.geojson");
		Files.writeString(file, "{\"type\":\"Point\",\"coordinates\":[10,20]}");
		Result unknown = run("--nope");
		assertThat(unknown.code).isEqualTo(2);
		assertThat(unknown.err).contains("Unknown option");
		Result second = run(file.toString(), file.toString());
		assertThat(second.code).isEqualTo(2);
		assertThat(second.err).contains("Only one");
	}

	@Test
	void missingFileAndHelp() {
		Result missing = run(directory.resolve("missing.geojson").toString());
		assertThat(missing.code).isEqualTo(2);
		assertThat(missing.err).contains("Cannot read");
		Result help = run("-h");
		assertThat(help.code).isZero();
		assertThat(help.out).contains("geojson FILE");
		Result bare = run();
		assertThat(bare.code).isEqualTo(2);
	}

	private Result run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new GeoJsonCommand().run(args, new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(), err.toString());
	}

	private record Result(int code, String out, String err) {
	}

}
