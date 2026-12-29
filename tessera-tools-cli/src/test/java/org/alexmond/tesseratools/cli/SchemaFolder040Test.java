package org.alexmond.tesseratools.cli;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.alexmond.tesseratools.tessera.FormatRules;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A format 0.4.0 schema folder: one {@code <name>.ext.json} per extension, the two
 * profile schemas and {@code format.json} with the 0.4.0 stamp. The files in
 * {@code f040-folder/} are the Tessera core's generic seed city
 * ({@code tessera new-city}, no real place), built as format 0.4.0 with no type extension
 * ({@code base}) and with {@code tessera-theatre} and one theatre ({@code theatre}), with
 * the schema folder the core's schema check writes for each (core commit a7fa9040). The
 * files both folders share are in {@code shared/}.
 */
class SchemaFolder040Test {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final List<String> SHARED = List.of("format.json", "tessera-evidence.ext.json", "tessera.ext.json");

	private static final List<String> OWN = List.of("demo.city.json", "demo.geojson",
			"tessera-model.cityjson.schema.json", "tessera-model.geojson.schema.json");

	@TempDir
	Path directory;

	@ParameterizedTest
	@ValueSource(strings = { "base", "theatre" })
	void theCoresCallPassesWithEveryDeclaredExtension(String name) throws IOException {
		Path folder = folder(name);
		List<String> options = new ArrayList<>();
		try (var files = Files.list(folder)) {
			files.filter((file) -> file.getFileName().toString().endsWith(".ext.json"))
				.sorted()
				.forEach((file) -> options.addAll(List.of("-e", file.toString())));
		}
		ObjectNode line = line(folder);
		line.putArray("only").add("tessera").add("cjval");
		Result batch = batch(line.toString(), options.toArray(String[]::new));
		assertThat(batch.code).as(batch.out).isZero();
		JsonNode report = MAPPER.readTree(batch.out);
		assertThat(report.get("valid").asBoolean()).isTrue();
		Result single = run(folder.resolve("demo.city.json").toString(), "-g",
				folder.resolve("demo.geojson").toString(), "-d", folder.toString(), "--only", "tessera,cjval", "-r");
		assertThat(single.code).as(single.out).isZero();
	}

	@Test
	void theTesseraBlockChecksTheTheatreWithItsExtension() throws IOException {
		Path folder = folder("theatre");
		Result result = run(folder.resolve("demo.city.json").toString(), "-d", folder.toString(), "--only", "tessera",
				"-r");
		assertThat(result.code).as(result.out).isZero();
		Path plain = folder("base");
		Files.copy(folder.resolve("demo.city.json"), plain.resolve("theatre.city.json"));
		Files.copy(folder.resolve("tessera-theatre.ext.json"), plain.resolve("tessera-theatre.ext.json"));
		Result other = run(plain.resolve("theatre.city.json").toString(), "-d", plain.toString(), "--only", "tessera",
				"-r");
		assertThat(other.code).as("the base profile schema has no theatre").isEqualTo(1);
	}

	@Test
	void aDeclaredExtensionWithNoFileStopsTheRunAndIsNamed() throws IOException {
		Path folder = folder("theatre");
		Files.delete(folder.resolve("tessera-theatre.ext.json"));
		String city = folder.resolve("demo.city.json").toString();
		for (String only : List.of("tessera", "cjval", "vocabulary", "tessera,cjval")) {
			Result result = run(city, "-d", folder.toString(), "--only", only);
			assertThat(result.code).as(only).isEqualTo(2);
			assertThat(result.err).as(only)
				.contains("declares extension 'tessera-theatre'")
				.contains("tessera-theatre.ext.json");
		}
		Result batch = batch(line(folder).toString());
		assertThat(batch.code).isEqualTo(2);
		JsonNode finding = MAPPER.readTree(batch.out).get("validators").get(0).get("findings").get(0);
		assertThat(finding.get("code").asString()).isEqualTo("cannot_run");
		assertThat(finding.get("message").asString()).contains("tessera-theatre.ext.json");
	}

	@Test
	void anExtensionFileTheCityDoesNotDeclareIsNeverRead() throws IOException {
		Path folder = folder("base");
		Files.writeString(folder.resolve("tessera-theatre.ext.json"), "{");
		Files.writeString(folder.resolve("tessera-temporal.ext.json"), "{");
		String city = folder.resolve("demo.city.json").toString();
		Result result = run(city, "-g", folder.resolve("demo.geojson").toString(), "-d", folder.toString(), "--only",
				"tessera,cjval", "-r");
		assertThat(result.code).as(result.out + result.err).isZero();
		ObjectNode doc = (ObjectNode) MAPPER.readTree(folder.resolve("demo.city.json").toFile());
		((ObjectNode) doc.get("extensions")).putObject("tessera-theatre")
			.put("url", "https://example.org/tessera-theatre.ext.json")
			.put("version", "0.4.0");
		Files.writeString(folder.resolve("demo.city.json"), doc.toString());
		Result declared = run(city, "-d", folder.toString(), "--only", "tessera");
		assertThat(declared.code).isEqualTo(2);
		assertThat(declared.err).contains("Cannot parse").contains("tessera-theatre.ext.json");
	}

