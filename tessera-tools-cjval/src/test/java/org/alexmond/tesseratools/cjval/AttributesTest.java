package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/attributes.rs}.
 */
class AttributesTest {

	@Test
	void extensionAttributeNoSchema() {
		Cases.invalid(Cases.checkFile("cases/attributes.json"), "extensions");
	}

	@Test
	void extensionAttributeWithSchema() {
		Cases.valid(Cases.checkFile("cases/attributes.json", "schemas/extensions/20/simpleattribute.ext.json"),
				"extensions");
	}

	@Test
	void extensionAttributeWithSchemaCommercial() {
		ObjectNode city = Cases.json("cases/attributes.json");
		((ObjectNode) city.at("/CityObjects/LondonTower/attributes")).put("+building-type", "commercial");
		Cases.valid(Cases.check(Cases.write(city), "schemas/extensions/20/simpleattribute.ext.json"), "extensions");
	}

}
