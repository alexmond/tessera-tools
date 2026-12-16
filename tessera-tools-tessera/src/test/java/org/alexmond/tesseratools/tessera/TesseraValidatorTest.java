package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.temporal.TemporalSchema;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The core's own red controls for format 0.3.0 ({@code tests/test_format_validator.py} at
 * core commit 6d85155e), on the core's synthetic files under {@code format030/} (synced
 * at core commit 53781b7e).
 */
class TesseraValidatorTest {

	private static final TesseraValidator VALIDATOR = new TesseraValidator();

	private static final Set<String> OWN = Set.of("measuredHeight", "roofType");

	@Test
	void thePairsPass() {
		JsonNode geo = pair("twins");
		for (String name : List.of("seed", "kinds", "exedra", "doorground")) {
			FormatReport report = VALIDATOR.validate(pair(name), geo);
			assertThat(report.geojson()).as(name).isEmpty();
			assertThat(report.cityjson()).as(name).isEmpty();
			assertThat(report.twins()).as(name).isEmpty();
			assertThat(report.stamp()).as(name).isEmpty();
		}
	}

	/**
	 * The seed pair passes every check but two published rules: it cites S0 with no
	 * register (the core's builds write none yet) and its TINRelief states no ground.
	 */
	@Test
	void theSeedPairPassesCjvalOnItsPlusCopy() {
		FormatReport report = VALIDATOR.validate(pair("seed"), pair("twins"));
		FormatReport checks = new FormatReport(report.geojson(), report.cityjson(), report.twins(), report.stamp(),
				report.copy(), report.cjval(), report.tree());
		assertThat(checks.ok()).isTrue();
		assertThat(report.rules()).extracting(RuleFinding::rule)
			.containsOnly("sources-resolve", "terrain-ground-evidence");
	}

	@Test
	void theCityJsonPairsPassCjvalOnTheirPlusCopy() {
		for (String name : List.of("seed", "kinds", "exedra", "doorground")) {
			assertThat(VALIDATOR.validate(pair(name), null).cjval()).as(name).isEmpty();
		}
	}

	@Test
	void redControlATwinWithADanglingLinkFails() {
		ObjectNode geo = pair("twins");
		feature(geo, "corridor").put("corridor_of", "nowhere");
		FormatReport report = VALIDATOR.validate(pair("seed"), geo);
		assertThat(report.ok()).isFalse();
		assertThat(report.twins().toString()).contains("names no feature");
		assertThat(report.geojson()).isEmpty();
	}

	@Test
	void redControlATwinOfTheWrongKindFails() {
		ObjectNode geo = pair("twins");
		ObjectNode corridor = feature(geo, "corridor");
		String building = feature(geo, "building").path("id").asText();
		corridor.put("corridor_of", building);
		assertThat(VALIDATOR.validate(pair("seed"), geo).twins().toString()).contains("copies only");
	}

	@Test
	void redControlAWrongStampFails() {
		ObjectNode city = pair("seed");
		((ObjectNode) city.path("metadata").path("tessera_format")).put("version", "0.2.0");
		List<String> stamp = VALIDATOR.validate(city, pair("twins")).stamp();
		assertThat(stamp).hasSize(1);
		assertThat(stamp.get(0)).contains("0.2.0");
	}

	@Test
	void redControlTheRetiredRootStampFails() {
		ObjectNode city = pair("seed");
		JsonNode stamp = city.path("metadata").path("tessera_format");
		((ObjectNode) city.path("metadata")).remove("tessera_format");
		city.set("+tessera_format", stamp);
		assertThat(VALIDATOR.validate(city, pair("twins")).stamp().get(0)).contains("retired form");
	}

	/**
	 * c01, c02: cjval cannot say K4, the plain form fails the JSON Schema.
	 */
	@Test
	void k4TwoKindObjectsFailTheMainSchema() {
		for (String name : List.of("c01-two-kind-objects", "c02-kind-object-not-matching")) {
			ObjectNode plain = plain(json("format030/" + name + ".city.json"));
			assertThat(VALIDATOR.validate(plain, null).cityjson()).as(name).isNotEmpty();
		}
	}

	@Test
	void aPlusCopyEqualsItsMainFile() {
		ObjectNode main = seedWithRegister();
		ObjectNode copy = FormatRules.plusCopy(main, OWN, Map.of());
		assertThat(copy.get("+sources")).isEqualTo(main.get("+sources"));
		assertThat(copy.has("sources")).isFalse();
		assertThat(FormatRules.copyProblems(main, copy, List.of("+sources"), OWN)).isEmpty();
	}

	static Stream<Arguments> copyChanges() {
		return Stream.of(
				Arguments.of((Consumer<ObjectNode>) (c) -> house(c).putObject("+temple").put("columns", 6),
						"+temple: not in the main file"),
				Arguments.of((Consumer<ObjectNode>) (c) -> house(c).put("+name", "Other"), "+name: differs"),
				Arguments.of((Consumer<ObjectNode>) (c) -> house(c).remove("+name"), "+name: missing"),
				Arguments.of((Consumer<ObjectNode>) (c) -> house(c).put("kind", "building"),
						"attributes without '+': kind"),
				Arguments.of((Consumer<ObjectNode>) (c) -> ((ObjectNode) c.path("CityObjects")).remove("terrain"),
						"in the main file only"),
				Arguments.of((Consumer<ObjectNode>) (c) -> c.putObject("+sources"),
						"+sources: the copy's root member differs"),
				Arguments.of((Consumer<ObjectNode>) (c) -> c.remove("+sources"),
						"+sources: the copy's root member differs"));
	}

