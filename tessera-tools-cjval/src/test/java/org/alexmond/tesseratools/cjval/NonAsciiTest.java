package org.alexmond.tesseratools.cjval;

import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/nonascii.rs}.
 */
class NonAsciiTest {

	@Test
	void valid() {
		Map<String, ValSummary> results = Cases.checkFile("data/japanese.city.json");
		Cases.valid(results, "schema");
		Cases.valid(results, "extensions");
	}

}
