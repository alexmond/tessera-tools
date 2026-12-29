package org.alexmond.tesseratools.tessera.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.alexmond.tesseratools.tessera.FormatRules;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Tessera command on the core's synthetic seed pair (format 0.3.0), with a register
 * (+sources, and sources in the GeoJSON file) declared by the tessera Extension it names
 * and the terrain's ground stated, so that it keeps the published format rules.
 */
class TesseraCommandTest {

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
	void theSeedPairIsValid() {
		Result result = run(this.city.toString(), "--geojson", this.geo.toString(), "--report");
		assertThat(result.code).as(result.out).isZero();
		JsonNode report = MAPPER.readTree(result.out);
		assertThat(report.get("file").asString()).isEqualTo("seed.city.json");
		assertThat(report.get("valid").asBoolean()).isTrue();
		assertThat(report.get("validators").get(0).get("name").asString()).isEqualTo("tessera");
	}

	@Test
	void aWrongStampIsInvalid() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.path("metadata").path("tessera_format")).put("by", "hand");
		Files.writeString(this.city, doc.toString());
		Result result = run(this.city.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		JsonNode finding = MAPPER.readTree(result.out).get("validators").get(0).get("findings").get(0);
		assertThat(finding.get("code").asString()).isEqualTo("stamp");
	}

	@Test
	void aStampThisJarDoesNotHoldStopsAndNamesTheFormats() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.path("metadata").path("tessera_format")).put("version", "0.7.0");
		Files.writeString(this.city, doc.toString());
		Result result = run(this.city.toString(), "-r");
		assertThat(result.code).isEqualTo(2);
		assertThat(result.err).contains("0.7.0").contains("0.3.0, 0.4.0, 0.5.0, 0.6.0").contains("--schema-dir");
	}

	@Test
	void theQualityProfileRunsOnlyWhenAsked() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		ObjectNode objects = (ObjectNode) doc.get("CityObjects");
		objects.putObject("dug").put("type", "Building").putObject("attributes").put("excavated", "excavated");
		Files.writeString(this.city, doc.toString());
		assertThat(run(this.city.toString(), "-r").out).doesNotContain("\"code\" : \"excavated-coverage\"");
		Result asked = run(this.city.toString(), "--profile", "tessera-quality", "-r");
		assertThat(asked.code).isEqualTo(1);
		assertThat(asked.out).contains("\"code\" : \"excavated-coverage\"");
		for (String[] wrong : List.of(new String[] { "--profile" }, new String[] { "--profile", "closure" })) {
			Result result = run(
					Stream.concat(Stream.of(this.city.toString()), Stream.of(wrong)).toArray(String[]::new));
			assertThat(result.code).isEqualTo(2);
			assertThat(result.err).contains("known: tessera-quality");
		}
	}

	@Test
	void theQualityProfileWarnsOfASurerPartFrom040() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(Files.readString(this.city).replace("0.3.0", "0.5.0"));
		ObjectNode objects = (ObjectNode) doc.get("CityObjects");
		part(objects, "host", 0.5).put("type", "Building").putArray("children").add("room");
		part(objects, "room", 0.9).put("type", "BuildingRoom").putArray("parents").add("host");
		Files.writeString(this.city, doc.toString());
		assertThat(run(this.city.toString(), "-r").out).doesNotContain("\"code\" : \"part-certainty\"");
		JsonNode report = MAPPER.readTree(run(this.city.toString(), "--profile", "tessera-quality", "-r").out);
		assertThat(report.at("/validators/0/findings")
			.valueStream()
			.filter((found) -> "part-certainty".equals(found.get("code").asString()))).singleElement()
			.satisfies((found) -> assertThat(found.get("warning").asBoolean()).isTrue());
	}

	private static ObjectNode part(ObjectNode objects, String id, double p) {
		ObjectNode part = objects.putObject(id);
		part.putObject("attributes").putObject("assessment").putObject("object").put("p", p);
		return part;
	}

	@Test
	void theLlmFormatGivesTheVerdictAndTheStampInWords() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.path("metadata").path("tessera_format")).put("by", "hand");
		Files.writeString(this.city, doc.toString());
		Result result = run(this.city.toString(), "--format", "llm");
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).startsWith("seed.city.json: INVALID, 1 error, 0 warnings")
			.contains("error tessera stamp (the format stamp): 1");
		assertThat(run(this.city.toString(), "--format", "llm", "-s").err).contains("drop --report and --summary");
	}

	@Test
	void aDanglingTwinIsInvalidAndNamesTheTwin() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.geo.toFile());
		for (JsonNode feature : doc.path("features")) {
			if ("corridor".equals(feature.path("properties").path("kind").asString())) {
				((ObjectNode) feature.path("properties")).put("corridor_of", "nowhere");
			}
		}
		Files.writeString(this.geo, doc.toString());
		Result result = run(this.city.toString(), "-g", this.geo.toString());
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).contains("File is invalid").contains("names no feature");
	}

	@Test
	void aPublicationCopyIsCheckedAgainstItsMainFile() throws IOException {
		JsonNode main = MAPPER.readTree(this.city.toFile());
		ObjectNode ref = MAPPER.createObjectNode().put("url", "x").put("version", "0.3.0");
		ObjectNode copy = FormatRules.plusCopy(main, Set.of("measuredHeight", "roofType"), Map.of("tessera", ref));
		Path good = this.directory.resolve("seed.pub.city.json");
		Files.writeString(good, copy.toString());
		Result result = run(this.city.toString(), "--copy", good.toString(), "-s");
		assertThat(result.code).as(result.out).isZero();
		((ObjectNode) copy.path("CityObjects").path("demo-house").path("attributes")).put("+name", "Other");
		Path bad = this.directory.resolve("other.pub.city.json");
		Files.writeString(bad, copy.toString());
		Result other = run(this.city.toString(), "-c", good.toString(), "-c", bad.toString(), "-r");
		assertThat(other.code).isEqualTo(1);
		JsonNode validators = MAPPER.readTree(other.out).get("validators");
		assertThat(validators).hasSize(3);
		assertThat(validators.get(1).get("valid").asBoolean()).isTrue();
		assertThat(validators.get(2).get("findings").get(0).get("code").asString()).isEqualTo("copy");
	}

	@Test
	void brokenJsonInTheMainFileIsAFinding() throws IOException {
		Files.writeString(this.city, "{");
		Result result = run(this.city.toString(), "-r");
		assertThat(result.code).isEqualTo(1);
		assertThat(result.out).contains("json_syntax");
	}

	/**
	 * A city with a word of its own ({@code street.street_kind: lane}): the release
	 * folder the core built with that layer passes it; the format's own files do not.
	 */
	@Test
	void aCityLayerWordNeedsTheCitysOwnFiles() throws IOException {
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.path("CityObjects").path("demo-street-south").path("attributes").path("street"))
			.put("street_kind", "lane");
		Files.writeString(this.city, doc.toString());
		Path release = layerRelease();
		Result own = run(this.city.toString(), "--schema-dir", release.toString(), "-r");
		assertThat(own.code).as(own.out + own.err).isZero();
		Result generic = run(this.city.toString(), "-r");
		assertThat(generic.code).isEqualTo(1);
		assertThat(generic.out).contains("schema-cityjson").contains("street_kind").contains("\"cjval\"");
	}

	@Test
	void aReleaseFolderMissingAFileExitsTwo() throws IOException {
		Path release = layerRelease();
		Files.delete(release.resolve(TesseraValidator.EXTENSION));
		Result missing = run(this.city.toString(), "-d", release.toString());
		assertThat(missing.code).isEqualTo(2);
		assertThat(missing.err).contains("Cannot read file").contains(TesseraValidator.EXTENSION);
		Result none = run(this.city.toString(), "-d", this.directory.resolve("nowhere").toString());
		assertThat(none.code).isEqualTo(2);
		assertThat(none.err).contains("Cannot read schema folder");
	}

	/**
	 * A folder stamped 0.4.0 reads each extension the city declares as
	 * {@code <name>.ext.json}; one with no file there stops the run, named.
	 */
	@Test
	void aZeroFourFolderStopsOnADeclaredExtensionWithNoFile() throws IOException {
		Path release = layerRelease();
		Path format = release.resolve(TesseraValidator.FORMAT);
		ObjectNode facts = (ObjectNode) MAPPER.readTree(format.toFile());
		facts.putObject("stamp").put("name", "tessera").put("version", "0.4.0");
		Files.writeString(format, facts.toString());
		Files.writeString(release.resolve("tessera-theatre.ext.json"), "{");
		Result read = run(this.city.toString(), "-d", release.toString());
		assertThat(read.code).as("an undeclared file is never read; the stamp differs").isEqualTo(1);
		ObjectNode doc = (ObjectNode) MAPPER.readTree(this.city.toFile());
		((ObjectNode) doc.get("extensions")).putObject("tessera-stoa").put("url", "x").put("version", "0.4.0");
		Files.writeString(this.city, doc.toString());
		Result missing = run(this.city.toString(), "-d", release.toString());
		assertThat(missing.code).isEqualTo(2);
		assertThat(missing.err).contains("declares extension 'tessera-stoa'").contains("tessera-stoa.ext.json");
	}

	@Test
	void theReleaseFolderGivesFormatJsonAndTheStamp() throws IOException {
		Path release = layerRelease();
		Path format = release.resolve(TesseraValidator.FORMAT);
		ObjectNode facts = (ObjectNode) MAPPER.readTree(format.toFile());
		facts.putObject("stamp").put("name", "tessera").put("version", "0.3.1");
		Files.writeString(format, facts.toString());
		Result stamp = run(this.city.toString(), "-d", release.toString());
		assertThat(stamp.code).isEqualTo(1);
		assertThat(stamp.out).contains("stamp").contains("0.3.1");
		facts.remove("stamp");
		Files.writeString(format, facts.toString());
		Path extension = release.resolve(TesseraValidator.EXTENSION);
		ObjectNode ext = (ObjectNode) MAPPER.readTree(extension.toFile());
		ext.put("version", "0.3.2");
		Files.writeString(extension, ext.toString());
		Result fallback = run(this.city.toString(), "-d", release.toString());
		assertThat(fallback.code).isEqualTo(1);
		assertThat(fallback.out).contains("stamp").contains("0.3.2");
		Files.writeString(format, "{}");
		Result empty = run(this.city.toString(), "-d", release.toString());
		assertThat(empty.code).isEqualTo(2);
		assertThat(empty.err).contains("has no \"twins\"");
		Files.delete(format);
		Result missing = run(this.city.toString(), "-d", release.toString());
		assertThat(missing.code).isEqualTo(2);
		assertThat(missing.err).contains("Cannot read file").contains(TesseraValidator.FORMAT);
	}

	@Test
	void theLlmFormatNamesEachFormatRuleAndSaysHowToFixIt() throws IOException {
		Path reds = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(reds, resource("g02-geometry-reds.city.json"));
		Result bundled = run(reds.toString(), "--format", "llm");
		assertThat(bundled.code).isEqualTo(1);
		assertThat(bundled.out).contains("error tessera rests-on-support (rests on its support): 3\n"
				+ "  fix: Move the object so its lowest point meets the top of the object named in `rests_on`");
		Path rules = Files.writeString(this.directory.resolve("mine.json"), """
				{"rules": [{"id": "rests-on-support", "name": "on its support", "fix": null,
				            "fix_why": "a note here"}]}""");
		Result mine = run(reds.toString(), "--format=llm", "--rules=" + rules);
		assertThat(mine.out).contains("error tessera rests-on-support (on its support): 3\n  no fix: a note here")
			.contains("error tessera within-support: 4\n  ");
		assertThat(mine.out).doesNotContain("lies within its support");
		Path release = layerRelease();
		Result folder = run(reds.toString(), "--format", "llm", "-d", release.toString());
		assertThat(folder.out).contains("error tessera rests-on-support: 3\n  ").doesNotContain("fix: ");
		Files.writeString(release.resolve("rules.json"), "{");
		Result broken = run(reds.toString(), "--format", "llm", "-d", release.toString());
		assertThat(broken.code).isEqualTo(2);
		assertThat(broken.err).contains("Cannot use").contains("rules.json");
		assertThat(run(reds.toString(), "-r", "-d", release.toString()).code).as("--report never reads it")
			.isEqualTo(1);
		Result notLlm = run(reds.toString(), "--rules", rules.toString());
		assertThat(notLlm.code).isEqualTo(2);
		assertThat(notLlm.err).contains("--rules needs --format llm.");
	}

	@Test
	void waiversAcceptFindingsByObjectId() throws IOException {
		Path reds = this.directory.resolve("g02-geometry-reds.city.json");
		Files.writeString(reds, resource("g02-geometry-reds.city.json"));
		Path waivers = Files.writeString(this.directory.resolve("waivers.json"), """
				{"waive": [
				  {"check": "tessera", "code": "within-support", "path": "w-*", "who": "alex", "date": "2026-12-16",
				   "reason": "the podium edge is uncertain"},
				  {"check": "tessera", "code": "stamp", "who": "alex", "date": "2026-12-16", "reason": "a test file"},
				  {"check": "tessera", "code": "rests-on-support", "path": "r-*", "who": "alex",
				   "date": "2026-12-16", "reason": "test supports"},
				  {"check": "tessera", "code": "twin", "who": "alex", "date": "2026-12-16", "reason": "old"}
				]}""");
		Result result = run(reds.toString(), "--format", "llm", "--waivers", waivers.toString());
		assertThat(result.code).as(result.out).isZero();
		assertThat(result.out).startsWith("g02-geometry-reds.city.json: VALID, 0 errors, 5 warnings, 8 waived")
			.contains("waived tessera within-support (lies within its support): 4\n"
					+ "  waived: the podium edge is uncertain (alex, 2026-12-16)\n")
			.contains("warning waivers unused_waiver: 1\n  no finding matched waive tessera twin: old");
		JsonNode report = MAPPER.readTree(run(reds.toString(), "-r", "--waivers", waivers.toString()).out);
		assertThat(report.get("valid").asBoolean()).isTrue();
	}

	private Path layerRelease() throws IOException {
		Path release = Files.createDirectories(this.directory.resolve("release"));
		for (String name : List.of(TesseraValidator.CITYJSON_SCHEMA, TesseraValidator.GEOJSON_SCHEMA,
				TesseraValidator.EXTENSION, TesseraValidator.FORMAT)) {
			Files.writeString(release.resolve(name), resource("layer-release/" + name));
		}
		return release;
	}

	@Test
	void badArgumentsAndUnreadableFilesExitTwo() throws IOException {
		assertThat(run("--nope").err).contains("Unknown option");
		assertThat(run(this.city.toString(), this.city.toString()).err).contains("Only one");
		assertThat(run(this.city.toString(), "--geojson").err).contains("needs a file");
		assertThat(run(this.directory.resolve("missing.city.json").toString()).err).contains("Cannot read");
		Path broken = this.directory.resolve("broken.geojson");
		Files.writeString(broken, "{");
		Result parse = run(this.city.toString(), "-g", broken.toString());
		assertThat(parse.code).isEqualTo(2);
		assertThat(parse.err).contains("Cannot parse");
		assertThat(run().code).isEqualTo(2);
	}

	@Test
	void help() {
		Result help = run("-h");
		assertThat(help.code).isZero();
		assertThat(help.out).contains("tessera CITY.city.json");
	}

	private Result run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new TesseraCommand().run(args, new PrintStream(out), new PrintStream(err));
		return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = TesseraCommandTest.class.getResourceAsStream("/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private record Result(int code, String out, String err) {
	}

}