	@ParameterizedTest
	@MethodSource("copyChanges")
	void redControlACopyThatSaysMoreOrOtherFails(Consumer<ObjectNode> change, String want) {
		ObjectNode main = seedWithRegister();
		ObjectNode copy = FormatRules.plusCopy(main, OWN, Map.of());
		change.accept(copy);
		assertThat(FormatRules.copyProblems(main, copy, List.of("+sources"), OWN).toString()).contains(want);
	}

	@Test
	void aPublicationCopyPassesAndOneNamingNoExtensionFails() {
		ObjectNode main = pair("seed");
		ObjectNode copy = FormatRules.plusCopy(main, OWN, Map.of("tessera", ref("tessera")));
		FormatReport report = VALIDATOR.validateCopy(copy, main);
		assertThat(report.copy()).isEmpty();
		assertThat(report.cjval()).isEmpty();
		// The seed has no register and its terrain states no ground: the copy breaks the
		// same rules as its main file, on the same objects.
		assertThat(report.rules()).isNotEmpty();
		assertThat(pairs(report.rules())).isEqualTo(pairs(VALIDATOR.validate(main, null).rules()));
		copy.putObject("extensions");
		assertThat(VALIDATOR.validateCopy(copy, main).cjval().get(0)).contains("names none of the extensions");
	}

	@Test
	void theTemporalExtensionIsUsedOnlyWithAVersionLink() {
		Map<String, Set<String>> fields = new LinkedHashMap<>();
		fields.put("tessera", Set.of("name"));
		fields.put("tessera_temporal", Set.of("version_of", "valid_from", "valid_to"));
		ObjectNode city = pair("seed");
		assertThat(FormatRules.extensionsUsed(city, fields)).containsExactly("tessera");
		((ObjectNode) city.path("CityObjects").path("demo-house").path("attributes")).put("version_of", "demo-house");
		assertThat(FormatRules.extensionsUsed(city, fields)).containsExactly("tessera", "tessera_temporal");
	}

	@Test
	void cjvalOnThePlusCopyRefusesAnUnknownAttribute() {
		ObjectNode main = pair("seed");
		((ObjectNode) main.path("CityObjects").path("demo-house").path("attributes")).put("not_an_attribute", 1);
		assertThat(VALIDATOR.validate(main, null).cjval()).isNotEmpty();
	}

	/**
	 * The core's cjval matrix: each file, the extensions given with -e, and the verdict
	 * Rust cjval 0.10.0 gave. The Java port must give the same verdict.
	 */
	@Test
	void theCjvalMatrixVerdictsMatchRustCjval() {
		Map<String, String> extensions = Map.of("tessera", new TesseraSchema().extension(), "tessera_temporal",
				new TemporalSchema().extension());
		List<String> differ = new ArrayList<>();
		JsonNode rows = json("format030/matrix.json").path("rows");
		for (JsonNode row : rows) {
			List<String> texts = new ArrayList<>();
			row.path("extensions").forEach((name) -> texts.add(extensions.get(name.asText())));
			String file = row.path("file").asText();
			boolean valid = CjChecks.file(file, texts).check(text("format030/" + file)).isValid();
			if (valid != row.path("valid").asBoolean()) {
				differ.add(file + " rust=" + row.path("valid").asBoolean() + " java=" + valid);
			}
		}
		assertThat(rows.size()).isEqualTo(64);
		assertThat(differ).isEmpty();
	}

	/**
	 * F1, F2 and F5 parity: for each synthetic file, the objects the schema check (or the
	 * plan-twin rule) names are the objects the core's check names
	 * ({@code expected-objects.json}, written by {@code parity/expected_objects.py} at
	 * the pinned core commit), and with as many messages for each object
	 * ({@code expected-counts.json}).
	 */
	@Test
	void aFailedAnyOfIsOneMessage() {
		ObjectNode doc = plain(json("format030/i34-dating-open-end-without-basis.city.json"));
		List<String> messages = VALIDATOR.validate(doc, null).cityjson().get("temple1");
		assertThat(messages).hasSize(1);
		assertThat(messages.get(0)).startsWith("dating: not valid under any of the given schemas (")
			.contains("'latest'")
			.contains("'basis'");
	}

	@Test
	void severalExtraNamesOnOneObjectAreOneMessage() {
		ObjectNode doc = json("format030/city-broken/extra-several.city.json");
		List<String> messages = VALIDATOR.validate(doc, null).cityjson().get("demo-house");
		assertThat(messages).containsExactly(
				"attributes: additional properties are not allowed ('extra_one', 'extra_two', 'extra_three' were unexpected)");
	}

