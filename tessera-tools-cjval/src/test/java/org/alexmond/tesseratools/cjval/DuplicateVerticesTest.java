package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/duplicate_vertices.rs}.
 */
class DuplicateVerticesTest {

	@Test
	void invalidInteger() {
		Cases.invalid(Cases.checkFile("cases/duplicate-vertices.json"), "duplicate_vertices");
	}

	@Test
	void validInteger() {
		ObjectNode city = Cases.json("cases/duplicate-vertices.json");
		ArrayNode vertices = (ArrayNode) city.get("vertices");
		vertices.remove(vertices.size() - 1);
		Cases.valid(Cases.check(Cases.write(city)), "duplicate_vertices");
	}

}