	@Test
	void theOpenListRulesReadTheMainFileAndTheGeoJsonInPlainNames() throws IOException {
		Path folder = folder("theatre");
		Path city = folder.resolve("demo.city.json");
		Path geo = folder.resolve("demo.geojson");
		Result seed = run(city.toString(), "-g", geo.toString(), "-d", folder.toString(), "--only", "vocabulary", "-r");
		assertThat(seed.code).as(seed.out).isZero();
		JsonNode report = MAPPER.readTree(seed.out);
		assertThat(report.at("/validators/0/name").asString()).isEqualTo("vocabulary");
		assertThat(report.at("/validators/1/name").asString()).isEqualTo("vocabulary demo.geojson");
		assertThat(report.at("/validators/0/not_checked")).isEmpty();

		ObjectNode twinned = (ObjectNode) MAPPER.readTree(geo.toFile());
		ObjectNode corridor = null;
		for (JsonNode feature : twinned.get("features")) {
			if ("street".equals(feature.at("/properties/kind").asString())) {
				corridor = (ObjectNode) feature.deepCopy();
			}
		}
		assertThat(corridor).isNotNull();
		ObjectNode properties = (ObjectNode) corridor.get("properties");
		String source = properties.get("id").asString();
		properties.put("id", source + "-corridor").put("kind", "corridor").put("corridor_of", source);
		((ArrayNode) twinned.get("features")).add(corridor);
		Path withTwin = folder.resolve("twin.geojson");
		Files.writeString(withTwin, twinned.toString());
		Result twin = run(city.toString(), "-g", withTwin.toString(), "-d", folder.toString(), "--only",
				"tessera,vocabulary", "-r");
		assertThat(twin.code).as("a corridor that keeps its street's kind object: " + twin.out).isZero();

		ObjectNode doc = (ObjectNode) MAPPER.readTree(city.toFile());
		((ObjectNode) doc.at("/CityObjects/T1/attributes")).put("kind", "theater");
		Files.writeString(city, doc.toString());
		ObjectNode features = (ObjectNode) MAPPER.readTree(geo.toFile());
		ObjectNode street = null;
		for (JsonNode feature : features.get("features")) {
			if ("street".equals(feature.at("/properties/kind").asString())) {
				street = (ObjectNode) feature.get("properties");
			}
		}
		assertThat(street).isNotNull();
		street.put("kind", "corridor").put("corridor_of", "elsewhere");
		street.putObject("theatre").put("rows", 3);
		Files.writeString(geo, features.toString());
		Result red = run(city.toString(), "-g", geo.toString(), "-d", folder.toString(), "--only", "vocabulary", "-r");
		assertThat(red.code).isEqualTo(1);
		JsonNode reds = MAPPER.readTree(red.out);
		assertThat(reds.at("/validators/0/findings/0/code").asString()).isEqualTo("kind-undeclared");
		assertThat(reds.at("/validators/0/findings/0/message").asString()).startsWith("kind 'theater'");
		List<String> geoCodes = new ArrayList<>();
		reds.at("/validators/1/findings").forEach((finding) -> geoCodes.add(finding.get("code").asString()));
		assertThat(geoCodes).as("a corridor carries a street's kind object, never a theatre's")
			.containsExactlyInAnyOrder("kind-object-own-kind", "kind-objects-several");
	}

	@Test
	void aPublicationCopyIsCheckedWithTheExtensionsItDeclares() throws IOException {
		Path folder = folder("base");
		JsonNode main = MAPPER.readTree(folder.resolve("demo.city.json").toFile());
		Set<String> own = new LinkedHashSet<>();
		MAPPER.readTree(folder.resolve("format.json").toFile())
			.get("cityjson_own")
			.forEach((name) -> own.add(name.asString()));
		Map<String, JsonNode> declared = new LinkedHashMap<>();
		main.get("extensions").properties().forEach((entry) -> declared.put(entry.getKey(), entry.getValue()));
		ObjectNode copy = FormatRules.plusCopy(main, own, declared);
		Path file = folder.resolve("demo.pub.city.json");
		Files.writeString(file, copy.toString());
		String city = folder.resolve("demo.city.json").toString();
		Result same = run(city, "-d", folder.toString(), "--copy", file.toString(), "--only", "tessera-copy", "-r");
		assertThat(same.code).as(same.out).isZero();
		((ObjectNode) copy.get("+sources")).putObject("S99").put("cite", "Another source");
		Files.writeString(file, copy.toString());
		Result changed = run(city, "-d", folder.toString(), "--copy", file.toString(), "--only", "tessera-copy", "-r");
		assertThat(changed.code).isEqualTo(1);
		JsonNode finding = MAPPER.readTree(changed.out).at("/validators/0/findings/0");
		assertThat(finding.get("code").asString()).isEqualTo("copy");
		assertThat(finding.get("path").asString()).as("the register is a root member of tessera-evidence")
			.isEqualTo("(root)");
	}

