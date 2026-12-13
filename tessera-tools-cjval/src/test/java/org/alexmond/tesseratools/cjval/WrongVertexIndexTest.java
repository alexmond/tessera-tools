package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/wrong_vertex_index.rs}.
 */
class WrongVertexIndexTest {

	@Test
	void wrongVertexIndex1() {
		Cases.invalid(Cases.checkFile("cases/wrong-1.json"), "wrong_vertex_index");
	}

	@Test
	void wrongVertexIndex2() {
		ObjectNode city = Cases.json("cases/wrong-2.json");
		Cases.valid(Cases.check(Cases.write(city)), "wrong_vertex_index");

		Cases.array(city, "/CityObjects/un/geometry/0/boundaries").add(77);
		Cases.invalid(Cases.check(Cases.write(city)), "wrong_vertex_index");
	}

	@Test
	void wrongVerticesTemplatesIndex() {
		Cases.invalid(Cases.checkFile("cases/wrong-templates.json"), "wrong_vertex_index");
	}

}
