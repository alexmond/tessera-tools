package org.alexmond.tesseratools.tessera;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each format rule of the published 0.3.0 rules: a file that keeps it passes, and a red
 * control that breaks it gives a finding with the rule's id on the object.
 */
class ModelRulesTest {

	private static final ModelRules RULES = new ModelRules(
			Map.of("base_height_m", 3, "eave_height_m", 2, "window.sill_height_m", 3));

	/**
	 * A small city that keeps every rule: a register, a terrain that states its ground, a
	 * temple cut into the ground, a pillar, a portico with material parts.
	 */
	static ObjectNode city() {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON");
		city.putObject("+sources").putObject("S1").put("cite", "A book.");
		ObjectNode objects = city.putObject("CityObjects");
		ObjectNode terrain = attributes(objects, "terrain", "TINRelief");
		terrain.put("kind", "terrain");
		ObjectNode ground = terrain.putObject("assessment").putObject("ground");
		ground.put("source_kind", "modern_surface").put("evidence", "plausible").put("basis", "today's ground");
		ObjectNode temple = attributes(objects, "temple-1", "Building");
		temple.put("kind", "temple").put("buried_by_design", true).put("base_height_m", 1.125);
		temple.putObject("temple").put("ground", "cut").put("cut_depth_m", 0.4);
		temple.putObject("assessment").putObject("ground_setting").put("basis", "hypothesis: cut into the slope");
		ObjectNode dating = temple.putObject("dating");
		dating.put("earliest", -300).put("latest", -250).put("evidence", "documented");
		dating.putArray("sources").add("S1").addObject().put("id", "S1").put("at", "p. 3");
		temple.put("material", "tufa");
		((ObjectNode) temple.path("assessment")).putObject("material")
			.put("evidence", "documented")
			.put("basis", "S1 p. 3");
		ObjectNode pillar = attributes(objects, "pillar-1", "OtherConstruction");
		pillar.put("kind", "pillar").put("section", "round");
		ObjectNode portico = attributes(objects, "portico-1", "Building");
		portico.put("kind", "portico");
		portico.putArray("solid_roles").add("base").add("shaft");
		portico.putObject("material_parts")
			.putObject("base")
			.put("material", "tufa")
			.putObject("assessment")
			.put("evidence", "plausible")
			.put("basis", "same building");
		ArrayNode mix = portico.putArray("material_mix");
		mix.addObject()
			.put("material", "tufa")
			.put("share", 0.6)
			.putObject("assessment")
			.put("evidence", "documented")
			.put("basis", "S1");
		mix.addObject()
			.put("material", "brick")
			.put("share", 0.4)
			.putObject("assessment")
			.put("evidence", "plausible")
			.put("basis", "S1");
		ObjectNode geometry = ((ObjectNode) objects.path("portico-1")).putArray("geometry").addObject();
		geometry.put("type", "MultiSolid");
		geometry.putArray("boundaries").addArray().addArray();
		((ArrayNode) geometry.path("boundaries")).addArray();
		ObjectNode version = attributes(objects, "house~2", "Building");
		version.put("kind", "building").put("version_of", "house");
		version.putObject("valid_from").put("earliest", -200).put("latest", -150);
		version.putObject("valid_to").put("earliest", -100).put("latest", 79);
		return city;
	}

	private static ObjectNode attributes(ObjectNode objects, String id, String type) {
		ObjectNode object = objects.putObject(id);
		object.put("type", type);
		return object.putObject("attributes");
	}

	private static ObjectNode at(ObjectNode city, String id) {
		return (ObjectNode) city.path("CityObjects").path(id).path("attributes");
	}

	@Test
	void aCityThatKeepsEveryRulePasses() {
		assertThat(RULES.check(city())).isEmpty();
	}

	@Test
	void thePlusFormReadsAsTheMainFile() {
		ObjectNode city = city();
		for (String id : List.of("temple-1", "portico-1", "house~2")) {
			ObjectNode attributes = at(city, id);
			ObjectNode plus = Jsons.mapper().createObjectNode();
			attributes.properties().forEach((e) -> plus.set("+" + e.getKey(), e.getValue()));
			((ObjectNode) city.path("CityObjects").path(id)).set("attributes", plus);
		}
		assertThat(RULES.check(city)).isEmpty();
	}

