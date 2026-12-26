package org.alexmond.tesseratools.cli;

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

import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.alexmond.tesseratools.tessera.FormatRules;
import org.alexmond.tesseratools.tessera.TesseraSchema;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What format 0.5.0 adds, on the example town of format 0.4.0 with the later version in
 * its stamp and addresses, and one change in each case. The files of the format come from
 * the jar.
 */
class Format050Test {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final String JUDGED = "{\"evidence\":\"plausible\",\"basis\":\"b\",\"sources\":[\"S0\"]}";

	private static final String TRACE = "\"trace\":[[14.0,40.0],[14.1,40.0]]";

	@TempDir
	Path directory;

	/**
	 * One value set in the main file: valid (ok), or refused by the schema (bad). In a
	 * 0.4.0 file each valid value is refused too: it is new in 0.5.0.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "ok  | demo-house      | rests_on     | ['terrain']",
			"bad | demo-house      | rests_on     | 'terrain'", "bad | demo-house      | rests_on     | []",
			"bad | demo-house      | rests_on     | [1]",
			"bad | demo-house      | rests_on     | ['terrain','terrain']",
			"ok  | demo-house      | excavated    | 'unknown'", "bad | demo-house      | excavated    | 'not_known'",
			"bad | demo-house      | open_water   | {'class':'sea'}",
			"ok  | demo-house-r01  | unknown_sides| [{TRACE,'assessment':{'footprint':{'source_kind':'chosen','evidence':'hypothesis','basis':'b'}}}]",
			"bad | demo-house-r01  | unknown_sides| [{TRACE,'assessment':{'footprint':{'source_kind':'chosen','evidence':'documented','basis':'b'}}}]",
			"bad | demo-house-r01  | unknown_sides| [{TRACE,'assessment':{'footprint':{'source_kind':'chosen','evidence':'hypothesis'}}}]",
			"bad | demo-house-r01  | unknown_sides| [{TRACE,'assessment':{'footprint':{'source_kind':'dig_edge','evidence':'plausible','basis':'b'}}}]",
			"bad | demo-house-r01  | unknown_sides| [{TRACE,'assessment':{'footprint':{'source_kind':'guess','evidence':'hypothesis','basis':'b'}}}]",
			"bad | demo-house-r01  | unknown_sides| []" }, quoteCharacter = '"')
	void theSchemaTestsTheNewFields(String verdict, String id, String field, String value) throws IOException {
		ObjectNode city = town("0.5.0");
		String json = value.replace("TRACE", TRACE).replace('\'', '"');
		attributes(city, id).set(field, MAPPER.readTree(json));
		List<String> codes = codes(city, "--only", "tessera");
		if ("bad".equals(verdict)) {
			assertThat(codes).contains("schema-cityjson");
			return;
		}
		assertThat(codes).doesNotContain("schema-cityjson", "cjval");
		ObjectNode older = town("0.4.0");
		attributes(older, id).set(field, MAPPER.readTree(json));
		assertThat(codes(older, "--only", "tessera")).as("new in 0.5.0").contains("schema-cityjson");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = { "ok  | {'cite':'x','work':{'type':'book'}}",
			"ok  | {'cite':'x','work':{'type':'book','author':[{'family':'Doe','given':'A.'}],'issued':{'date-parts':[[1998]]}}}",
			"bad | {'work':{'type':'book'}}", "bad | {'cite':'x','year':1998}", "bad | {'cite':'x','work':{}}",
			"bad | {'cite':'x','work':{'type':'song'}}", "bad | {'cite':'x','work':{'type':'book','note':'n'}}",
			"bad | {'cite':'x','work':{'type':'book','author':'Doe, A.'}}",
			"bad | {'cite':'x','work':{'type':'book','author':[{'family':'Doe','literal':'A. Doe'}]}}",
			"bad | {'cite':'x','work':{'type':'book','issued':1998}}",
			"bad | {'cite':'x','work':{'type':'book','DOI':'https://doi.org/10.1000/1'}}" })
	void theSchemaTestsTheWorkOfASource(String verdict, String source) throws IOException {
		ObjectNode city = town("0.5.0");
		((ObjectNode) city.get("+sources")).set("S0", MAPPER.readTree(source.replace('\'', '"')));
		List<String> codes = codes(city, "--only", "tessera");
		if ("bad".equals(verdict)) {
			assertThat(codes).contains("schema-cityjson");
		}
		else {
			assertThat(codes).isEmpty();
		}
	}

	@Test
	void openWaterNeedsItsKindObject() throws IOException {
		ObjectNode city = town("0.5.0");
		ObjectNode sea = ((ObjectNode) city.get("CityObjects")).putObject("sea").put("type", "WaterBody");
		sea.set("geometry", city.at("/CityObjects/demo-house/geometry").deepCopy());
		ObjectNode attributes = sea.putObject("attributes").put("kind", "open_water").put("name", "sea");
		ObjectNode judged = attributes.putObject("assessment");
		for (String facet : List.of("object", "position", "shape")) {
			judged.set(facet, assessment(city, "demo-house").get(facet).deepCopy());
		}
		attributes.putObject("open_water").put("class", "sea");
		assertThat(codes(city, "--only", "tessera,vocabulary")).isEmpty();
		attributes.putObject("open_water").put("class", "ocean");
		assertThat(codes(city, "--only", "tessera")).contains("schema-cityjson");
		attributes.remove("open_water");
		assertThat(codes(city, "--only", "tessera")).containsExactly("schema-cityjson");
	}

	/**
	 * A facet of one kind on another: the schema refuses it from 0.5.0.
	 */
	@ParameterizedTest
	@CsvSource({ "demo-house, cornice", "demo-house-walls, screens", "demo-house-walls, diameter" })
	void aFacetStaysOnItsKind(String id, String facet) throws IOException {
		ObjectNode city = town("0.5.0");
		assessment(city, id).set(facet, MAPPER.readTree(JUDGED));
		assertThat(codes(city, "--only", "tessera")).contains("schema-cityjson");
	}

