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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.alexmond.tesseratools.geometry.GeometryChecks;
import org.alexmond.tesseratools.tessera.FormatRules;
import org.alexmond.tesseratools.tessera.TesseraSchema;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The combined command on the core's synthetic seed pair (format 0.3.0), with a register
 * (+sources, and sources in the GeoJSON file) declared by the tessera Extension it names
 * and the terrain's ground stated, so that it keeps the published format rules.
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
		ObjectNode copy = FormatRules.plusCopy(main, Set.of("measuredHeight", "roofType"), Map.of("tessera", ref));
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
		assertThat(run(this.city.toString(), "--copy").err).contains("needs a value");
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

	@Test
	void onlyAndNoOptionsChooseTheValidators() throws IOException {
		Result only = run(this.city.toString(), "-g", this.geo.toString(), "--only", "tessera,geojson", "-r");
		assertThat(only.code).as(only.err).isZero();
		assertThat(validators(only)).containsExactly("geojson twins.geojson", "tessera");
		Result noCjval = run(this.city.toString(), "--no-cjval", "--no-geometry", "-r");
		assertThat(validators(noCjval)).containsExactly("tessera");
		assertThat(run(this.city.toString(), "--only", "nope").err).contains("Unknown validator nope");
		Result nothing = run(this.city.toString(), "--only", "geojson");
		assertThat(nothing.code).isEqualTo(2);
		assertThat(nothing.err).contains("Nothing to run");
	}

	@Test
	void rawCjvalReadsTheExtensionsAFileNamesAndExtensionFiles() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		ObjectNode plus = FormatRules.plusCopy(doc, Set.of("measuredHeight", "roofType"),
				Map.of("tessera",
						MAPPER.createObjectNode()
							.put("url", MAPPER.readTree(new TesseraSchema().extension()).path("url").asString())
							.put("version", "0.3.0")));
		Path file = this.directory.resolve("plus.city.json");
		Files.writeString(file, plus.toString());
		Result named = run(file.toString(), "--only", "cjval", "-r");
		assertThat(named.code).as("the format's file of the Extension it names").isZero();
		ObjectNode unnamed = plus.deepCopy();
		unnamed.remove("extensions");
		Path bare = this.directory.resolve("unnamed.city.json");
		Files.writeString(bare, unnamed.toString());
		assertThat(run(bare.toString(), "--only", "cjval", "-r").code).isEqualTo(1);
		ObjectNode elsewhere = plus.deepCopy();
		((ObjectNode) elsewhere.path("extensions").path("tessera")).put("url", "https://example.org/city.ext.json");
		Path other = this.directory.resolve("elsewhere.city.json");
		Files.writeString(other, elsewhere.toString());
		assertThat(run(other.toString(), "--only", "cjval", "-r").code).as("not the format's file").isEqualTo(1);
		Path extension = this.directory.resolve("tessera.ext.json");
		Files.writeString(extension, new TesseraSchema().extension());
		Result with = run(file.toString(), "--only", "cjval", "-e", extension.toString(), "-r");
		assertThat(with.code).as(with.out).isZero();
		assertThat(run(file.toString(), "-e", this.directory.resolve("none.json").toString()).code).isEqualTo(2);
	}

	@Test
	void anExtensionThatPointsAtAnotherFileCannotRun() throws IOException {
		Path city = copy("f040/b2-refrel-ok.city.json");
		Path evidence = copy("f040/tessera-evidence.ext.json");
		Path theatre = copy("f040/tessera-theatre-refrel.ext.json");
		Result report = run(city.toString(), "--only", "cjval", "-e", evidence.toString(), "-e", theatre.toString(),
				"-r");
		assertThat(report.code).as(report.out + report.err).isEqualTo(2);
		JsonNode finding = MAPPER.readTree(report.out).at("/validators/0/findings/0");
		assertThat(finding.path("code").asString()).isEqualTo("cannot_run");
		assertThat(finding.path("message").asString()).contains("'tessera-theatre'")
			.contains("tessera-evidence.ext.json#/$defs/assessment_facet");
		Result text = run(city.toString(), "--only", "cjval", "-e", evidence.toString(), "-e", theatre.toString());
		assertThat(text.code).isEqualTo(2);
		assertThat(text.out).contains("CANNOT RUN").contains("'tessera-theatre'");
	}

	@Test
	void anExtensionFileIsAppliedOnlyWhenTheFileDeclaresIt() throws IOException {
		Path evidence = copy("f040/tessera-evidence.ext.json");
		Path valid = copy("f040/a1-valid.city.json");
		Result declared = run(valid.toString(), "--only", "cjval", "-e", evidence.toString(), "-r");
		assertThat(declared.code).as(declared.out).isZero();
		assertThat(codes(declared.out)).doesNotContain("extension_not_declared", "extension_not_given");

		Path undeclared = copy("f040/a1-noext-decl.city.json");
		Result notDeclared = run(undeclared.toString(), "--only", "cjval", "-e", evidence.toString(), "-r");
		assertThat(notDeclared.code).as("the +assessment attribute has no schema").isEqualTo(1);
		JsonNode warning = finding(notDeclared.out, "extension_not_declared");
		assertThat(warning.path("warning").asBoolean()).isTrue();
		assertThat(warning.path("message").asString()).contains(evidence.toString()).contains("'tessera-evidence'");

		Path renamed = copy("f040/zzz-renamed-evidence.ext.json");
		Result other = run(valid.toString(), "--only", "cjval", "-e", renamed.toString(), "-r");
		assertThat(other.code).isEqualTo(1);
		assertThat(finding(other.out, "extension_not_declared").path("message").asString()).contains("'zzz-other'");
		JsonNode missing = finding(other.out, "extension_not_given");
		assertThat(missing.path("warning").asBoolean()).isFalse();
		assertThat(missing.path("message").asString()).contains("'tessera-evidence'")
			.contains("https://formats.example.invalid/tessera-evidence/0.1.0/tessera-evidence.ext.json");

		Path sameUrl = this.directory.resolve("same-url.ext.json");
		Files.writeString(sameUrl,
				resource("f040/zzz-renamed-evidence.ext.json").replace(
						"https://formats.example.invalid/zzz/zzz.ext.json",
						"https://formats.example.invalid/tessera-evidence/0.1.0/tessera-evidence.ext.json"));
		Result byUrl = run(valid.toString(), "--only", "cjval", "-e", sameUrl.toString(), "-r");
		assertThat(byUrl.code).as("matched by its url: " + byUrl.out).isZero();
	}

	@Test
	void theVocabularyRulesRunWhenAnAppliedExtensionDeclaresWords() throws IOException {
		Path city = copy("f040/b3-kinds.city.json");
		Path evidence = declare("f040/tessera-evidence.ext.json",
				"{\"facets\": [\"object\", \"position\", \"shape\", \"height\"]}");
		Path theatre = declare("f040/tessera-theatre.ext.json",
				"{\"kinds\": {\"theatre\": {\"kindObject\": \"+theatre\"}, \"odeion\": {\"kindObject\": \"+theatre\"}}}");
		Result result = run(city.toString(), "--no-geometry", "--no-format", "-e", evidence.toString(), "-e",
				theatre.toString(), "-r");
		assertThat(result.code).as(result.out).isEqualTo(1);
		assertThat(validators(result.out)).containsExactly("cjval", "vocabulary");
		assertThat(codes(result.out)).containsExactly("kind-undeclared", "kind-undeclared");

		Path plain = copy("f040/tessera-theatre.ext.json");
		Path plainEvidence = copy("f040/tessera-evidence.ext.json");
		Result none = run(city.toString(), "--no-geometry", "--no-format", "-e", plainEvidence.toString(), "-e",
				plain.toString(), "-r");
		assertThat(validators(none.out)).as("no extension declares words").containsExactly("cjval");
		Result asked = run(city.toString(), "--only", "cjval,vocabulary", "-e", plainEvidence.toString(), "-e",
				plain.toString(), "-r");
		JsonNode vocabulary = MAPPER.readTree(asked.out).at("/validators/1");
		assertThat(vocabulary.path("name").asString()).isEqualTo("vocabulary");
		assertThat(vocabulary.path("not_checked")).hasSize(4);
	}

	@Test
	void theEvidenceModeChecksAForeignGeoJsonFile() throws IOException {
		Path schema = declare("f040/tessera-evidence.geojson.schema.json",
				"{\"facets\": [\"object\", \"position\", \"shape\"]}");
		Result valid = run(copy("f040/g1-valid.geojson").toString(), "--evidence", "--evidence-schema",
				schema.toString(), "-r");
		assertThat(valid.code).as(valid.out).isZero();
		assertThat(validators(valid.out)).containsExactly("geojson", "evidence");
		for (String bad : List.of("g2-bad-ptier.geojson", "g3-bad-sources.geojson")) {
			Result result = run(copy("f040/" + bad).toString(), "--evidence", "--evidence-schema", schema.toString(),
					"-r");
			assertThat(result.code).as(bad + result.out).isEqualTo(1);
			assertThat(codes(result.out)).as(bad).contains("evidence-schema");
		}
		Result facet = run(copy("f040/g4-unknown-facet.geojson").toString(), "--evidence", "--evidence-schema",
				schema.toString(), "-r");
		assertThat(facet.code).isEqualTo(1);
		assertThat(finding(facet.out, "facet-undeclared").path("message").asString()).contains("'caryatids'");
		Result noSchema = run(copy("f040/g1-valid.geojson").toString(), "--evidence");
		assertThat(noSchema.code).isEqualTo(2);
		assertThat(noSchema.err).contains("--evidence-schema");
		ObjectNode outside = (ObjectNode) MAPPER.readTree(schema.toFile());
		((ObjectNode) outside.at("/properties/features/items/properties/properties/properties/assessment")).put("$ref",
				"https://formats.example.invalid/elsewhere.json#/x");
		Path elsewhere = this.directory.resolve("elsewhere.geojson.schema.json");
		Files.writeString(elsewhere, outside.toString());
		Result external = run(copy("f040/g1-valid.geojson").toString(), "--evidence", "--evidence-schema",
				elsewhere.toString(), "-r");
		assertThat(external.code).as(external.out + external.err).isEqualTo(2);
		assertThat(finding(external.out, "cannot_run").path("message").asString())
			.contains("https://formats.example.invalid/elsewhere.json#/x");
		Result mixed = run(copy("f040/g1-valid.geojson").toString(), "--evidence", "--only", "cjval");
		assertThat(mixed.code).isEqualTo(2);
		assertThat(mixed.err).contains("--evidence chooses its own checks");
		Result alone = run(copy("f040/g1-valid.geojson").toString(), "--evidence-schema", schema.toString());
		assertThat(alone.code).isEqualTo(2);
		assertThat(alone.err).contains("--evidence-schema needs --evidence");
	}

	@Test
	void theEvidenceModeChecksAForeignCityJsonFile() throws IOException {
		Path evidence = declare("f040/tessera-evidence.ext.json",
				"{\"facets\": [\"object\", \"position\", \"shape\"]}");
		ObjectNode city = (ObjectNode) MAPPER.readTree(resource("f040/a1-valid.city.json"));
		((ObjectNode) city.at("/CityObjects/b1/attributes/+assessment")).remove("height");
		Path valid = this.directory.resolve("evidence-only.city.json");
		Files.writeString(valid, city.toString());
		Result ok = run(valid.toString(), "--evidence", "-e", evidence.toString(), "-r");
		assertThat(ok.code).as(ok.out).isZero();
		assertThat(validators(ok.out)).containsExactly("cjval", "vocabulary", "evidence");

		Result height = run(copy("f040/a1-valid.city.json").toString(), "--evidence", "-e", evidence.toString(), "-r");
		assertThat(height.code).isEqualTo(1);
		assertThat(finding(height.out, "facet-undeclared").path("message").asString()).contains("'height'");

		Result kind = run(copy("f040/a3-kind-no-tessera.city.json").toString(), "--evidence", "-e", evidence.toString(),
				"-r");
		assertThat(kind.code).isEqualTo(1);
		JsonNode beyond = finding(kind.out, "beyond-evidence");
		assertThat(beyond.path("warning").asBoolean()).as("another layer is allowed beside it").isTrue();
		assertThat(beyond.path("path").asString()).isEqualTo("b1");
		assertThat(beyond.path("message").asString()).contains("+kind");

		ObjectNode foreign = (ObjectNode) MAPPER.readTree(resource("f040/a1-valid.city.json"));
		ObjectNode attributes = (ObjectNode) foreign.at("/CityObjects/b1/attributes");
		attributes.removeAll();
		attributes.put("name", "Hall").putObject("assessment").putObject("caryatids").put("p", 0.5);
		Path plain = this.directory.resolve("plain.city.json");
		Files.writeString(plain, foreign.toString());
		Result plainNames = run(plain.toString(), "--evidence", "-e", evidence.toString(), "-r");
		assertThat(codes(plainNames.out)).as("a plain attribute of a foreign file is not the evidence layer's")
			.doesNotContain("facet-undeclared");
	}

	@Test
	void theEvidenceModeRunsInBatchOneFilePerLine() throws IOException {
		Path evidence = declare("f040/tessera-evidence.ext.json",
				"{\"facets\": [\"object\", \"position\", \"shape\"]}");
		Path schema = declare("f040/tessera-evidence.geojson.schema.json",
				"{\"facets\": [\"object\", \"position\", \"shape\"]}");
		ObjectNode city = (ObjectNode) MAPPER.readTree(resource("f040/a1-valid.city.json"));
		((ObjectNode) city.at("/CityObjects/b1/attributes/+assessment")).remove("height");
		Path valid = this.directory.resolve("evidence-only.city.json");
		Files.writeString(valid, city.toString());
		Path height = copy("f040/a1-valid.city.json");
		Path geo = copy("f040/g1-valid.geojson");
		String manifest = String.join("\n", line(valid, null), line(height, null), line(geo, null));
		Result result = batch(manifest, "--evidence", "-e", evidence.toString(), "--evidence-schema",
				schema.toString());
		assertThat(result.code).as(result.out + result.err).isEqualTo(1);
		String[] lines = result.out.split("\n");
		assertThat(lines).hasSize(3);
		assertThat(validators(lines[0])).containsExactly("cjval", "vocabulary", "evidence");
		assertThat(MAPPER.readTree(lines[0]).get("valid").asBoolean()).isTrue();
		assertThat(codes(lines[1])).contains("facet-undeclared");
		assertThat(validators(lines[2])).containsExactly("geojson", "evidence");
		assertThat(MAPPER.readTree(lines[2]).get("valid").asBoolean()).isTrue();

		Result pair = batch(line(valid, geo), "--evidence", "-e", evidence.toString());
		assertThat(pair.code).isEqualTo(2);
		assertThat(finding(pair.out, "cannot_run").path("message").asString()).contains("one file per line");
	}

	private Path declare(String name, String member) throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(resource(name));
		extension.set("tesseraVocabulary", MAPPER.readTree(member));
		Path file = this.directory.resolve("declared-" + Path.of(name).getFileName());
		Files.writeString(file, extension.toString());
		return file;
	}

	private static List<String> codes(String report) {
		List<String> codes = new ArrayList<>();
		MAPPER.readTree(report)
			.path("validators")
			.forEach((v) -> v.path("findings").forEach((f) -> codes.add(f.path("code").asString())));
		return codes;
	}

	private static JsonNode finding(String report, String code) {
		for (JsonNode validator : MAPPER.readTree(report).path("validators")) {
			for (JsonNode finding : validator.path("findings")) {
				if (code.equals(finding.path("code").asString())) {
					return finding;
				}
			}
		}
		throw new AssertionError("no " + code + " finding in " + report);
	}

	private Path copy(String name) throws IOException {
		Path file = this.directory.resolve(Path.of(name).getFileName().toString());
		Files.writeString(file, resource(name));
		return file;
	}

	@Test
	void theClosureProfileRunsOnlyTheShellCodes() {
		Result closure = run(this.city.toString(), "--only", "geometry", "--profile", "closure", "-r");
		assertThat(closure.code).as(closure.out).isZero();
		JsonNode geometry = MAPPER.readTree(closure.out).get("validators").get(0);
		assertThat(geometry.get("name").asString()).isEqualTo("geometry");
		assertThat(geometry.get("not_checked").get(0).asString()).isEqualTo(GeometryChecks.CLOSURE_ONLY);
		assertThat(run(this.city.toString(), "--profile", "tessera").err).contains("Unknown profile");
	}

	@Test
	void theQualityProfileRunsExcavatedCoverageAndNamesTheRest() throws IOException {
		ObjectNode city = (ObjectNode) MAPPER.readTree(this.city.toFile());
		city.path("CityObjects").properties().forEach((entry) -> {
			if (entry.getValue().path("attributes").has("excavated")) {
				((ObjectNode) entry.getValue().path("attributes")).remove("excavated");
			}
		});
		ObjectNode house = city.withObject("CityObjects")
			.putObject("dug-house")
			.put("type", "Building")
			.putObject("attributes");
		house.put("kind", "building").put("excavated", "excavated");
		Path file = this.directory.resolve("dug.city.json");
		Files.writeString(file, city.toString());

		String plain = run(file.toString(), "--only", "tessera", "-r").out;
		assertThat(plain).doesNotContain("\"code\":\"excavated-coverage\"")
			.contains("ground-depth-limit, excavated-coverage");
		Result quality = run(file.toString(), "--only", "tessera", "--profile", "tessera-quality,closure", "-r");
		assertThat(quality.code).isEqualTo(1);
		assertThat(finding(quality.out, "excavated-coverage")).isNotNull();
		JsonNode notChecked = MAPPER.readTree(quality.out).at("/validators/0/not_checked");
		assertThat(notChecked.toString()).contains("no-float").doesNotContain("excavated-coverage");
		assertThat(run(file.toString(), "--no-format", "--profile", "tessera-quality").err)
			.contains("drop --no-format");
	}

	@Test
	void versionNamesTheFormat() {
		Result version = run("--version");
		assertThat(version.code).isZero();
		assertThat(version.out).startsWith("tessera-tools ").contains("(format tessera 0.3.0)");
	}

	@Test
	void batchPrintsOneReportPerLineInOrder() throws IOException {
		ObjectNode bad = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) bad.path("metadata").path("tessera_format")).put("version", "0.2.0");
		Path invalid = this.directory.resolve("bad.city.json");
		Files.writeString(invalid, bad.toString());
		String manifest = line(this.city, this.geo) + "\n\n" + line(invalid, null) + "\n";
		Result ok = batch(line(this.city, this.geo) + "\n", "--only", "tessera");
		assertThat(ok.code).as(ok.out + ok.err).isZero();
		Result result = batch(manifest, "--only", "tessera");
		assertThat(result.code).isEqualTo(1);
		String[] lines = result.out.strip().split("\n");
		assertThat(lines).hasSize(2);
		JsonNode first = MAPPER.readTree(lines[0]);
		assertThat(first.get("line").asInt()).isEqualTo(1);
		assertThat(first.get("valid").asBoolean()).isTrue();
		assertThat(first.get("file").asString()).isEqualTo(this.city.toString());
		JsonNode second = MAPPER.readTree(lines[1]);
		assertThat(second.get("line").asInt()).isEqualTo(3);
		assertThat(second.get("valid").asBoolean()).isFalse();
		Result broken = batch(manifest + "{\"city\": \"" + this.directory.resolve("none.city.json") + "\"}\nnot json\n",
				"--only", "tessera");
		assertThat(broken.code).isEqualTo(2);
		String[] four = broken.out.strip().split("\n");
		assertThat(four).hasSize(4);
		JsonNode missing = MAPPER.readTree(four[2]);
		assertThat(missing.get("validators").get(0).get("name").asString()).isEqualTo("run");
		assertThat(missing.get("validators").get(0).get("ran").asBoolean()).isFalse();
		assertThat(missing.get("validators").get(0).get("findings").get(0).get("code").asString())
			.isEqualTo("cannot_run");
		assertThat(MAPPER.readTree(four[3]).get("validators").get(0).get("findings").get(0).get("message").asString())
			.startsWith("Cannot parse the line");
		Path array = this.directory.resolve("array.city.json");
		Files.writeString(array, "[]");
		Result odd = batch(line(array, null) + "\n" + line(this.city, null) + "\n", "--only", "cjval,tessera");
		String[] two = odd.out.strip().split("\n");
		assertThat(two).as(odd.err).hasSize(2);
		assertThat(MAPPER.readTree(two[1]).get("line").asInt()).isEqualTo(2);
		Result perLine = batch("{\"city\": \"" + this.city + "\", \"only\": [\"tessera\"]}\n");
		assertThat(validators(perLine.out.strip())).containsExactly("tessera");
		assertThat(run("--batch", this.city.toString()).err).contains("from the manifest");
		assertThat(run("--batch", "-r").err).contains("drop --report");
	}

	@Test
	void theLlmFormatPrintsTheReportsFindingsAsPlainLines() throws IOException {
		ObjectNode bad = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) bad.path("metadata").path("tessera_format")).put("version", "0.2.0");
		bad.remove("+sources");
		Path invalid = this.directory.resolve("bad.city.json");
		Files.writeString(invalid, bad.toString());
		Result llm = run(invalid.toString(), "--format", "llm");
		assertThat(llm.code).isEqualTo(1);
		List<String> lines = List.of(llm.out.strip().split("\n"));
		assertThat(lines.get(0)).startsWith("bad.city.json: INVALID, ");
		assertThat(lines.get(1)).startsWith("counts: ");
		assertThat(lines).contains("error tessera stamp (the format stamp): 1");
		assertThat(counts(lines)).isEqualTo(counts(MAPPER.readTree(run(invalid.toString(), "-r").out)));
		Result valid = run(this.city.toString(), "-g", this.geo.toString(), "--format", "llm");
		assertThat(valid.code).isZero();
		assertThat(valid.out).startsWith("seed.city.json: VALID, 0 errors, 0 warnings");
		Result capped = run(invalid.toString(), "--format", "llm", "--max-lines", "1", "--max-ids", "2");
		assertThat(capped.out).contains("[lines cut]", "every rule's header and fix line are kept");
	}

	@Test
	void theLlmFormatOfTheCoresGeometryRedsIsExactly() throws IOException {
		Path file = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(file, resource("g02-geometry-reds.city.json"));
		Result llm = run(file.toString(), "--format=llm");
		assertThat(llm.code).isEqualTo(1);
		assertThat(llm.out).isEqualTo(resource("g02-geometry-reds.llm.txt"));
		assertThat(counts(List.of(llm.out.split("\n"))))
			.isEqualTo(counts(MAPPER.readTree(run(file.toString(), "-r").out)));
	}

	/**
	 * The count per section from the llm counts line: {@code error geometry 405 -> 1}.
	 */
	private static Map<String, Integer> counts(List<String> lines) {
		Map<String, Integer> counts = new TreeMap<>();
		for (String entry : lines.get(1).substring("counts: ".length()).split(", ")) {
			boolean warning = entry.contains(" (warning) ");
			String plain = entry.replace(" (warning)", "");
			int space = plain.lastIndexOf(' ');
			counts.put((warning ? "warning " : "error ") + plain.substring(0, space),
					Integer.parseInt(plain.substring(space + 1)));
		}
		return counts;
	}

	/**
	 * The same count from the JSON report.
	 */
	private static Map<String, Integer> counts(JsonNode report) {
		Map<String, Integer> counts = new TreeMap<>();
		for (JsonNode validator : report.get("validators")) {
			for (JsonNode finding : validator.get("findings")) {
				counts.merge((finding.get("warning").asBoolean() ? "warning " : "error ")
						+ validator.get("name").asString() + " " + finding.get("code").asString(), 1, Integer::sum);
			}
		}
		return counts;
	}

	@Test
	void theLlmFormatOptionsAreChecked() {
		assertThat(run(this.city.toString(), "--format", "llm", "-r").err).contains("drop --report");
		assertThat(run(this.city.toString(), "--format", "llm", "-s").code).isEqualTo(2);
		assertThat(run(this.city.toString(), "--format", "xml").err).contains("Unknown format xml");
		assertThat(run(this.city.toString(), "--max-ids", "3").err).contains("need --format llm");
		assertThat(run(this.city.toString(), "--format", "llm", "--max-lines", "0").err)
			.contains("whole number of at least 1");
		assertThat(run(this.city.toString(), "--format").err).contains("needs a value");
		assertThat(run(this.city.toString(), "--format", "text", "-s").code).isZero();
	}

	@Test
	void batchPrintsOneLlmBlockPerLine() throws IOException {
		ObjectNode bad = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) bad.path("metadata").path("tessera_format")).put("version", "0.2.0");
		Path invalid = this.directory.resolve("bad.city.json");
		Files.writeString(invalid, bad.toString());
		Result result = batch(line(this.city, this.geo) + "\n" + line(invalid, null) + "\nnot json\n", "--only",
				"tessera", "--format", "llm");
		assertThat(result.code).isEqualTo(2);
		String[] blocks = result.out.strip().split("\n\n");
		assertThat(blocks).hasSize(3);
		assertThat(blocks[0]).startsWith("line 1: " + this.city + ": VALID");
		assertThat(blocks[1]).startsWith("line 2: " + invalid + ": INVALID").contains("error tessera stamp");
		assertThat(blocks[2]).startsWith("line 3: : CANNOT RUN: Cannot parse the line");
	}

	@Test
	void eachBatchLineTakesItsOwnRulesFile() throws IOException {
		Path reds = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(reds, resource("g02-geometry-reds.city.json"));
		Path rules = Files.writeString(this.directory.resolve("mine.json"),
				"{\"rules\": [{\"id\": \"within-support\", \"name\": \"mine\", \"fix\": \"my fix\"}]}");
		Path broken = Files.writeString(this.directory.resolve("broken.json"), "{");
		String own = MAPPER.createObjectNode().put("city", reds.toString()).put("rules", rules.toString()).toString();
		String bad = MAPPER.createObjectNode().put("city", reds.toString()).put("rules", broken.toString()).toString();
		Result result = batch(line(reds, null) + "\n" + own + "\n" + bad + "\n", "--only", "tessera", "--format",
				"llm");
		assertThat(result.code).isEqualTo(2);
		String[] blocks = result.out.strip().split("\n\n");
		assertThat(blocks).hasSize(3);
		assertThat(blocks[0]).contains("error tessera within-support (lies within its support): 4\n  fix: Move");
		assertThat(blocks[1]).contains("error tessera within-support (mine): 4\n  fix: my fix")
			.contains("error tessera rests-on-support: 3\n  ");
		assertThat(blocks[2]).startsWith("line 3: " + reds + ": CANNOT RUN: Cannot use " + broken);
		Result single = run(reds.toString(), "--only", "tessera", "--format", "llm", "--rules", rules.toString());
		assertThat(single.out).contains("error tessera within-support (mine): 4\n  fix: my fix");
		assertThat(run(reds.toString(), "--rules", rules.toString()).err).contains("--rules needs --format llm.");
		assertThat(run(reds.toString(), "--format", "llm", "--no-format", "--rules", rules.toString()).err)
			.contains("drop --no-format");
		assertThat(batch("", "--rules", rules.toString(), "--format", "llm").err)
			.contains("--batch takes its files from the manifest");
	}

	@Test
	void aCjvalWarningIsPrintedOnceWhenRawCjvalRan() throws IOException {
		Path reds = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(reds, resource("g02-geometry-reds.city.json"));
		Result both = run(reds.toString(), "--only", "cjval,tessera", "--format", "llm");
		assertThat(both.out).contains("warning cjval duplicate_vertices: 4")
			.doesNotContain("warning tessera cjval-warning");
		Result alone = run(reds.toString(), "--only", "tessera", "--format", "llm");
		assertThat(alone.out)
			.contains("warning tessera cjval-warning (cjval's warnings on the + copy with the format's extensions): 4\n"
					+ "  duplicate_vertices: Vertex (23000, 1000, 500) duplicated");
	}

	@Test
	void waiversComeFromTheOptionOrTheBatchLine() throws IOException {
		Path reds = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(reds, resource("g02-geometry-reds.city.json"));
		Path waivers = Files.writeString(this.directory.resolve("waivers.json"), """
				{"waive": [{"check": "geometry", "code": "102", "path": "w-flat", "who": "alex", "date": "2026-12-16",
				            "reason": "a test face"}],
				 "skip": [{"check": "cjval", "code": "duplicate_vertices", "who": "alex", "date": "2026-12-16",
				           "reason": "shared corners"}]}""");
		Result result = run(reds.toString(), "--format", "llm", "--waivers", waivers.toString());
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).startsWith("g02-geometry-reds.city.json: INVALID, 9 errors, 0 warnings, 4 waived")
			.contains("waived geometry 102 (consecutive points same): 4\n  waived: a test face (alex, 2026-12-16)")
			.contains("cjval (duplicate_vertices: skipped, shared corners (alex, 2026-12-16))");
		String own = MAPPER.createObjectNode()
			.put("city", reds.toString())
			.put("waivers", waivers.toString())
			.toString();
		Result batch = batch(line(reds, null) + "\n" + own + "\n", "--only", "geometry", "--format", "llm");
		String[] blocks = batch.out.strip().split("\n\n");
		assertThat(blocks[0]).contains("error geometry 102");
		assertThat(blocks[1]).contains("waived geometry 102")
			.doesNotContain("unused_waiver")
			.as("the skip names cjval, which --only leaves out; a skip that matches nothing is not reported")
			.doesNotContain("duplicate_vertices");
		Result shared = batch(line(reds, null) + "\n" + line(reds, null) + "\n", "--only", "geometry", "--format",
				"llm", "--waivers", waivers.toString());
		assertThat(shared.out.strip().split("\n\n")).hasSize(2)
			.allSatisfy((block) -> assertThat(block).contains("waived geometry 102"));
		Path typo = Files.writeString(this.directory.resolve("typo.json"), "{\"skip\": [{\"check\": \"geometery\", "
				+ "\"code\": \"102\", \"who\": \"alex\", \"date\": \"2026-12-16\", \"reason\": \"r\"}]}");
		Result unknown = run(reds.toString(), "--waivers", typo.toString());
		assertThat(unknown.code).isEqualTo(2);
		assertThat(unknown.err).contains("unknown validator geometery; known: cjval, geometry");
		Files.writeString(waivers, "{");
		Result broken = run(reds.toString(), "--waivers", waivers.toString());
		assertThat(broken.code).isEqualTo(2);
		assertThat(broken.err).contains("Cannot use " + waivers);
	}

	private String line(Path city, Path geo) {
		ObjectNode line = MAPPER.createObjectNode().put("city", city.toString());
		if (geo != null) {
			line.put("geojson", geo.toString());
		}
		return line.toString();
	}

	private static List<String> validators(String report) {
		List<String> names = new ArrayList<>();
		MAPPER.readTree(report).get("validators").forEach((v) -> names.add(v.get("name").asString()));
		return names;
	}

	private Result batch(String manifest, String... options) {
		List<String> args = new ArrayList<>(List.of("--batch"));
		args.addAll(List.of(options));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new ValidateCommand(new ByteArrayInputStream(manifest.getBytes(StandardCharsets.UTF_8)))
			.run(args.toArray(String[]::new), new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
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