	static Stream<Arguments> breaks() {
		return Stream.of(
				Arguments.of("ground-setting-basis", "temple-1",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "temple-1").path("assessment"))
							.remove("ground_setting")),
				Arguments.of("ground-setting-basis", "temple-1",
						(Consumer<ObjectNode>) (
								c) -> ((ObjectNode) at(c, "temple-1").path("assessment").path("ground_setting"))
									.put("basis", "cut into the slope (hypothesis)")),
				Arguments.of("ground-cut-buried", "temple-1",
						(Consumer<ObjectNode>) (c) -> at(c, "temple-1").remove("buried_by_design")),
				Arguments
					.of("pillar-section", "pillar-2",
							(Consumer<ObjectNode>) (c) -> attributes((ObjectNode) c.path("CityObjects"), "pillar-2",
									"OtherConstruction")
								.put("kind", "pillar")),
				Arguments.of("pillar-section", "pillar-1",
						(Consumer<ObjectNode>) (c) -> at(c, "pillar-1").put("section", "square")),
				Arguments.of("terrain-ground-evidence", "terrain",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "terrain").path("assessment").path("ground"))
							.put("evidence", "measured")),
				Arguments.of("terrain-ground-evidence", "terrain",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "terrain").path("assessment").path("ground"))
							.put("basis", "")),
				Arguments.of("height-decimals", "temple-1",
						(Consumer<ObjectNode>) (c) -> at(c, "temple-1").put("base_height_m", 1.1255)),
				Arguments.of("height-decimals", "temple-1",
						(Consumer<ObjectNode>) (c) -> at(c, "temple-1").putObject("window")
							.put("sill_height_m", 0.0001)),
				Arguments.of("material-evidence", "temple-1",
						(Consumer<ObjectNode>) (
								c) -> ((ObjectNode) at(c, "temple-1").path("assessment").path("material"))
									.put("evidence", "hypothesis")),
				Arguments.of("material-evidence", "portico-1", (Consumer<ObjectNode>) (
						c) -> ((ObjectNode) at(c, "portico-1").path("material_parts").path("base").path("assessment"))
							.remove("basis")),
				Arguments.of("material-mix-shares", "portico-1",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "portico-1").path("material_mix").get(1))
							.putNull("share")),
				Arguments.of("material-mix-shares", "portico-1",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "portico-1").path("material_mix").get(1))
							.put("share", 0.3)),
				Arguments.of("solid-roles", "portico-1",
						(Consumer<ObjectNode>) (c) -> ((ArrayNode) at(c, "portico-1").path("solid_roles")).add("roof")),
				Arguments.of("solid-roles", "portico-1",
						(Consumer<ObjectNode>) (c) -> at(c, "portico-1").remove("solid_roles")),
				Arguments.of("sources-resolve", "temple-1",
						(Consumer<ObjectNode>) (c) -> ((ArrayNode) at(c, "temple-1").path("dating").path("sources"))
							.addObject()
							.put("id", "S9")
							.put("at", "p. 1")),
				Arguments.of("sources-resolve", "temple-1", (Consumer<ObjectNode>) (c) -> c.remove("+sources")),
				Arguments.of("dating-window-order", "temple-1",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "temple-1").path("dating")).put("latest",
								-301)),
				Arguments.of("dating-window-order", "house~2",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "house~2").path("valid_to")).put("earliest",
								100)),
				Arguments.of("version-window-order", "house~2",
						(Consumer<ObjectNode>) (c) -> ((ObjectNode) at(c, "house~2").path("valid_from"))
							.put("earliest", 80)
							.put("latest", 90)),
				Arguments.of("version-of-id", "house~2",
						(Consumer<ObjectNode>) (c) -> at(c, "house~2").put("version_of", "villa")));
	}

	@ParameterizedTest(name = "{0} on {1}")
	@MethodSource("breaks")
	void redControlABreakIsAFindingOfItsRule(String rule, String id, Consumer<ObjectNode> change) {
		ObjectNode city = city();
		change.accept(city);
		assertThat(RULES.check(city)).extracting(RuleFinding::rule, RuleFinding::id)
			.contains(org.assertj.core.groups.Tuple.tuple(rule, id));
	}

	@Test
	void aPlatformsGroundSettingIsNotTested() {
		ObjectNode city = city();
		ObjectNode platform = attributes((ObjectNode) city.path("CityObjects"), "platform-1", "Building");
		platform.put("kind", "platform").putObject("platform").put("ground", "level");
		assertThat(RULES.check(city)).isEmpty();
		platform.putObject("assessment").putObject("ground_setting").put("basis", "no hypothesis");
		assertThat(RULES.check(city)).isEmpty();
	}

	@Test
	void aCutOrBedIsJudgedByItsLargerDepthOnce() {
		ObjectNode city = city();
		ObjectNode own = (ObjectNode) at(city, "temple-1").put("buried_by_design", false).path("temple");
		own.put("ground", "bed").put("cut_depth_m", 0.02).put("ground_depth_m", 0.3);
		assertThat(RULES.check(city)).extracting(RuleFinding::rule, RuleFinding::message)
			.containsExactly(org.assertj.core.groups.Tuple.tuple("ground-cut-buried",
					"a bed with temple.ground_depth_m 0.3, deeper than 0.05 m, without buried_by_design true"));
		own.put("ground", "terrace");
		assertThat(RULES.check(city)).isEmpty();
	}

	@Test
	void aGeoJsonFeatureWithoutAnIdIsNamedByItsIndex() {
		ObjectNode geo = Jsons.mapper().createObjectNode();
		geo.put("type", "FeatureCollection");
		geo.putObject("sources").putObject("S1").put("cite", "A book.");
		ArrayNode features = geo.putArray("features");
		features.addObject().putObject("properties").put("id", "f0").put("kind", "building");
		ObjectNode properties = features.addObject().putObject("properties");
		properties.put("kind", "building").putObject("dating").putArray("sources").add("S9");
		assertThat(RULES.check(geo)).extracting(RuleFinding::rule, RuleFinding::id)
			.containsExactly(org.assertj.core.groups.Tuple.tuple("sources-resolve", "feature 1"));
	}

	@Test
	void aWrongTypeIsSkippedNotThrown() {
		ObjectNode city = city();
		at(city, "temple-1").put("dating", "not a window").put("base_height_m", "1.5").put("buried_by_design", "x");
		at(city, "portico-1").put("material_mix", 3).put("solid_roles", "base");
		((ObjectNode) city.path("CityObjects").path("terrain")).put("attributes", 7);
		assertThat(RULES.check(city)).extracting(RuleFinding::rule)
			.doesNotContain("height-decimals", "dating-window-order", "material-mix-shares");
	}

	@Test
	void decimalsCountTheShortestForm() {
		ObjectNode city = city();
		at(city, "temple-1").put("base_height_m", 1.5).put("eave_height_m", 2.50);
		assertThat(RULES.check(city)).isEmpty();
		at(city, "temple-1").put("eave_height_m", 2.125);
		assertThat(RULES.check(city)).extracting(RuleFinding::message)
			.containsExactly("eave_height_m is 2.125: 3 decimals, format.json allows 2");
	}

	private static final ModelRules RULES_050 = new ModelRules(Map.of(), "0.5.0");

	private static ObjectNode dug() {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON");
		ObjectNode objects = city.putObject("CityObjects");
		attributes(objects, "terrain", "TINRelief").putObject("assessment")
			.putObject("ground")
			.put("source_kind", "modern_surface")
			.put("evidence", "plausible")
			.put("basis", "today's ground");
		attributes(objects, "house-s0", "BuildingStorey").put("kind", "storey");
		excavated(attributes(objects, "house", "Building").put("kind", "building"), "excavated", "S1 p. 3");
		excavated(attributes(objects, "sea", "WaterBody").put("kind", "open_water"), "not_excavated", "S1 p. 4");
		excavated(attributes(objects, "brook", "WaterBody").put("kind", "stream"), "not_excavated", "S1 p. 5");
		return city;
	}

	private static void excavated(ObjectNode attributes, String value, String basis) {
		attributes.put("excavated", value);
		attributes.putObject("assessment").putObject("excavated").put("basis", basis);
	}

	private static List<String> coverage(ModelRules rules, ObjectNode city) {
		return rules.check(city, true).stream().map((found) -> {
			assertThat(found.rule()).isEqualTo("excavated-coverage");
			return found.id();
		}).toList();
	}

	@Test
	void excavatedCoverageRunsOnlyWithTheProfile() {
		ObjectNode city = dug();
		assertThat(coverage(RULES, city)).as("the ground and a storey carry none, by design").isEmpty();
		at(city, "house").remove("assessment");
		assertThat(RULES.check(city)).isEmpty();
		assertThat(coverage(RULES, city)).containsExactly("house");
	}

	@Test
	void onceAnObjectSaysExcavatedEveryObjectDoes() {
		ObjectNode city = dug();
		at(city, "house").remove("excavated");
		assertThat(coverage(RULES_050, city)).containsExactly("house");
		at(city, "sea").remove("excavated");
		at(city, "brook").remove("excavated");
		assertThat(coverage(RULES_050, city)).as("no object says it").isEmpty();
	}

	@Test
	void openWaterAndAStreamMayLeaveItOutFrom050() {
		ObjectNode city = dug();
		at(city, "sea").remove("excavated");
		at(city, "brook").remove("excavated");
		assertThat(coverage(RULES_050, city)).isEmpty();
		assertThat(coverage(new ModelRules(Map.of(), "0.4.0"), city)).containsExactly("sea", "brook");
		excavated(at(city, "sea"), "not_excavated", " ");
		assertThat(coverage(RULES_050, city)).as("a value it has needs its basis").containsExactly("sea");
	}

	@Test
	void unknownIsAWordFrom050() {
		ObjectNode city = dug();
		excavated(at(city, "house"), "unknown", "S1 and S2 were searched");
		assertThat(coverage(RULES_050, city)).isEmpty();
		assertThat(coverage(new ModelRules(Map.of(), "0.4.0"), city)).containsExactly("house");
	}

	@Test
	void excavatedCoverageReadsAPlusCopyAndAGeoJsonFile() {
		ObjectNode city = Jsons.mapper().createObjectNode();
		ObjectNode objects = city.put("type", "CityJSON").putObject("CityObjects");
		attributes(objects, "house", "Building").put("+excavated", "excavated");
		assertThat(coverage(RULES_050, city)).containsExactly("house");
		ObjectNode geo = Jsons.mapper().createObjectNode().put("type", "FeatureCollection");
		geo.putArray("features").addObject().putObject("properties").put("id", "house").put("excavated", "excavated");
		assertThat(coverage(RULES_050, geo)).containsExactly("house");
	}

	private static ObjectNode town() {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON").putObject("CityObjects");
		thing(city, "house", "Building", 0.7);
		thing(city, "storey", "BuildingStorey", null, "house");
		return city;
	}

	private static void thing(ObjectNode city, String id, String type, Double p, String... parents) {
		ObjectNode objects = (ObjectNode) city.path("CityObjects");
		ObjectNode attributes = attributes(objects, id, type);
		if (p != null) {
			attributes.putObject("assessment").putObject("object").put("p", p);
		}
		if (parents.length > 0) {
			ArrayNode above = ((ObjectNode) objects.path(id)).putArray("parents");
			for (String parent : parents) {
				above.add(parent);
			}
		}
	}

	private static List<String> surer(ObjectNode city) {
		return RULES_050.check(city, true).stream().map((found) -> {
			assertThat(found.rule()).isEqualTo("part-certainty");
			return found.id() + ": " + found.message();
		}).toList();
	}

	@Test
	void aPartIsNotSurerThanItsBuildingThroughAStorey() {
		ObjectNode city = town();
		thing(city, "same", "BuildingRoom", 0.7, "storey");
		thing(city, "less", "BuildingRoom", 0.3, "storey");
		thing(city, "rounding", "BuildingRoom", 0.7 + 1e-12, "storey");
		assertThat(surer(city)).isEmpty();
		thing(city, "more", "BuildingRoom", 0.85, "storey");
		assertThat(surer(city)).containsExactly("more: assessment.object.p 0.85 is above 0.7, the p of house");
	}

	@Test
	void theLowestNumberAboveAPartIsNamed() {
		ObjectNode city = town();
		thing(city, "room", "BuildingRoom", 0.8, "storey");
		thing(city, "picture", "BuildingConstructiveElement", 0.8, "room");
		thing(city, "low", "BuildingRoom", 0.2, "storey");
		thing(city, "floor", "BuildingConstructiveElement", 0.6, "low");
		assertThat(surer(city)).containsExactly("room: assessment.object.p 0.8 is above 0.7, the p of house",
				"picture: assessment.object.p 0.8 is above 0.7, the p of house",
				"floor: assessment.object.p 0.6 is above 0.2, the p of low");
	}

	@Test
	void aGroupAMissingNumberAndAMissingParentSayNothingOfAPart() {
		ObjectNode city = town();
		thing(city, "holder", "Building", 0.1);
		thing(city, "group", "CityObjectGroup", 0.1, "holder");
		thing(city, "grouped", "OtherConstruction", 0.9, "group");
		thing(city, "unsaid", "Building", null);
		thing(city, "room", "BuildingRoom", 0.9, "unsaid");
		thing(city, "lost", "BuildingRoom", 0.9, "gone");
		thing(city, "ring-a", "BuildingRoom", 0.9, "ring-b");
		thing(city, "ring-b", "BuildingRoom", null, "ring-a");
		at(city, "house").withObject("assessment").withObject("object").put("p", "low");
		thing(city, "worded", "BuildingRoom", 0.9, "house");
		assertThat(surer(city)).isEmpty();
	}

	@Test
	void partCertaintyRunsOnlyWithTheProfileFrom040AndAlsoOnAPlusCopy() {
		ObjectNode city = town();
		thing(city, "more", "BuildingRoom", 0.85, "storey");
		assertThat(RULES_050.check(city)).isEmpty();
		assertThat(new ModelRules(Map.of(), "0.4.0").check(city, true)).hasSize(1);
		assertThat(RULES.check(city, true)).as("format 0.3.0 does not have the rule").isEmpty();
		for (String id : List.of("house", "more")) {
			ObjectNode attributes = at(city, id);
			attributes.set("+assessment", attributes.remove("assessment"));
		}
		assertThat(surer(city)).hasSize(1);
	}

	@Test
	void partCertaintyIsAWarningAndExcavatedCoverageAnError() {
		List<RuleFinding> found = List.of(new RuleFinding("part-certainty", "more", "x"),
				new RuleFinding("excavated-coverage", "house", "y"));
		FormatReport report = new FormatReport(Map.of(), Map.of(), Map.of(), List.of(), Map.of(), List.of(), List.of(),
				found, List.of());
		assertThat(TesseraChecks.findings(report)).extracting((finding) -> finding.isWarning())
			.containsExactly(true, false);
	}

	@Test
	void everyIdOfARestsOnListIsTested() {
		assertThat(RULES.check(beam(false, 3, "low", "low"))).as("the list form, on its support").isEmpty();
		assertThat(RULES.check(beam(false, 3, "low", "no-such-object"))).singleElement().satisfies((found) -> {
			assertThat(found.rule()).isEqualTo("rests-on-support");
			assertThat(found.id()).isEqualTo("beam");
			assertThat(found.message()).contains("no-such-object");
		});
		assertThat(RULES.check(beam(false, 3, "low", "high"))).as("the second support is higher")
			.singleElement()
			.satisfies((found) -> assertThat(found.message()).contains("highest point of high"));
	}

	/**
	 * A part of a building rests on a point of its support: another piece may rise beside
	 * it. A whole object, and the one id of format 0.4.0, meet the highest point.
	 */
	@Test
	void aPartRestsOnTheNearestHeightOfItsSupport() {
		assertThat(RULES.check(beam(true, 3, "stepped"))).isEmpty();
		assertThat(RULES.check(beam(false, 3, "stepped"))).hasSize(1);
		assertThat(RULES.check(beam(true, 4, "stepped"))).singleElement()
			.satisfies((found) -> assertThat(found.message()).contains("nearest height of stepped"));
		ObjectNode one = beam(true, 3, "stepped");
		at(one, "beam").put("rests_on", "stepped");
		assertThat(RULES.check(one)).as("one id, as in format 0.4.0").hasSize(1);
	}

	/**
	 * A beam whose lowest point is at the given height, and three supports: low (0 to 3),
	 * high (0 to 5), and stepped (0, 3 and 5).
	 */
	private static ObjectNode beam(boolean part, int height, String... supports) {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.put("type", "CityJSON");
		ObjectNode objects = city.putObject("CityObjects");
		ArrayNode ids = attributes(objects, "beam", "BuildingConstructiveElement").putArray("rests_on");
		for (String support : supports) {
			ids.add(support);
		}
		if (part) {
			((ObjectNode) objects.path("beam")).putArray("parents").add("house");
		}
		ArrayNode vertices = city.putArray("vertices");
		surface(objects, vertices, "beam", height, height + 1);
		attributes(objects, "low", "OtherConstruction");
		surface(objects, vertices, "low", 0, 3);
		attributes(objects, "high", "OtherConstruction");
		surface(objects, vertices, "high", 0, 5);
		attributes(objects, "stepped", "OtherConstruction");
		surface(objects, vertices, "stepped", 0, 3, 5);
		return city;
	}

	private static void surface(ObjectNode objects, ArrayNode vertices, String id, int... heights) {
		ObjectNode geometry = ((ObjectNode) objects.path(id)).putArray("geometry").addObject();
		geometry.put("type", "MultiSurface");
		ArrayNode ring = geometry.putArray("boundaries").addArray().addArray();
		for (int height : heights) {
			ring.add(vertices.size());
			vertices.addArray().add(vertices.size()).add(0).add(height);
		}
	}

}