	@Test
	void theSchemaNamesTheSameObjectsAsTheCore() {
		List<String> differ = new ArrayList<>();
		List<String> countDiffer = new ArrayList<>();
		JsonNode counts = json("format030/expected-counts.json");
		JsonNode expected = json("format030/expected-objects.json");
		for (Map.Entry<String, JsonNode> entry : expected.properties()) {
			boolean twinRule = entry.getKey().startsWith("twins:");
			String file = twinRule ? entry.getKey().substring("twins:".length()) : entry.getKey();
			ObjectNode doc;
			if (file.startsWith("pairs/")) {
				doc = (ObjectNode) json("format030/" + file).path("doc");
			}
			else if (file.startsWith("geo-broken/") || file.startsWith("city-broken/")) {
				doc = json("format030/" + file);
			}
			else {
				doc = plain(json("format030/" + file));
			}
			boolean geo = "FeatureCollection".equals(doc.path("type").asText());
			FormatReport report = geo ? VALIDATOR.validate(pair("seed"), doc) : VALIDATOR.validate(doc, null);
			Map<String, List<String>> found = twinRule ? report.twins() : geo ? report.geojson() : report.cityjson();
			Set<String> got = new java.util.TreeSet<>(found.keySet());
			Set<String> want = new java.util.TreeSet<>();
			entry.getValue().forEach((id) -> want.add(id.asText()));
			if (!got.equals(want)) {
				differ.add(file + " core=" + want + " java=" + got);
			}
			JsonNode core = counts.path(entry.getKey());
			found.forEach((id, messages) -> {
				if (messages.size() != core.path(id).asInt()) {
					countDiffer.add(entry.getKey() + " " + id + " core=" + core.path(id).asInt() + " java="
							+ messages.size() + " " + messages);
				}
			});
		}
		assertThat(expected.size()).isEqualTo(119);
		assertThat(differ).isEmpty();
		// Ship counts messages per object, so the counts match the core's
		// (expected-counts.json) on every object: a failed anyOf or oneOf is one message.
		assertThat(countDiffer).isEmpty();
	}

	/**
	 * A main file's register is {@code +sources}; a plain root {@code sources} is
	 * refused, and the finding is keyed {@code (root)}, as the core keys it.
	 */
	@Test
	void aPlainRootSourcesIsRefusedAtTheRoot() {
		ObjectNode main = pair("seed");
		main.putObject("sources").putObject("S0").put("cite", "DEMO register");
		Map<String, List<String>> found = VALIDATOR.validate(main, null).cityjson();
		assertThat(found).containsOnlyKeys("(root)");
		assertThat(found.get("(root)")).singleElement().asString().contains("sources");
		assertThat(VALIDATOR.validate(seedWithRegister(), null).cityjson()).isEmpty();
	}

	private static ObjectNode seedWithRegister() {
		ObjectNode main = pair("seed");
		main.putObject("+sources").putObject("S0").put("cite", "DEMO register");
		return main;
	}

	private static ObjectNode house(ObjectNode copy) {
		return (ObjectNode) copy.path("CityObjects").path("demo-house").path("attributes");
	}

	private static ObjectNode feature(JsonNode geo, String kind) {
		for (JsonNode feature : geo.path("features")) {
			if (kind.equals(feature.path("properties").path("kind").asText())) {
				return (ObjectNode) feature.path("properties");
			}
		}
		throw new IllegalStateException("No feature of kind " + kind);
	}

	private static JsonNode ref(String name) {
		ObjectNode ref = Jsons.mapper().createObjectNode();
		ref.put("url", "x");
		ref.put("version", "0.3.0");
		return ref;
	}

	/**
	 * The plain form of a {@code +} file: no {@code +} on attributes; root members (the
	 * register {@code +sources}) and {@code extensions} as they are.
	 */
	static ObjectNode plain(ObjectNode plus) {
		ObjectNode out = Jsons.mapper().createObjectNode();
		plus.properties().forEach((member) -> out.set(member.getKey(), member.getValue()));
		for (JsonNode object : out.path("CityObjects")) {
			JsonNode attributes = object.get("attributes");
			if (attributes != null && attributes.isObject()) {
				ObjectNode bare = Jsons.mapper().createObjectNode();
				attributes.properties()
					.forEach((a) -> bare.set(a.getKey().startsWith("+") ? a.getKey().substring(1) : a.getKey(),
							a.getValue()));
				((ObjectNode) object).set("attributes", bare);
			}
		}
		return out;
	}

	private static Set<String> pairs(List<RuleFinding> found) {
		Set<String> out = new java.util.TreeSet<>();
		found.forEach((f) -> out.add(f.rule() + " " + f.id()));
		return out;
	}

	static ObjectNode pair(String name) {
		return (ObjectNode) json("format030/pairs/" + name + ".030.json").path("doc");
	}

	static ObjectNode json(String path) {
		return (ObjectNode) Jsons.mapper().readTree(text(path));
	}

	static String text(String path) {
		try (InputStream in = TesseraValidatorTest.class.getResourceAsStream("/" + path)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + path);
			}
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
