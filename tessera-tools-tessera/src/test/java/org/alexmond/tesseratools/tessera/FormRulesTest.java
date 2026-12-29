package org.alexmond.tesseratools.tessera;

import java.util.List;
import java.util.Map;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules of format 0.6.0 on forms, links, shapes and the ground: a town that keeps
 * them, and one change in each case.
 */
class FormRulesTest {

	private static final ModelRules RULES = new ModelRules(Map.of(), "0.6.0");

	/**
	 * A temple in two forms, a church that replaces its later form, a porch built after
	 * the church, an undated well, and a portico with one shape beside the church and one
	 * without it.
	 */
	private static ObjectNode town() {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON").putObject("CityObjects");
		thing(city, "well", "Building");
		dated(city, "temple~first", -300, -290, -200);
		dated(city, "temple~second", -200, -190, 300);
		dated(city, "church", 310, 320, null);
		link(city, "church", "replaces", "temple~second");
		dated(city, "porch", 400, 410, null);
		link(city, "porch", "built_after", "church", "well");
		shape(city, "portico~whole", List.of(), List.of("church"));
		shape(city, "portico~cut", List.of("church"), List.of());
		return city;
	}

	private static ObjectNode thing(ObjectNode city, String id, String type) {
		return ((ObjectNode) city.get("CityObjects")).putObject(id).put("type", type).putObject("attributes");
	}

	private static ObjectNode attributes(ObjectNode city, String id) {
		return (ObjectNode) city.get("CityObjects").get(id).get("attributes");
	}

	private static void dated(ObjectNode city, String id, int earliest, int latest, Integer end) {
		ObjectNode attributes = thing(city, id, "Building").put("version_of", id.replaceAll("~.*", ""));
		attributes.putObject("valid_from").put("earliest", earliest).put("latest", latest);
		if (end == null) {
			attributes.putNull("valid_to");
		}
		else {
			attributes.putObject("valid_to").put("earliest", end).put("latest", end + 10);
		}
	}

	private static void link(ObjectNode city, String id, String link, String... others) {
		ArrayNode list = attributes(city, id).putArray(link);
		List.of(others).forEach(list::add);
	}

	private static void shape(ObjectNode city, String id, List<String> with, List<String> without) {
		ObjectNode attributes = thing(city, id, "Building").put("version_of", id.replaceAll("~.*", ""));
		ObjectNode drawn = attributes.putObject("drawn_with");
		with.forEach(drawn.putArray("with")::add);
		without.forEach(drawn.putArray("without")::add);
	}

	private static List<String> found(ObjectNode city) {
		return RULES.check(city).stream().map((found) -> found.rule() + " " + found.id()).toList();
	}

	@Test
	void aTownThatKeepsTheRules() {
		assertThat(RULES.check(town())).isEmpty();
	}

