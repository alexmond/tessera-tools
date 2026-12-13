package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/invalid_json.rs}.
 */
class InvalidJsonTest {

	@Test
	void minimal() {
		Cases.valid(Cases.checkFile("cases/minimal.json"), "json_syntax");
		Cases.valid(Cases.checkFile("cases/minimal.json"), "schema");

		ObjectNode withoutVertices = Cases.json("cases/minimal.json");
		withoutVertices.remove("vertices");
		Cases.invalid(Cases.check(Cases.write(withoutVertices)), "schema");
	}

	@Test
	void version() {
		ObjectNode city = Cases.json("cases/version.json");
		city.put("version", "2.0");
		Cases.valid(Cases.check(Cases.write(city)), "schema");

		city.put("version", "1.0.3");
		Cases.invalid(Cases.check(Cases.write(city)), "schema");

		city.remove("version");
		Cases.invalid(Cases.check(Cases.write(city)), "schema");
	}

	@Test
	void nonCityJson() {
		ObjectNode city = Cases.json("cases/not-city.json");
		Cases.invalid(Cases.check(Cases.write(city)), "schema");

		city.remove("type");
		Cases.invalid(Cases.check(Cases.write(city)), "schema");
	}

	@Test
	void nonJson() {
		Cases.invalid(Cases.checkFile("cases/broken.json"), "json_syntax");
	}

}