	/**
	 * A publication copy validated alone: the two profile schemas do not run on it, so
	 * only the vocabulary rules can see a room's use without its judgement. The fixture
	 * extension predates room use, so the test adds the field and the facet to it.
	 */
	@Test
	void aCopyValidatedAloneIsCheckedForRoomUse() throws IOException {
		Path folder = folder("base");
		Path base = folder.resolve("tessera.ext.json");
		ObjectNode extension = (ObjectNode) MAPPER.readTree(base.toFile());
		((ObjectNode) extension.at("/extraAttributes/BuildingRoom")).putObject("+use").put("type", "string");
		((ArrayNode) extension.at("/tesseraVocabulary/facets")).add("use");
		Files.writeString(base, extension.toString());
		JsonNode main = MAPPER.readTree(folder.resolve("demo.city.json").toFile());
		Set<String> own = new LinkedHashSet<>();
		MAPPER.readTree(folder.resolve("format.json").toFile())
			.get("cityjson_own")
			.forEach((name) -> own.add(name.asString()));
		Map<String, JsonNode> declared = new LinkedHashMap<>();
		main.get("extensions").properties().forEach((entry) -> declared.put(entry.getKey(), entry.getValue()));
		ObjectNode copy = FormatRules.plusCopy(main, own, declared);
		Path file = folder.resolve("demo.pub.city.json");
		String[] args = { file.toString(), "-e", base.toString(), "-e",
				folder.resolve("tessera-evidence.ext.json").toString(), "--only", "cjval,vocabulary", "-r" };
		ObjectNode attributes = (ObjectNode) copy.at("/CityObjects/demo-house-r01/attributes");
		ObjectNode assessment = (ObjectNode) attributes.get("+assessment");

		attributes.put("+use", "storeroom");
		assessment.set("use", assessment.get("object").deepCopy());
		Files.writeString(file, copy.toString());
		Result judged = run(args);
		assertThat(judged.code).as(judged.out).isZero();

		assessment.remove("use");
		Files.writeString(file, copy.toString());
		Result unjudged = run(args);
		assertThat(unjudged.code).as(unjudged.out).isEqualTo(1);
		JsonNode report = MAPPER.readTree(unjudged.out);
		assertThat(report.at("/validators/0/valid").asBoolean()).as("cjval cannot see it").isTrue();
		assertThat(report.at("/validators/1/findings")).hasSize(1);
		assertThat(report.at("/validators/1/findings/0/code").asString()).isEqualTo("facet-missing");
		assertThat(report.at("/validators/1/findings/0/path").asString()).isEqualTo("demo-house-r01");
	}

	@Test
	void aBrokenCityIsLeftToTheChecks() throws IOException {
		Path folder = folder("base");
		Path broken = folder.resolve("broken.city.json");
		Files.writeString(broken, "{");
		Result result = run(broken.toString(), "-d", folder.toString(), "--only", "tessera", "-r");
		assertThat(result.code).isEqualTo(1);
	}

