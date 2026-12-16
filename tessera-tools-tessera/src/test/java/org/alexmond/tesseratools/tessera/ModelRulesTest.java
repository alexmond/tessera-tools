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

}
