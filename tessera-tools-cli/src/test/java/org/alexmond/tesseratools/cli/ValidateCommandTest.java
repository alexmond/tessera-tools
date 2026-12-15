package org.alexmond.tesseratools.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.alexmond.tesseratools.tessera.FormatRules;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The combined command on the core's synthetic seed pair (format 0.3.0).
 */
class ValidateCommandTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@TempDir
	Path directory;

	private Path city;

	private Path geo;

	@BeforeEach
	void writePair() throws IOException {
		this.city = this.directory.resolve("seed.city.json");
		this.geo = this.directory.resolve("twins.geojson");
		Files.writeString(this.city, resource("seed.city.json"));
		Files.writeString(this.geo, resource("twins.geojson"));
	}

	@Test
	void theSeedPairPassesEveryCheck() {
		Result result = run(this.city.toString(), "-g", this.geo.toString(), "-r");
		assertThat(result.code).as(result.out).isZero();
		assertThat(validators(result)).containsExactly("cjval", "geometry", "geojson twins.geojson", "tessera");
	}

	@Test
	void aPublicationCopyIsOneMoreValidatorNamedByItsFile() throws IOException {
		JsonNode main = MAPPER.readTree(this.city.toFile());
		ObjectNode ref = MAPPER.createObjectNode().put("url", "x").put("version", "0.3.0");
		ObjectNode copy = FormatRules.plusCopy(main, List.of("sources"), Set.of("measuredHeight", "roofType"),
				Map.of("tessera", ref));
		((ObjectNode) copy.path("CityObjects").path("demo-house").path("attributes")).put("+name", "Other");
		Path file = this.directory.resolve("seed.pub.city.json");
		Files.writeString(file, copy.toString());
		Result result = run(this.city.toString(), "--copy", file.toString(), "--no-geometry", "-r");
		assertThat(result.code).isEqualTo(1);
		assertThat(validators(result)).containsExactly("cjval", "tessera", "tessera-copy seed.pub.city.json");
		JsonNode last = MAPPER.readTree(result.out).get("validators").get(2);
		assertThat(last.get("findings").get(0).get("code").asString()).isEqualTo("copy");
	}

	@Test
	void aBadGeoJsonPositionIsAGeoJsonFinding() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.geo.toFile());
		ArrayNode ring = (ArrayNode) doc.path("features").get(0).path("geometry").path("coordinates").get(0);
		((ArrayNode) ring.get(1)).set(1, 91.0);
		Files.writeString(this.geo, doc.toString());
		Result result = run(this.city.toString(), "-g", this.geo.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode geojson = MAPPER.readTree(result.out).get("validators").get(2);
		assertThat(geojson.get("name").asString()).isEqualTo("geojson twins.geojson");
		assertThat(geojson.get("valid").asBoolean()).isFalse();
	}

	@Test
	void aCityJsonFileWithoutAStampNeedsNoFormat() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.path("metadata")).remove("tessera_format");
		Files.writeString(this.city, doc.toString());
		Result format = run(this.city.toString(), "-s");
		assertThat(format.code).isEqualTo(1);
		Result plain = run(this.city.toString(), "--no-format", "-r");
		assertThat(plain.code).as(plain.out).isZero();
		assertThat(validators(plain)).containsExactly("cjval", "geometry");
	}

	@Test
	void badArgumentsAndUnreadableFilesExitTwo() throws IOException {
		assertThat(run("--nope").err).contains("Unknown option");
		assertThat(run(this.city.toString(), this.city.toString()).err).contains("Only one");
		assertThat(run(this.city.toString(), "--copy").err).contains("needs a file");
		assertThat(run(this.city.toString(), "--no-format", "-c", this.city.toString()).err)
			.contains("drop --no-format");
		assertThat(run(this.directory.resolve("missing.city.json").toString()).err).contains("Cannot read");
		assertThat(run(this.city.toString(), "-d", this.directory.resolve("none").toString()).err)
			.contains("Cannot read schema folder");
		Path broken = this.directory.resolve("broken.geojson");
		Files.writeString(broken, "{");
		Result parse = run(this.city.toString(), "-g", broken.toString());
		assertThat(parse.code).isEqualTo(2);
		assertThat(parse.err).contains("Cannot parse");
		assertThat(run().code).isEqualTo(2);
	}

	@Test
	void aBrokenReleaseFileExitsTwoAndIsNamed() throws IOException {
		Path release = Files.createDirectories(this.directory.resolve("release"));
		for (String name : List.of(TesseraValidator.CITYJSON_SCHEMA, TesseraValidator.GEOJSON_SCHEMA)) {
			Files.writeString(release.resolve(name), resource("layer-release/" + name));
		}
		Files.writeString(release.resolve(TesseraValidator.EXTENSION), "{");
		Result broken = run(this.city.toString(), "-d", release.toString());
		assertThat(broken.code).isEqualTo(2);
		assertThat(broken.err).contains("Cannot parse").contains(TesseraValidator.EXTENSION);
		Files.writeString(release.resolve(TesseraValidator.EXTENSION), "[]");
		Result wrong = run(this.city.toString(), "-d", release.toString());
		assertThat(wrong.code).isEqualTo(2);
		assertThat(wrong.err).contains("not a JSON object").contains(TesseraValidator.EXTENSION);
	}

	@Test
	void everyValidatorRunsAndTheTextNamesEachOne() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.geo.toFile());
		ArrayNode ring = (ArrayNode) doc.path("features").get(0).path("geometry").path("coordinates").get(0);
		((ArrayNode) ring.get(1)).set(1, 91.0);
		Files.writeString(this.geo, doc.toString());
		ObjectNode city = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) city.path("metadata").path("tessera_format")).put("version", "0.2.0");
		Files.writeString(this.city, city.toString());
		Result result = run(this.city.toString(), "-g", this.geo.toString());
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).contains("geojson twins.geojson: position").contains("tessera: stamp:");
	}

	@Test
	void helpNamesEveryCheck() {
		Result help = run("-h");
		assertThat(help.code).isZero();
		assertThat(help.out).contains("tessera-tools CITY.city.json").contains("geometry").contains("tessera-copy");
	}

	private static List<String> validators(Result result) {
		List<String> names = new ArrayList<>();
		MAPPER.readTree(result.out).get("validators").forEach((v) -> names.add(v.get("name").asString()));
		return names;
	}

	private Result run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new ValidateCommand().run(args, new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = ValidateCommandTest.class.getResourceAsStream("/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private record Result(int code, String out, String err) {
	}

}
