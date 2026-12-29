package org.alexmond.tesseratools.tessera.vocabulary;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The open-list rules on the hand-made format 0.4.0 cases, with the proposed
 * {@code tesseraVocabulary} member added to the case extensions.
 */
class VocabularyChecksTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Test
	void aHeightFacetNeedsTheBase() throws IOException {
		List<Finding> findings = run("b1-two-ext.city.json", evidence(), theatre()).getFindings();
		assertThat(findings).extracting(Finding::getCode, Finding::getPath)
			.containsExactly(tuple(VocabularyChecks.FACET, "b1"));
		assertThat(findings.get(0).getMessage()).startsWith("Facet 'height'");
	}

	@Test
	void aDeclaredKindAndFacetsPass() throws IOException {
		CheckResult result = run("b1-two-ext.city.json", evidence(), base(), theatre());
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).isEmpty();
	}

	@Test
	void aKindNoExtensionDeclaresIsAFinding() throws IOException {
		CheckResult result = run("b3-kinds.city.json", evidence(), base(), theatre());
		assertThat(result.getFindings()).extracting(Finding::getCode, Finding::getPath)
			.containsExactlyInAnyOrder(tuple(VocabularyChecks.KIND, "b_temple"),
					tuple(VocabularyChecks.KIND, "b_stoa"));
		assertThat(result.getFindings().get(0).getMessage()).contains("declared: odeion, theatre");
	}

	@Test
	void aFacetNoExtensionDeclaresIsAFinding() throws IOException {
		CheckResult evidenceOnly = run("c1-roof-facet.city.json", evidence());
		assertThat(evidenceOnly.getFindings()).extracting(Finding::getMessage)
			.anySatisfy((message) -> assertThat(message).startsWith("Facet 'roof'"))
			.anySatisfy((message) -> assertThat(message).startsWith("Facet 'height'"));
		CheckResult withBase = run("c1-roof-facet.city.json", evidence(), base());
		assertThat(withBase.getFindings()).as("the base declares height and roof").isEmpty();
	}

	@Test
	void aKindObjectOnlyOnItsOwnKind() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).put("+kind", "odeion");
		assertThat(run(city, evidence(), base(), theatre()).getFindings()).as("odeion owns +theatre too").isEmpty();
		((ObjectNode) city.at("/CityObjects/b1/attributes")).put("+kind", "building");
		List<Finding> findings = run(city, evidence(), base(), theatre()).getFindings();
		assertThat(findings).extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.KIND, VocabularyChecks.OWN_KIND);
		assertThat(findings.get(1).getMessage()).contains("+theatre").contains("'building'");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).remove("+kind");
		assertThat(run(city, evidence(), base(), theatre()).getFindings()).extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.OWN_KIND);
	}

	@Test
	void atMostOneKindObject() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).putObject("+temple").put("columns", 6);
		ObjectNode temples = MAPPER.createObjectNode().put("type", "CityJSONExtension").put("name", "tessera-temples");
		temples.putObject(ExtensionVocabulary.MEMBER)
			.putObject("kinds")
			.putObject("temple")
			.put("kindObject", "+temple");
		List<Finding> findings = run(city, evidence(), base(), theatre(), temples.toString()).getFindings();
		assertThat(findings).extracting(Finding::getCode)
			.containsExactlyInAnyOrder(VocabularyChecks.SEVERAL, VocabularyChecks.OWN_KIND);
	}

	@Test
	void aPlanTwinCarriesOneKindObjectOfAKindItCopies() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		ObjectNode attributes = (ObjectNode) city.at("/CityObjects/b1/attributes");
		attributes.remove("+theatre");
		attributes.put("+kind", "corridor").put("+corridor_of", "s1");
		attributes.putObject("+street").put("width_m", 6);
		String streets = streets();
		assertThat(run(city, evidence(), base(), theatre(), streets).getFindings()).as("a corridor with +street")
			.isEmpty();
		attributes.remove("+street");
		assertThat(run(city, evidence(), base(), theatre(), streets).getFindings()).as("no kind object").isEmpty();
		attributes.putObject("+square").put("paved", true);
		attributes.putObject("+street").put("width_m", 6);
		List<Finding> two = run(city, evidence(), base(), theatre(), streets).getFindings();
		assertThat(two).extracting(Finding::getCode).containsExactly(VocabularyChecks.SEVERAL);
		attributes.remove("+square");
		attributes.remove("+street");
		attributes.putObject("+theatre").put("rows", 3);
		List<Finding> foreign = run(city, evidence(), base(), theatre(), streets).getFindings();
		assertThat(foreign).extracting(Finding::getCode).containsExactly(VocabularyChecks.OWN_KIND);
		assertThat(foreign.get(0).getMessage()).contains("+theatre").contains("plan twin of street, square");
	}

	@Test
	void aMalformedTwinOfIsAFinding() {
		ObjectNode bad = MAPPER.createObjectNode().put("type", "CityJSONExtension").put("name", "tessera-bad");
		ObjectNode kinds = bad.putObject(ExtensionVocabulary.MEMBER).putObject("kinds");
		kinds.putObject("corridor").putObject("twinOf").put("field", "corridor_of");
		kinds.putObject("outline")
			.put("kindObject", "+outline")
			.putObject("twinOf")
			.put("field", "outline_of")
			.putArray("kinds")
			.add("building");
		ExtensionVocabulary vocabulary = ExtensionVocabulary.read(bad);
		assertThat(vocabulary.twins()).isEmpty();
		assertThat(vocabulary.problems()).hasSize(2)
			.anySatisfy((problem) -> assertThat(problem).contains("corridor.twinOf is not"))
			.anySatisfy((problem) -> assertThat(problem).contains("outline has both twinOf and kindObject"));
	}

	/**
	 * An extension declaring two kinds with kind objects and a plan twin of both, as the
	 * format 0.4.0 base does.
	 */
	private static String streets() {
		ObjectNode extension = MAPPER.createObjectNode()
			.put("type", "CityJSONExtension")
			.put("name", "tessera-streets");
		ObjectNode kinds = extension.putObject(ExtensionVocabulary.MEMBER).putObject("kinds");
		kinds.putObject("street").put("kindObject", "+street");
		kinds.putObject("square").put("kindObject", "+square");
		kinds.putObject("corridor")
			.putObject("twinOf")
			.put("field", "corridor_of")
			.putArray("kinds")
			.add("street")
			.add("square");
		return extension.toString();
	}

	@Test
	void aRoomUseNeedsItsJudgement() throws IOException {
		assertThat(run(room("room", true, true), rooms()).getFindings()).as("a use with its judgement").isEmpty();
		assertThat(run(room("room", false, false), rooms()).getFindings()).as("a room that says no use").isEmpty();
		List<Finding> findings = run(room("room", true, false), rooms()).getFindings();
		assertThat(findings).extracting(Finding::getCode, Finding::getPath)
			.containsExactly(tuple(VocabularyChecks.FACET_MISSING, "r1"));
		assertThat(findings.get(0).getMessage()).contains("Object 'r1'").contains("+use").contains("+assessment.use");
		ObjectNode bare = room("room", true, false);
		((ObjectNode) bare.at("/CityObjects/r1/attributes")).remove("+assessment");
		assertThat(run(bare, rooms()).getFindings()).as("no +assessment at all")
			.extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.FACET_MISSING);
	}

	@Test
	void aJudgementOfUseNeedsTheUse() throws IOException {
		List<Finding> findings = run(room("room", false, true), rooms()).getFindings();
		assertThat(findings).extracting(Finding::getCode, Finding::getPath)
			.containsExactly(tuple(VocabularyChecks.FIELD_MISSING, "r1"));
		assertThat(findings.get(0).getMessage()).contains("Object 'r1'").contains("has no +use");
	}

	@Test
	void onlyARoomHasAUse() throws IOException {
		assertThat(run(room("passage", false, false), rooms()).getFindings()).as("a passage with no use").isEmpty();
		for (boolean[] parts : new boolean[][] { { true, true }, { true, false }, { false, true } }) {
			List<Finding> findings = run(room("passage", parts[0], parts[1]), rooms()).getFindings();
			assertThat(findings).extracting(Finding::getCode, Finding::getPath)
				.containsExactly(tuple(VocabularyChecks.PAIR_KIND, "r1"));
			assertThat(findings.get(0).getMessage()).contains("Object 'r1'").contains("'passage'");
		}
		ObjectNode noKind = room("room", true, true);
		((ObjectNode) noKind.at("/CityObjects/r1/attributes")).remove("+kind");
		assertThat(run(noKind, rooms()).getFindings()).extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.PAIR_KIND);
	}

	@Test
	void theRoomUseRulesReadPlainNamesOnAModel() {
		ObjectNode city = MAPPER.createObjectNode();
		ObjectNode attributes = city.putObject("CityObjects").putObject("r1").putObject("attributes");
		attributes.put("kind", "room").put("use", "storeroom");
		VocabularyChecks rules = VocabularyChecks.of(List.of(rooms()));
		assertThat(rules.readingPlainNames().cityJson().check(city.toString()).getFindings())
			.extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.FACET_MISSING);
		assertThat(rules.cityJson().check(city.toString()).getFindings()).as("a foreign file's own use").isEmpty();
	}

	@Test
	void withoutTheUseFieldTheRoomUseRulesDoNotRun() throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(rooms());
		extension.remove("extraAttributes");
		CheckResult result = run(room("room", true, false), extension.toString());
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).isEmpty();
	}

	/**
	 * Each pair the published 0.5.0 extension lists, on a kind that takes it: valid with
	 * both halves, and one finding for each fault.
	 */
	@ParameterizedTest
	@CsvSource({ "room, use, use", "pillar, diameter, diameter_m", "walls, material, material",
			"walls, spolia, spolia" })
	void eachPairOf050IsRead(String kind, String facet, String field) throws IOException {
		assertThat(pair(kind, facet, field)).as("with both halves").isEmpty();
		assertThat(pair(kind, null, null)).as("with neither").isEmpty();
		boolean fieldNeedsFacet = !"diameter".equals(facet);
		boolean facetNeedsField = "diameter".equals(facet) || "use".equals(facet);
		assertThat(pair(kind, null, field)).as("the field alone")
			.isEqualTo(fieldNeedsFacet ? List.of(VocabularyChecks.FACET_MISSING) : List.of());
		assertThat(pair(kind, facet, null)).as("the facet alone")
			.isEqualTo(facetNeedsField ? List.of(VocabularyChecks.FIELD_MISSING) : List.of());
	}

	@ParameterizedTest
	@CsvSource({ "material, evidence, 1", "material, basis, 1", "material, sources, 0", "spolia, basis, 1",
			"spolia, evidence, 0", "use, basis, 0" })
	void aFacetHoldsWhatItsPairSays(String name, String without, int found) throws IOException {
		ObjectNode city = pairCity("use".equals(name) ? "room" : "walls", name, name);
		((ObjectNode) city.at("/CityObjects/o1/attributes/+assessment/" + name)).remove(without);
		List<Finding> findings = run(city, bundled050()).getFindings();
		assertThat(findings).as("cjval reports a use without its basis: the extension file requires it").hasSize(found);
		if (found > 0) {
			assertThat(findings.get(0).getCode()).isEqualTo(VocabularyChecks.FACET_INCOMPLETE);
			assertThat(findings.get(0).getPath()).isEqualTo("o1");
			assertThat(findings.get(0).getMessage()).contains("has no " + without);
		}
	}

	@Test
	void aPairStaysOnItsKinds() throws IOException {
		assertThat(pair("walls", "use", "use")).containsExactly(VocabularyChecks.PAIR_KIND);
		assertThat(pair("walls", null, "use")).containsExactly(VocabularyChecks.PAIR_KIND);
		assertThat(pair("walls", "diameter", "diameter_m")).as("the facet is a pillar's")
			.containsExactly(VocabularyChecks.PAIR_KIND);
		assertThat(pair("walls", null, "diameter_m")).as("other kinds have a diameter_m too").isEmpty();
	}

	@Test
	void thePairsComeFromTheExtensionOnly() throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(bundled050());
		ArrayNode rows = (ArrayNode) extension.at("/tesseraVocabulary/facetFields");
		rows.removeAll();
		assertThat(run(pairCity("walls", null, "material"), extension.toString()).getFindings()).isEmpty();
		assertThat(run(pairCity("room", null, "use"), extension.toString()).getFindings())
			.as("an empty list is a list: no pair of our own")
			.isEmpty();
		rows.addObject()
			.put("facet", "height")
			.put("field", "tall_m")
			.put("facetNeedsField", false)
			.put("fieldNeedsFacet", true)
			.put("fieldOnKindsOnly", false);
		assertThat(run(pairCity("walls", null, null), extension.toString()).getFindings()).singleElement()
			.satisfies((found) -> assertThat(found.getCode()).isEqualTo(VocabularyChecks.DECLARATION));
		((ObjectNode) rows.get(0)).putArray("facetHolds");
		((ObjectNode) rows.get(0)).putArray("kinds").add("*");
		assertThat(run(pairCity("walls", null, "tall_m"), extension.toString()).getFindings()).singleElement()
			.satisfies((found) -> assertThat(found.getCode()).isEqualTo(VocabularyChecks.FACET_MISSING));
		((ObjectNode) extension.get("tesseraVocabulary")).put("facetFields", "none");
		assertThat(run(pairCity("walls", null, null), extension.toString()).getFindings()).singleElement()
			.satisfies((found) -> assertThat(found.getMessage()).contains("facetFields is not an array"));
	}

	/**
	 * A row with {@code fieldValues} (format 0.6.0): only these values need the facet and
	 * what it holds.
	 */
	@Test
	void aPairMayCountForSomeValuesOnly() throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(bundled050());
		ObjectNode row = ((ArrayNode) extension.at("/tesseraVocabulary/facetFields")).removeAll().addObject();
		row.put("facet", "roof").put("field", "roof");
		row.put("facetNeedsField", false).put("fieldNeedsFacet", true).put("fieldOnKindsOnly", false);
		row.putArray("facetHolds").add("evidence").add("basis");
		row.putArray("kinds").add("*");
		row.putArray("fieldValues").add("none").add("dome");
		for (String word : List.of("none", "dome", "flat")) {
			boolean needed = !"flat".equals(word);
			ObjectNode alone = pairCity("walls", null, "roof");
			((ObjectNode) alone.at("/CityObjects/o1/attributes")).put("+roof", word);
			assertThat(run(alone, extension.toString()).getFindings()).extracting(Finding::getCode)
				.isEqualTo(needed ? List.of(VocabularyChecks.FACET_MISSING) : List.of());
			ObjectNode judged = pairCity("walls", "roof", "roof");
			((ObjectNode) judged.at("/CityObjects/o1/attributes")).put("+roof", word);
			assertThat(run(judged, extension.toString()).getFindings()).isEmpty();
			((ObjectNode) judged.at("/CityObjects/o1/attributes/+assessment/roof")).remove("basis");
			assertThat(run(judged, extension.toString()).getFindings()).extracting(Finding::getCode)
				.isEqualTo(needed ? List.of(VocabularyChecks.FACET_INCOMPLETE) : List.of());
		}
		assertThat(run(pairCity("walls", "roof", null), extension.toString()).getFindings()).isEmpty();
		for (String wrong : List.of("[]", "\"none\"", "[1]")) {
			row.set("fieldValues", MAPPER.readTree(wrong));
			assertThat(run(pairCity("walls", null, null), extension.toString()).getFindings()).as(wrong)
				.extracting(Finding::getCode)
				.containsExactly(VocabularyChecks.DECLARATION);
		}
	}

	@Test
	void theSchemasReportThePairsOfAPlainFile() {
		String city = pairCity("walls", null, "material").toString().replace("\"+", "\"");
		VocabularyChecks rules = VocabularyChecks.of(List.of(bundled050())).readingPlainNames();
		assertThat(rules.cityJson().check(city).getFindings()).hasSize(1);
		assertThat(rules.leavingPairsToTheSchemas().cityJson().check(city).getFindings()).isEmpty();
		assertThat(rules.leavingPairsToTheSchemas()
			.cityJson()
			.check(pairCity("walls", null, "material").toString())
			.getFindings()).as("no schema reads + names").hasSize(1);
	}

	private static String bundled050() {
		return TesseraValidator.bundled("0.5.0").extensionsNamed(MAPPER.readTree("""
				{"extensions":{"tessera":{"url":
				"https://alexmond.github.io/tessera-formats/model/extensions/tessera/0.5.0/tessera.ext.json"}}}
				""")).get("tessera");
	}

	private static List<String> pair(String kind, String facet, String field) throws IOException {
		return run(pairCity(kind, facet, field), bundled050()).getFindings().stream().map(Finding::getCode).toList();
	}

	private static ObjectNode pairCity(String kind, String facet, String field) {
		ObjectNode city = MAPPER.createObjectNode();
		ObjectNode attributes = city.putObject("CityObjects").putObject("o1").putObject("attributes");
		attributes.put("+kind", kind);
		if (field != null) {
			attributes.put("+" + field, "x");
		}
		ObjectNode assessment = attributes.putObject("+assessment");
		if (facet != null) {
			assessment.putObject(facet)
				.put("evidence", "plausible")
				.put("basis", "S1 p. 2")
				.putArray("sources")
				.add("S1");
		}
		return city;
	}

	/**
	 * One BuildingRoom in {@code +} names.
	 */
	private static ObjectNode room(String kind, boolean use, boolean judged) {
		ObjectNode city = MAPPER.createObjectNode();
		ObjectNode attributes = city.putObject("CityObjects")
			.putObject("r1")
			.put("type", "BuildingRoom")
			.putObject("attributes");
		attributes.put("+kind", kind);
		if (use) {
			attributes.put("+use", "storeroom");
		}
		ObjectNode assessment = attributes.putObject("+assessment");
		assessment.putObject("object").put("evidence", "plausible");
		if (judged) {
			assessment.putObject("use").put("evidence", "plausible");
		}
		return city;
	}

	/**
	 * An extension with the field {@code +use} and its facet, as the format 0.4.0 base
	 * has them.
	 */
	private static String rooms() {
		ObjectNode extension = MAPPER.createObjectNode().put("type", "CityJSONExtension").put("name", "tessera");
		extension.putObject("extraAttributes").putObject("BuildingRoom").putObject("+use").put("type", "string");
		ObjectNode member = extension.putObject(ExtensionVocabulary.MEMBER);
		ObjectNode kinds = member.putObject("kinds");
		kinds.putObject("room");
		kinds.putObject("passage");
		member.putArray("facets").add("object").add("use");
		return extension.toString();
	}

	@Test
	void withoutAnyDeclarationTheRulesAreNotChecked() throws IOException {
		CheckResult result = run("b3-kinds.city.json", text("f040/tessera-evidence.ext.json"),
				text("f040/tessera-theatre.ext.json"));
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).containsExactly(VocabularyChecks.KIND, VocabularyChecks.OWN_KIND,
				VocabularyChecks.SEVERAL, VocabularyChecks.FACET);
	}

	@Test
	void aMalformedDeclarationIsAFinding() throws IOException {
		ObjectNode bad = (ObjectNode) MAPPER.readTree(text("f040/tessera-theatre.ext.json"));
		bad.putObject(ExtensionVocabulary.MEMBER).put("facets", "object");
		CheckResult result = run("b1-two-ext.city.json", evidence(), bad.toString());
		assertThat(result.getFindings()).extracting(Finding::getCode).contains(VocabularyChecks.DECLARATION);
	}

	@Test
	void theDeclarationDoesNotChangeTheSchemaCheck() throws IOException {
		for (String file : List.of("b1-two-ext.city.json", "b3-kinds.city.json", "c1-roof-facet.city.json")) {
			String city = text("f040/" + file);
			CheckResult plain = CjChecks.file(file, List.of(text("f040/tessera-evidence.ext.json"),
					text("f040/tessera-theatre.ext.json"), text("f040/tessera-base-roof.ext.json")))
				.check(city);
			CheckResult declared = CjChecks.file(file, List.of(evidence(), theatre(), base())).check(city);
			assertThat(declared.getFindings()).extracting(Finding::getMessage)
				.as(file)
				.containsExactlyElementsOf(plain.getFindings().stream().map(Finding::getMessage).toList());
		}
	}

	private static CheckResult run(String file, String... extensions) throws IOException {
		return VocabularyChecks.of(List.of(extensions)).cityJson().check(text("f040/" + file));
	}

	private static CheckResult run(ObjectNode city, String... extensions) {
		return VocabularyChecks.of(List.of(extensions)).cityJson().check(city.toString());
	}

	/**
	 * The evidence case extension, declaring the facets design 2.1 gives the evidence
	 * layer.
	 */
	static String evidence() throws IOException {
		return declare("f040/tessera-evidence.ext.json", Map.of(), List.of("object", "position", "shape"));
	}

	static String theatre() throws IOException {
		return declare("f040/tessera-theatre.ext.json", Map.of("theatre", "+theatre", "odeion", "+theatre"), null);
	}

	static String base() throws IOException {
		return declare("f040/tessera-base-roof.ext.json", Map.of(), List.of("footprint", "height", "width", "excavated",
				"material", "material_origin", "spolia", "ground", "roof"));
	}

	private static String declare(String path, Map<String, String> kinds, List<String> facets) throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(text(path));
		ObjectNode member = extension.putObject(ExtensionVocabulary.MEMBER);
		if (!kinds.isEmpty()) {
			ObjectNode kindNode = member.putObject("kinds");
			kinds.keySet()
				.stream()
				.sorted()
				.forEach((word) -> kindNode.putObject(word).put("kindObject", kinds.get(word)));
		}
		if (facets != null) {
			facets.forEach(member.putArray("facets")::add);
		}
		return extension.toString();
	}

	private static ObjectNode city(String file) throws IOException {
		return (ObjectNode) MAPPER.readTree(text("f040/" + file));
	}

	static String text(String path) throws IOException {
		try (InputStream in = VocabularyChecksTest.class.getResourceAsStream("/" + path)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

}
