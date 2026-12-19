package org.alexmond.tesseratools.cjval.cli;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class CjvalCommandTest {

	private static final String CITY = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[1.0,1.0,1.0],"translate":[1.0,1.0,1.0]},"CityObjects":{},"vertices":[]}
			""";

	private static final String SCALE_ZERO = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[0.0,0.0,0.0],"translate":[1.0,1.0,1.0]},"CityObjects":{},"vertices":[]}
			""";

	private static final String CLOSED_CUBE = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[1.0,1.0,1.0],"translate":[0.0,0.0,0.0]},"CityObjects":{"b":{"type":"Building","geometry":[{"type":"Solid","lod":"1","boundaries":[[[[0,3,2,1]],[[4,5,6,7]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]]}]}},"vertices":[[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]]}
			""";

	private static final String OPEN_CUBE = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[1.0,1.0,1.0],"translate":[0.0,0.0,0.0]},"CityObjects":{"b":{"type":"Building","geometry":[{"type":"Solid","lod":"1","boundaries":[[[[0,3,2,1]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]]}]}},"vertices":[[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]]}
			""";

	private static final String EXTENSION = """
			{"type":"CityJSONExtension","versionCityJSON":"1.1"}
			""";

	@TempDir
	Path directory;

	@Test
	void reportMatchesTheCjvalFieldNames() throws Exception {
		Path file = directory.resolve("city.json");
		Files.writeString(file, CITY);
		Result result = run(file.toString(), "--report");
		assertThat(result.code).isZero();
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("type").asString()).isEqualTo("check_report");
		assertThat(report.get("file").asString()).isEqualTo("city.json");
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(report.get("has_warnings").asBoolean()).isFalse();
		assertThat(report.get("validators")).extracting((node) -> node.get("name").asString())
			.containsExactly("cjval", "geometry");
		assertThat(validator(report, "cjval").get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "geometry").get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "geometry").get("findings")).isEmpty();
		assertThat(validator(report, "geometry").get("not_checked")).extracting(JsonNode::asString)
			.containsExactly("205", "404", "501", "503", "601");
	}

	@Test
	void closedCubePassesSchemaAndGeometry() throws Exception {
		Path file = directory.resolve("cube.json");
		Files.writeString(file, CLOSED_CUBE);
		Result result = run(file.toString(), "--report");
		assertThat(result.code).isZero();
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "cjval").get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "geometry").get("valid").asBoolean()).isTrue();
	}

	@Test
	void openCubeFailsGeometryAndKeepsTheSchemaResult() throws Exception {
		Path file = directory.resolve("open.json");
		Files.writeString(file, OPEN_CUBE);
		Result result = run(file.toString(), "--report");
		assertThat(result.code).isEqualTo(1);
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isFalse();
		assertThat(validator(report, "cjval").get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "geometry").get("valid").asBoolean()).isFalse();
		JsonNode issue = validator(report, "geometry").get("findings").get(0);
		assertThat(issue.get("code").asString()).isEqualTo("302");
		assertThat(issue.get("path").asString()).isEqualTo("b");
		assertThat(issue.get("message").asString()).contains("open edges");
	}

	@Test
	void noGeometryGivesTheCjvalVerdictOnly() throws Exception {
		Path file = directory.resolve("open.json");
		Files.writeString(file, OPEN_CUBE);
		Result result = run(file.toString(), "--report", "--no-geometry");
		assertThat(result.code).isZero();
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(report.get("validators")).extracting((node) -> node.get("name").asString()).containsExactly("cjval");
	}

	@Test
	void openCubeTextNamesTheGeometryCode() throws Exception {
		Path file = directory.resolve("open.json");
		Files.writeString(file, OPEN_CUBE);
		Result result = run(file.toString());
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).startsWith("File is invalid");
		assertThat(result.out).contains("geometry: 302 b");
		Result summary = run("--summary", file.toString());
		assertThat(summary.code).isEqualTo(1);
		assertThat(summary.out).isEqualTo("File is invalid" + System.lineSeparator());
	}

	@Test
	void theLlmFormatNamesTheGeometryCodeInWords() throws Exception {
		Path file = directory.resolve("open.json");
		Files.writeString(file, OPEN_CUBE);
		Result result = run(file.toString(), "--format", "llm");
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).startsWith("open.json: INVALID, ")
			.contains("error geometry 302 (shell not closed): ")
			.contains("  b: ");
		assertThat(run(file.toString(), "--format", "llm", "--report").err).contains("drop --report");
		assertThat(run(file.toString(), "--max-lines", "5").code).isEqualTo(2);
	}

	@Test
	void aSkippedGeometryRuleIsListedAsNotChecked() throws Exception {
		Path file = directory.resolve("open.json");
		Files.writeString(file, OPEN_CUBE);
		Path waivers = directory.resolve("waivers.json");
		Files.writeString(waivers, "{\"skip\": [{\"check\": \"geometry\", \"code\": \"302\", "
				+ "\"who\": \"alex\", \"date\": \"2026-12-16\", \"reason\": \"an open test cube\"}]}");
		Result result = run(file.toString(), "--format", "llm", "--waivers", waivers.toString());
		assertThat(result.out).doesNotContain("error geometry 302")
			.contains("302: skipped, an open test cube (alex, 2026-12-16)");
	}

	@Test
	void scaleZeroIsValidForCjvalAndInvalidForGeometry() throws Exception {
		Path file = directory.resolve("scale.json");
		Files.writeString(file, SCALE_ZERO);
		Result result = run(file.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isFalse();
		assertThat(validator(report, "cjval").get("valid").asBoolean()).isTrue();
		assertThat(validator(report, "geometry").get("valid").asBoolean()).isFalse();
		assertThat(validator(report, "geometry").get("findings").get(0).get("code").asString()).isEqualTo("901");
	}

	@Test
	void brokenJsonIsInvalidAndLeavesLaterChecksUnrun() throws Exception {
		Path file = directory.resolve("broken.json");
		Files.writeString(file, "{");
		Result result = run(file.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isFalse();
		assertThat(validator(report, "cjval").get("valid").asBoolean()).isFalse();
		assertThat(validator(report, "cjval").get("not_checked")).extracting(JsonNode::asString).contains("schema");
		assertThat(validator(report, "geometry").get("findings").get(0).get("code").asString()).isEqualTo("901");
	}

	@Test
	void summaryIsOneLine() throws Exception {
		Path file = directory.resolve("city.json");
		Files.writeString(file, CITY);
		Result result = run("--summary", file.toString());
		assertThat(result.code).isZero();
		assertThat(result.out).isEqualTo("File is valid" + System.lineSeparator());
	}

	@Test
	void extensionFileIsAccepted() throws Exception {
		Path file = directory.resolve("city.json");
		Path extension = directory.resolve("ext.json");
		Files.writeString(file, CITY);
		Files.writeString(extension, EXTENSION);
		Result result = run(file.toString(), "-e", extension.toString(), "-s");
		assertThat(result.code).isZero();
		assertThat(result.out).contains("File is valid");
	}

	@Test
	void anExtensionThatPointsAtAnotherFileExitsTwoAndNamesTheRef() throws Exception {
		Path file = directory.resolve("city.json");
		Path extension = directory.resolve("ext.json");
		Files.writeString(file, """
				{"type":"CityJSON","version":"1.1","transform":{"scale":[1.0,1.0,1.0],"translate":[0.0,0.0,0.0]},\
				"CityObjects":{"b":{"type":"Building","attributes":{"+x":1}}},"vertices":[]}
				""");
		Files.writeString(extension, """
				{"type":"CityJSONExtension","name":"other","versionCityJSON":"1.1",\
				"extraAttributes":{"Building":{"+x":{"$ref":"other.ext.json#/x"}}}}
				""");
		Result result = run(file.toString(), "-e", extension.toString(), "-s");
		assertThat(result.code).isEqualTo(2);
		assertThat(result.err).contains("'other'").contains("other.ext.json#/x");
	}

	@Test
	void missingFileAndUnknownOptionFail() {
		Result missing = run(directory.resolve("missing.json").toString());
		assertThat(missing.code).isEqualTo(2);
		assertThat(missing.err).contains("Cannot read");
		Result unknown = run("--nope");
		assertThat(unknown.code).isEqualTo(2);
		assertThat(unknown.err).contains("Unknown option");
	}

	@Test
	void helpAndAMissingExtensionPath() {
		Result help = run("--help");
		assertThat(help.code).isZero();
		assertThat(help.out).contains("cjval FILE");
		assertThat(help.out).contains("surface or solid");
		Result bare = run();
		assertThat(bare.code).isEqualTo(2);
		assertThat(bare.err).contains("required");
		Result extension = run("-e");
		assertThat(extension.code).isEqualTo(2);
		assertThat(extension.err).contains("extension path");
	}

	private static JsonNode validator(JsonNode report, String name) {
		for (JsonNode validator : report.get("validators")) {
			if (name.equals(validator.get("name").asString())) {
				return validator;
			}
		}
		return null;
	}

	private Result run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new CjvalCommand().run(args, new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(), err.toString());
	}

	private record Result(int code, String out, String err) {
	}

}
