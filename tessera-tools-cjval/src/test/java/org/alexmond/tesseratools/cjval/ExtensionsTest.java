package org.alexmond.tesseratools.cjval;

import java.util.Map;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/extensions.rs}.
 */
class ExtensionsTest {

	@Test
	void extensionGeneric11() {
		ObjectNode city = Cases.json("cases/ext-11.json");
		Map<String, ValSummary> results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");

		results = Cases.check(Cases.write(city), "schemas/extensions/11/generic.ext.json");
		Cases.valid(results, "extensions");

		((ObjectNode) city.at("/CityObjects/un")).put("type", "GenericCityObject");
		Cases.invalid(Cases.check(Cases.write(city)), "schema");

		((ObjectNode) city.at("/CityObjects/un")).put("type", "+GenericCityObject2");
		results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");
	}

	@Test
	void extensionGeneric20() {
		ObjectNode city = Cases.json("cases/ext-20.json");
		Map<String, ValSummary> results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");

		results = Cases.check(Cases.write(city), "schemas/extensions/20/generic.ext.json");
		Cases.valid(results, "extensions");

		((ObjectNode) city.at("/CityObjects/un")).put("type", "GenericCityObject");
		Cases.valid(Cases.check(Cases.write(city)), "schema");

		((ObjectNode) city.at("/CityObjects/un")).put("type", "+GenericCityObject2");
		results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");
	}

	@Test
	void extensionNoise() {
		Cases.valid(Cases.checkFile("data/noise1.city.json"), "schema");
		Cases.valid(Cases.checkFile("data/noise1.city.json", "schemas/extensions/11/noise.ext.json"), "extensions");
	}

	@Test
	void extension20() {
		ObjectNode city = Cases.json("cases/potato.json");
		Map<String, ValSummary> results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");

		results = Cases.check(Cases.write(city), "schemas/extensions/20/potato.ext.json");
		Cases.valid(results, "schema");
		Cases.valid(results, "extensions");

		((ObjectNode) city.at("/CityObjects/un/geometry/0")).put("lod", "1.5");
		results = Cases.check(Cases.write(city));
		Cases.valid(results, "schema");
		Cases.invalid(results, "extensions");
	}

	@Test
	void extensionDependentRequired() {
		ObjectNode city = Cases.json("cases/ext-20.json");
		ObjectNode ground = ((ObjectNode) city.at("/CityObjects/un")).putObject("attributes").putObject("+ground");
		ground.put("source_kind", "guessed");
		String[] extensions = { "schemas/extensions/20/generic.ext.json", "schemas/extensions/20/dependent.ext.json" };
		Cases.invalid(Cases.check(Cases.write(city), extensions), "extensions");

		ground.put("evidence", "documented").put("basis", "a plan");
		Cases.valid(Cases.check(Cases.write(city), extensions), "extensions");
	}

}
