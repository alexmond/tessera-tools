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
			{"type":"CityJSON","version":"1.1","transform":{"scale":[0.0,0.0,0.0],"translate":[1.0,1.0,1.0]},"CityObjects":{},"vertices":[]}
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
		assertThat(report.get("type").asString()).isEqualTo("cjval_report");
		assertThat(report.get("cjval_version").asString()).isEqualTo("0.1.0");
		assertThat(report.get("file").asString()).isEqualTo("city.json");
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(report.get("has_warnings").asBoolean()).isFalse();
		assertThat(report.get("checks").get("errors").get("schema").get("valid").asBoolean()).isTrue();
	}

	@Test
	void brokenJsonIsInvalidAndLeavesLaterChecksUnrun() throws Exception {
		Path file = directory.resolve("broken.json");
		Files.writeString(file, "{");
		Result result = run(file.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode report = JsonMapper.builder().build().readTree(result.out);
		assertThat(report.get("valid").asBoolean()).isFalse();
		assertThat(report.get("checks").get("errors").get("schema").get("valid").isNull()).isTrue();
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
		Result bare = run();
		assertThat(bare.code).isEqualTo(2);
		assertThat(bare.err).contains("required");
		Result extension = run("-e");
		assertThat(extension.code).isEqualTo(2);
		assertThat(extension.err).contains("extension path");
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