	@Test
	void anOlderFormatAndACopyAreNotTested() {
		ObjectNode city = town();
		link(city, "church", "replaces", "gone");
		assertThat(found(city)).containsExactly("order-ids church");
		assertThat(new ModelRules(Map.of(), "0.5.0").check(city)).isEmpty();
		attributes(city, "well").put("+name", "well");
		assertThat(RULES.check(city)).as("a copy may hold a part of the objects").isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "church | replaces    | gone          | which is not in the file",
			"church | replaces    | church        | which is the object itself",
			"church | replaces    | temple        | which has several forms: name the one it means (temple~first, temple~second)",
			"church | replaces    | well          | which has no dates and so stands in every year",
			"church | replaces    | portico~cut   | a shape made to go with other objects: it has no years of its own",
			"porch  | built_after | room          | which is a part, the ground or a group: name a whole object",
			"porch  | built_after | terrain       | which is a part, the ground or a group: name a whole object",
			"temple~second | built_after | temple~first | another form of the same building: two forms never stand together" })
	void anIdThatCannotStandInALink(String id, String link, String other, String why) {
		ObjectNode city = town();
		thing(city, "room", "BuildingRoom");
		((ObjectNode) city.get("CityObjects").get("room")).putArray("parents").add("church");
		thing(city, "terrain", "TINRelief").putObject("assessment")
			.putObject("ground")
			.put("source_kind", "modern_surface")
			.put("evidence", "plausible")
			.put("basis", "b");
		link(city, id, link, other);
		assertThat(RULES.check(city)).singleElement().satisfies((finding) -> {
			assertThat(finding.rule()).isEqualTo("order-ids");
			assertThat(finding.id()).isEqualTo(id);
			assertThat(finding.message()).isEqualTo(link + " names " + other + ", " + why);
		});
	}

	@Test
	void aLaterFormMayReplaceAnEarlierOne() {
		ObjectNode city = town();
		link(city, "temple~second", "replaces", "temple~first");
		assertThat(RULES.check(city)).isEmpty();
	}

	@Test
	void aMemberOfAGroupIsAWholeObject() {
		ObjectNode city = town();
		thing(city, "group", "CityObjectGroup");
		((ObjectNode) city.get("CityObjects").get("church")).putArray("parents").add("group");
		assertThat(RULES.check(city)).isEmpty();
	}

	@Test
	void anIdStandsInOneOfTheTwoLists() {
		ObjectNode city = town();
		link(city, "church", "built_after", "temple~second");
		assertThat(found(city)).containsExactly("order-ids church");
	}

	@Test
	void anOrderFitsUpToTheLastYear() {
		ObjectNode city = town();
		attributes(city, "church").withObject("valid_from").put("earliest", 250).put("latest", 300);
		attributes(city, "porch").withObject("valid_from").put("earliest", 240).put("latest", 250);
		assertThat(RULES.check(city)).as("the same year").isEmpty();
		attributes(city, "church").withObject("valid_from").put("latest", 299);
		attributes(city, "porch").withObject("valid_from").put("latest", 249);
		assertThat(found(city)).containsExactly("order-dates church", "order-dates porch");
	}

	@Test
	void aYearThatIsNotWrittenIsNotCompared() {
		ObjectNode city = town();
		attributes(city, "church").withObject("valid_from").put("earliest", 1).put("latest", 2);
		assertThat(found(city)).containsExactly("order-dates church");
		attributes(city, "temple~second").putNull("valid_to");
		assertThat(RULES.check(city)).as("the end is not known").isEmpty();
		attributes(city, "temple~second").putObject("valid_to").put("latest", 310);
		assertThat(RULES.check(city)).as("only the latest end is written").isEmpty();
	}

	@Test
	void aRingOverBothLinksIsReportedOnce() {
		ObjectNode city = town();
		attributes(city, "church").withObject("valid_from").put("latest", 500);
		link(city, "church", "built_after", "porch");
		assertThat(RULES.check(city)).singleElement().satisfies((finding) -> {
			assertThat(finding.rule()).isEqualTo("order-ring");
			assertThat(finding.message()).endsWith("in a ring: church, porch");
		});
	}

	/**
	 * The order of the forms counts: a thing that replaces the second form and is built
	 * before the first.
	 */
	@Test
	void aRingThroughTheFormsOfOneBuilding() {
		ObjectNode city = town();
		for (String id : List.of("temple~first", "church")) {
			attributes(city, id).withObject("valid_from").remove("earliest");
		}
		attributes(city, "church").withObject("valid_from").put("latest", 320);
		link(city, "temple~first", "built_after", "church");
		assertThat(found(city)).containsExactly("order-ring temple~first");
	}

	@Test
	void replacesSetsTheOrderOfTheFormsBeforeTheirStarts() {
		ObjectNode city = town();
		attributes(city, "temple~second").putNull("valid_to");
		attributes(city, "temple~first").putNull("valid_to");
		link(city, "temple~first", "replaces", "temple~second");
		assertThat(RULES.check(city)).as("the start windows alone would make a ring").isEmpty();
	}

	@Test
	void theFormsOfABuildingHaveOneName() {
		ObjectNode city = town();
		attributes(city, "temple~second").put("name", "Temple R");
		assertThat(RULES.check(city)).as("a form without a name is not compared").isEmpty();
		attributes(city, "temple~first").put("name", "Temple R: first temple");
		assertThat(found(city)).containsExactly("form-names temple~second");
		attributes(city, "temple~first").put("name", "Temple R").put("version_name", "first temple");
		assertThat(RULES.check(city)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "gone        | which is not in the file",
			"well        | which has no dates and so stands in every year", "portico~whole | which is a shape itself",
			"temple      | which has several forms: name the one it means (temple~first, temple~second)" })
	void anIdThatCannotStandInDrawnWith(String other, String why) {
		ObjectNode city = town();
		attributes(city, "portico~cut").withObject("drawn_with").withArray("with").add(other);
		assertThat(RULES.check(city)).singleElement().satisfies((finding) -> {
			assertThat(finding.rule()).isEqualTo("drawn-with-ids");
			assertThat(finding.message()).isEqualTo("drawn_with.with names " + other + ", " + why);
		});
	}

	@Test
	void anIdStandsInWithOrInWithout() {
		ObjectNode city = town();
		attributes(city, "portico~cut").withObject("drawn_with").withArray("without").add("church");
		assertThat(found(city)).containsExactly("drawn-with-ids portico~cut");
	}

	@Test
	void theShapesOfOnePieceExcludeEachOther() {
		ObjectNode city = town();
		shape(city, "portico~other", List.of("church", "porch"), List.of());
		assertThat(found(city)).containsExactly("shapes-exclude portico~other");
		attributes(city, "portico~cut").withObject("drawn_with").withArray("without").add("porch");
		assertThat(RULES.check(city)).isEmpty();
	}

	@Test
	void thePlainPieceDoesNotStandBesideItsShapes() {
		ObjectNode city = town();
		thing(city, "portico", "Building");
		assertThat(found(city)).containsExactly("shape-beside-plain portico");
	}

	@Test
	void aShapeNamesAtLeastOneObject() {
		ObjectNode city = town();
		shape(city, "street~alone", List.of(), List.of());
		assertThat(found(city)).containsExactly("drawn-with-ids street~alone");
	}

	/**
	 * A town with the ground of all years, a yard raised in a known year, and the ground
	 * before that.
	 */
	private static ObjectNode ground() {
		ObjectNode city = town();
		ground(city, "terrain");
		dated(city, "terrain-yard~raised", 100, 110, null);
		ground(city, "terrain-yard~raised");
		shape(city, "terrain-yard~before", List.of(), List.of("terrain-yard~raised"));
		ground(city, "terrain-yard~before");
		return city;
	}

	private static void ground(ObjectNode city, String id) {
		ObjectNode objects = (ObjectNode) city.get("CityObjects");
		ObjectNode attributes = objects.has(id) ? attributes(city, id) : thing(city, id, "TINRelief");
		((ObjectNode) objects.get(id)).put("type", "TINRelief");
		attributes.put("kind", "terrain")
			.putObject("assessment")
			.putObject("ground")
			.put("source_kind", "modern_surface")
			.put("evidence", "plausible")
			.put("basis", "b");
	}

	@Test
	void theGroundIsOneObjectAndItsPieces() {
		ObjectNode city = ground();
		assertThat(RULES.check(city)).isEmpty();
		ground(city, "terrain-2");
		assertThat(found(city)).containsExactly("one-ground terrain-2");
		((ObjectNode) city.get("CityObjects")).remove(List.of("terrain", "terrain-2"));
		assertThat(found(city)).containsExactly("one-ground terrain-yard~raised");
	}

	@Test
	void aPieceOfTheGroundHasAnIdOfItsPlace() {
		ObjectNode city = ground();
		dated(city, "yard~raised", 100, 110, null);
		ground(city, "yard~raised");
		assertThat(found(city)).containsExactly("one-ground yard~raised");
	}

	@Test
	void aPieceOfTheGroundStandsInWithoutAtItsOwnPlaceOnly() {
		ObjectNode city = ground();
		attributes(city, "portico~cut").withObject("drawn_with").withArray("without").add("terrain-yard~raised");
		attributes(city, "portico~whole").withObject("drawn_with").withArray("with").add("terrain-yard~raised");
		assertThat(found(city)).containsExactly("drawn-with-ids portico~whole", "drawn-with-ids portico~cut");
	}

	@Test
	void theNamesOfFormsAreComparedInEveryFile() {
		ObjectNode city = town();
		attributes(city, "temple~first").put("name", "Temple R");
		attributes(city, "temple~second").put("name", "Temple S");
		ObjectNode geo = Jsons.mapper().createObjectNode().put("type", "FeatureCollection");
		ArrayNode features = geo.putArray("features");
		ObjectNode copy = Jsons.mapper().createObjectNode().put("type", "CityJSON");
		ObjectNode objects = copy.putObject("CityObjects");
		for (String id : List.of("temple~first", "temple~second")) {
			features.addObject().set("properties", attributes(city, id).deepCopy().put("id", id));
			ObjectNode plus = objects.putObject(id).put("type", "Building").putObject("attributes");
			attributes(city, id).properties().forEach((e) -> plus.set("+" + e.getKey(), e.getValue()));
		}
		for (ObjectNode file : List.of(city, geo, copy)) {
			assertThat(found(file)).containsExactly("form-names temple~second");
		}
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {
			"[{'material':'stucco','assessment':OK,'colour':{'text':'white','assessment':OK}},{'material':'paint','assessment':OK}] | 0",
			"[{'material':null,'assessment':OK}] | 0", "[{'material':null,'assessment':{'evidence':'documented'}}] | 1",
			"[{'material':null,'assessment':OK},{'material':'paint','assessment':OK}] | 1",
			"[{'material':null,'assessment':OK,'colour':{'text':'red','assessment':OK}}] | 1",
			"[{'material':'stucco','assessment':{'evidence':'hypothesis','basis':'b'}}] | 1",
			"[{'material':'stucco','assessment':OK,'colour':{'text':'red','assessment':{'evidence':'plausible'}}}] | 1" })
	void aCoatIsTestedLayerByLayer(String layers, int findings) {
		String json = layers.replace("OK", "{'evidence':'documented','basis':'b'}").replace('\'', '"');
		for (String place : List.of("material_surfaces", "material_parts")) {
			ObjectNode city = portico("MultiSolid", "column", "wall");
			ObjectNode holder = "material_parts".equals(place)
					? attributes(city, "stoa").withObject(place).withObject("column")
					: attributes(city, "stoa").withObject(place);
			holder.set("facing", Jsons.mapper().readTree(json));
			assertThat(RULES.check(city)).as(place)
				.hasSize(findings)
				.allMatch((finding) -> "material-evidence".equals(finding.rule()) && finding.message().contains(place));
			assertThat(new ModelRules(Map.of(), "0.5.0").check(city)).isEmpty();
		}
	}

	private static ObjectNode portico(String type, String... roles) {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON").putObject("CityObjects");
		ObjectNode attributes = thing(city, "stoa", "Building");
		List.of(roles).forEach(attributes.putArray("solid_roles")::add);
		attributes.putObject("material_parts").putObject("column");
		ObjectNode geometry = ((ObjectNode) city.get("CityObjects").get("stoa")).putArray("geometry").addObject();
		ArrayNode solids = geometry.put("type", type).putArray("boundaries");
		solids.addArray();
		solids.addArray();
		return city;
	}

	@Test
	void aCompositeSolidIsCountedAsItsSolidsFrom060() {
		ObjectNode city = portico("CompositeSolid", "column", "wall");
		assertThat(RULES.check(city)).isEmpty();
		assertThat(new ModelRules(Map.of(), "0.5.0").check(city)).hasSize(1);
		assertThat(RULES.check(portico("CompositeSolid", "column"))).hasSize(1);
	}

	@Test
	void eachPartHasASolidFrom060() {
		ObjectNode city = portico("MultiSolid", "wall", "wall");
		assertThat(RULES.check(city)).singleElement()
			.extracting(RuleFinding::message)
			.isEqualTo("material_parts names column, but no entry of solid_roles does");
		assertThat(new ModelRules(Map.of(), "0.5.0").check(city)).isEmpty();
	}

	@Test
	void theProfileCountsTheRoofsThatAreNotKnownInOneWarning() {
		ObjectNode city = town();
		attributes(city, "well").put("roof", "unknown_if_roofed");
		attributes(city, "church").put("roof", "roofed_form_unknown");
		attributes(city, "porch").put("roof", "roofed_form_unknown");
		assertThat(RULES.check(city)).isEmpty();
		assertThat(RULES.check(city, true)).singleElement().satisfies((finding) -> {
			assertThat(finding.rule()).isEqualTo("roof-not-known");
			assertThat(finding.message()).contains("for 2 object(s) (roofed_form_unknown)")
				.contains("for 1 object(s) (unknown_if_roofed)");
		});
		assertThat(RULES.notRun(false)).contains("roof-not-known");
		assertThat(new ModelRules(Map.of(), "0.5.0").check(city, true)).isEmpty();
		FormatReport report = new FormatReport(Map.of(), Map.of(), Map.of(), List.of(), Map.of(), List.of(), List.of(),
				RULES.check(city, true), List.of());
		assertThat(TesseraChecks.findings(report)).singleElement().matches((finding) -> finding.isWarning());
	}

}
