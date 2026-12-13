package org.alexmond.tesseratools.cjval;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of cjval {@code tests/texture.rs}.
 */
class TextureTest {

	@Test
	void invalidValuesOverflow() {
		Cases.invalid(Cases.checkFile("data/texture1.city.json"), "textures");
		Cases.invalid(Cases.checkFile("data/texture2.city.json"), "textures");
	}

	@Test
	void validMultisolid() {
		Cases.valid(Cases.checkFile("data/texture3.city.json"), "textures");
	}

	@Test
	void validMultisurfaceInnerRings() {
		Cases.valid(Cases.checkFile("data/texture4.city.json"), "textures");
	}

	@Test
	void validSolidWithNull() {
		Cases.valid(Cases.checkFile("data/texture5.city.json"), "textures");
	}

	@Test
	void invalidWithFloatAsIndices() {
		// The floats fail the schema, so cjval returns before the texture check.
		// Rust is_valid() is false for a check that did not run.
		Map<String, ValSummary> results = Cases.checkFile("data/texture6.city.json");
		assertThat(results.get("schema").hasErrors()).isTrue();
		assertThat(results.get("textures").isValid()).isFalse();
	}

	@Test
	void validWithManyNull() {
		Cases.valid(Cases.checkFile("data/texture7.city.json"), "textures");
	}

	@Test
	void nullInTextureValuesShouldNotPanic() {
		Cases.invalid(Cases.checkFile("data/cjfake_invalid_0_copy.json"), "textures");
	}

}
