package org.alexmond.tesseratools.cjval;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/parents_children_consistency.rs}.
 */
class ParentsChildrenConsistencyTest {

	@Test
	void valid() {
		Cases.valid(Cases.checkFile("cases/parents.json"), "parents_children_consistency");
	}

	@Test
	void noChild() {
		ObjectNode city = Cases.json("cases/parents.json");
		Cases.array(city, "/CityObjects/LondonTower/children").add("hugo");
		Cases.invalid(Cases.check(Cases.write(city)), "parents_children_consistency");
	}

	@Test
	void noParent() {
		ObjectNode city = Cases.json("cases/parents.json");
		Cases.array(city, "/CityObjects/oneroom/parents").add("hugo");
		Cases.invalid(Cases.check(Cases.write(city)), "parents_children_consistency");
	}

}