	/**
	 * Without a schema folder the file's stamp picks the format from the jar. The later
	 * pairs are the 0.4.0 one with the later version in its stamp and addresses.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "0.4.0", "0.5.0", "0.6.0" })
	void theStampPicksTheFormatFromTheJar(String version) throws IOException {
		Path folder = published();
		Path city = restamped(folder.resolve("demo.city.json"), version);
		Path geo = restamped(folder.resolve("demo.geojson"), version);
		Result result = run(city.toString(), "-g", geo.toString(), "-r");
		assertThat(result.code).as(result.out + result.err).isZero();
		Result given = run(city.toString(), "-d", folder("base").toString(), "--only", "tessera", "-r");
		assertThat(given.code).as("a folder given is the one used, and this one is an early draft").isEqualTo(1);

		ObjectNode doc = (ObjectNode) MAPPER.readTree(city.toFile());
		((ObjectNode) doc.at("/CityObjects/demo-house/attributes")).put("kind", "no-such-kind");
		Files.writeString(city, doc.toString());
		Result bad = run(city.toString(), "-g", geo.toString(), "--format", "llm");
		assertThat(bad.code).as(bad.out).isEqualTo(1);
		assertThat(bad.out).contains("no-such-kind").doesNotContain("tessera stamp");
	}

	@Test
	void oneBatchReadsEachLineInItsOwnFormat() throws IOException {
		Path folder = published();
		List<String> lines = new ArrayList<>();
		for (String version : List.of("0.6.0", "0.7.0", "0.4.0")) {
			Path city = Files.writeString(folder.resolve(version + ".city.json"),
					Files.readString(folder.resolve("demo.city.json")).replace("0.4.0", version));
			lines.add(MAPPER.createObjectNode().put("city", city.toString()).toString());
		}
		Result batch = batch(String.join("\n", lines));
		assertThat(batch.code).isEqualTo(2);
		String[] reports = batch.out.strip().split("\n");
		assertThat(MAPPER.readTree(reports[0]).get("valid").asBoolean()).as(reports[0]).isTrue();
		assertThat(MAPPER.readTree(reports[1]).at("/validators/0/findings/0/message").asString()).contains("0.7.0")
			.contains("0.3.0, 0.4.0, 0.5.0, 0.6.0");
		assertThat(MAPPER.readTree(reports[2]).get("valid").asBoolean()).as(reports[2]).isTrue();
	}

	@Test
	void anUnknownStampStopsOnlyTheFormatCheck() throws IOException {
		Path folder = folder("base");
		Path city = restamped(folder.resolve("demo.city.json"), "0.7.0");
		Result stopped = run(city.toString());
		assertThat(stopped.code).isEqualTo(2);
		assertThat(stopped.err).contains("this jar holds the tessera formats 0.3.0, 0.4.0, 0.5.0, 0.6.0");
		assertThat(run(city.toString(), "--format", "llm").code).isEqualTo(2);
		Result geometry = run(city.toString(), "--only", "geometry");
		assertThat(geometry.code).as(geometry.out + geometry.err).isZero();
		assertThat(run(city.toString(), "--no-format").code).as("cjval lacks the extensions").isEqualTo(1);
	}

	@Test
	void anExtensionTheJarDoesNotHoldStopsTheFormatCheck() throws IOException {
		Path folder = folder("base");
		Path city = folder.resolve("demo.city.json");
		ObjectNode doc = (ObjectNode) MAPPER.readTree(city.toFile());
		((ObjectNode) doc.at("/extensions/tessera")).put("url", "https://example.org/tessera.ext.json");
		Files.writeString(city, doc.toString());
		Result result = run(city.toString());
		assertThat(result.code).isEqualTo(2);
		assertThat(result.err).contains("'tessera'").contains("https://example.org").contains("--schema-dir");
		assertThat(run(city.toString(), "-d", folder.toString(), "--only", "tessera").code).isZero();
	}

	/**
	 * The example town published with format 0.4.0 (tessera-formats, commit 701da0e).
	 */
	private Path published() throws IOException {
		Path folder = Files.createDirectories(this.directory.resolve("published"));
		for (String file : List.of("demo.city.json", "demo.geojson")) {
			Files.writeString(folder.resolve(file), resource("f040-published/" + file));
		}
		return folder;
	}

	private static Path restamped(Path file, String version) throws IOException {
		return Files.writeString(file, Files.readString(file).replace("0.4.0", version));
	}

	private Path folder(String name) throws IOException {
		Path folder = Files.createDirectories(this.directory.resolve(name));
		for (String file : SHARED) {
			Files.writeString(folder.resolve(file), resource("f040-folder/shared/" + file));
		}
		List<String> own = new ArrayList<>(OWN);
		if ("theatre".equals(name)) {
			own.add("tessera-theatre.ext.json");
		}
		for (String file : own) {
			Files.writeString(folder.resolve(file), resource("f040-folder/" + name + "/" + file));
		}
		return folder;
	}

	private static ObjectNode line(Path folder) {
		return MAPPER.createObjectNode()
			.put("city", folder.resolve("demo.city.json").toString())
			.put("geojson", folder.resolve("demo.geojson").toString())
			.put("schema_dir", folder.toString());
	}

	private static Result batch(String manifest, String... options) {
		List<String> args = new ArrayList<>(List.of("--batch"));
		args.addAll(List.of(options));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new ValidateCommand(new ByteArrayInputStream(manifest.getBytes(StandardCharsets.UTF_8)))
			.run(args.toArray(String[]::new), new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	private static Result run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new ValidateCommand().run(args, new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = SchemaFolder040Test.class.getResourceAsStream("/" + name)) {
			if (in == null) {
				throw new IOException("Missing test resource " + name);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private record Result(int code, String out, String err) {
	}

}
