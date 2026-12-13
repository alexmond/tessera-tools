package org.alexmond.tesseratools.cjval;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/unused_vertices.rs}.
 */
class UnusedVerticesTest {

	@Test
	void unusedVertex1() {
		Cases.invalid(Cases.checkFile("cases/unused-1.json"), "unused_vertices");
	}

	@Test
	void unusedVertex2() {
		Cases.invalid(Cases.checkFile("cases/unused-2.json"), "unused_vertices");
	}

}