	@ParameterizedTest
	@CsvSource({ "temple_screen", "stoa_step", "stoa_post", "caryatid" })
	void theNewPlanKindsAreKindsOf050Only(String kind) throws IOException {
		assertThat(planKind("0.5.0", kind)).as("the word itself is allowed")
			.doesNotContain("kind: does not have a value");
		assertThat(planKind("0.5.0", kind + "_x")).contains("kind: does not have a value");
		assertThat(planKind("0.4.0", kind)).contains("kind: does not have a value");
	}

	/**
	 * A field and the facet that judges it: a main file reports the fault once, from the
	 * schema, and a publication copy validated alone reports it too, from the pairs its
	 * extension lists.
	 */
	@ParameterizedTest
	@CsvSource({ "demo-house-r01, , use, facet-missing", "demo-house-r01, use, , field-missing",
			"demo-house-walls, , material, facet-missing", "demo-house-walls, , spolia, facet-missing" })
	void aCopyValidatedAloneIsCheckedForThePairs(String id, String facet, String field, String code)
			throws IOException {
		ObjectNode city = town("0.5.0");
		assertThat(copyCodes(city)).as("the copy of the town as it is").isEmpty();
		if (facet != null) {
			assessment(city, id).set(facet, MAPPER.readTree(JUDGED));
		}
		if (field != null) {
			attributes(city, id).set(field, "spolia".equals(field) ? MAPPER.readTree("true")
					: MAPPER.readTree("use".equals(field) ? "\"storeroom\"" : "\"limestone\""));
		}
		assertThat(copyCodes(city)).containsExactly(code);
		assertThat(codes(city, "--only", "tessera,vocabulary")).contains("schema-cityjson").doesNotContain(code);
		assertThat(codes(city, "--only", "vocabulary")).as("no schema runs").containsExactly(code);
	}

	@Test
	void theProfileWarnsOfAPartSurerThanItsBuilding() throws IOException {
		for (String version : List.of("0.4.0", "0.5.0")) {
			ObjectNode city = town(version);
			((ObjectNode) assessment(city, "demo-house-r01").get("object")).put("p", 0.75).put("tier", "probable");
			assertThat(codes(city, "--only", "tessera")).doesNotContain("part-certainty");
			JsonNode report = report(city, "--only", "tessera", "--profile", "tessera-quality");
			assertThat(report.get("valid").asBoolean()).as("a warning").isTrue();
			assertThat(report.at("/validators/0/findings").valueStream().map((found) -> found.get("code").asString()))
				.contains("part-certainty");
		}
	}

	private String planKind(String version, String kind) throws IOException {
		Path city = this.directory.resolve("town.city.json");
		Files.writeString(city, town(version).toString());
		ObjectNode geo = (ObjectNode) MAPPER.readTree(resource("demo.geojson").replace("0.4.0", version));
		((ObjectNode) geo.at("/features/0/properties")).put("kind", kind);
		Path file = Files.writeString(this.directory.resolve("town.geojson"), geo.toString());
		JsonNode report = MAPPER.readTree(run(city.toString(), "-g", file.toString(), "--only", "tessera", "-r"));
		StringBuilder out = new StringBuilder();
		for (JsonNode found : report.at("/validators/0/findings")) {
			if ("schema-geojson".equals(found.get("code").asString())) {
				out.append(found).append('\n');
			}
		}
		return out.toString();
	}

	private List<String> copyCodes(ObjectNode city) throws IOException {
		Set<String> own = new LinkedHashSet<>();
		MAPPER.readTree(jar("format.json")).get("cityjson_own").forEach((name) -> own.add(name.asString()));
		Map<String, JsonNode> declared = new LinkedHashMap<>();
		city.get("extensions").properties().forEach((entry) -> declared.put(entry.getKey(), entry.getValue()));
		return codes(FormatRules.plusCopy(city, own, declared), "--only", "cjval,vocabulary");
	}

	private List<String> codes(JsonNode city, String... options) throws IOException {
		List<String> codes = new ArrayList<>();
		for (JsonNode validator : report(city, options).get("validators")) {
			validator.get("findings").forEach((found) -> codes.add(found.get("code").asString()));
		}
		return codes;
	}

	private JsonNode report(JsonNode city, String... options) throws IOException {
		Path file = Files.writeString(this.directory.resolve("town.city.json"), city.toString());
		List<String> args = new ArrayList<>(List.of(options));
		args.add(0, file.toString());
		args.add("-r");
		return MAPPER.readTree(run(args.toArray(String[]::new)));
	}

	private static ObjectNode attributes(ObjectNode city, String id) {
		return (ObjectNode) city.at(JsonPointer.compile("/CityObjects/" + id + "/attributes"));
	}

	private static ObjectNode assessment(ObjectNode city, String id) {
		return (ObjectNode) attributes(city, id).get("assessment");
	}

	private static ObjectNode town(String version) throws IOException {
		return (ObjectNode) MAPPER.readTree(resource("demo.city.json").replace("0.4.0", version));
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = Format050Test.class.getClassLoader().getResourceAsStream("f040-published/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String jar(String name) throws IOException {
		try (InputStream in = TesseraSchema.class.getResourceAsStream("0.5.0/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = new ValidateCommand().run(args, new PrintStream(out), new PrintStream(err));
		assertThat(code).as(err.toString(StandardCharsets.UTF_8)).isLessThan(2);
		return out.toString(StandardCharsets.UTF_8);
	}

}
