package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/semantic_arrays.rs}.
 */
class SemanticArraysTest {

	@Test
	void semanticsArraysValid() {
		Cases.valid(Cases.checkFile("cases/semantics-1.json"), "semantics_arrays");
	}

	@Test
	void semanticsPointLinestring() {
		Cases.valid(Cases.checkFile("cases/semantics-2.json"), "semantics_arrays");
	}

	@Test
	void semanticsPointLinestringWrongArraySize() {
		ObjectNode city = Cases.json("cases/semantics-2.json");
		Cases.array(city, "/CityObjects/un/geometry/0/semantics/values").add(1);
		Cases.invalid(Cases.check(Cases.write(city)), "semantics_arrays");
	}

	@Test
	void semanticsArraysDiffDimensions() {
		ObjectNode city = Cases.json("cases/semantics-1.json");
		Cases.array(city, "/CityObjects/id-1/geometry/0/semantics/values").add(1);
		Cases.invalid(Cases.check(Cases.write(city)), "semantics_arrays");
	}

	@Test
	void semanticsArraysUnused() {
		ObjectNode city = Cases.json("cases/semantics-1.json");
		ArrayNode values = Cases.array(city, "/CityObjects/id-1/geometry/0/semantics/values");
		values.remove(values.size() - 1);
		values.add(77);
		Cases.invalid(Cases.check(Cases.write(city)), "semantics_arrays");
	}

}
