package org.alexmond.tesseratools.cjval;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/material.rs}.
 */
class MaterialTest {

	@Test
	void invalidValuesOverflow() {
		Cases.invalid(Cases.checkFile("data/material.city.json"), "materials");
		Cases.invalid(Cases.checkFile("data/material2.city.json"), "materials");
	}

	@Test
	void valid() {
		Cases.valid(Cases.checkFile("data/material3.city.json"), "materials");
	}

}
