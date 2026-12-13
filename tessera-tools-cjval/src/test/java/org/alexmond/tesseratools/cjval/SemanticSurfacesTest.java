package org.alexmond.tesseratools.cjval;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/semantic_surfaces.rs}.
 */
class SemanticSurfacesTest {

	@Test
	void semSurfacesV11() {
		Cases.valid(Cases.checkFile("cases/sem-v11.json"), "extensions");
	}

	@Test
	void semSurfacesV20() {
		Cases.invalid(Cases.checkFile("cases/sem-v20.json"), "extensions");
	}

	@Test
	void semSurfacesWithExtension() {
		Cases.valid(Cases.checkFile("cases/sem-v20-door.json", "cases/sem-door-ext.json"), "extensions");
	}

}
