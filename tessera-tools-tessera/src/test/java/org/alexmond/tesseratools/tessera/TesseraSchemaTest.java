package org.alexmond.tesseratools.tessera;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class TesseraSchemaTest {

	@Test
	void carriesTheFilesOfRelease030() {
		TesseraSchema schema = new TesseraSchema();
		assertThat(schema.release()).isEqualTo("0.3.0");
		assertThat(schema.extensionName()).isEqualTo("tessera");
		assertThat(schema.published()).isTrue();
	}

	/**
	 * The pin the Tessera core sent for format 0.3.0 (core commit b10870ce). A new pin
	 * changes these values and nothing else.
	 */
	@Test
	void theFilesAreThePinnedFiles() throws NoSuchAlgorithmException {
		TesseraSchema schema = new TesseraSchema();
		assertThat(sha256(schema.extension()))
			.isEqualTo("29a52019cf8465086a1f9fcae0a49cadce89dc6d16dd564efb1f6bc117b3a1ee");
		assertThat(sha256(schema.cityJsonSchema()))
			.isEqualTo("61131fd3421e515238f5e994de4cc33e82d5dd13ed4e8a0161f5423a3ab3782c");
		assertThat(sha256(schema.geoJsonSchema()))
			.isEqualTo("d53965d3885db178bc579e82744f6bb754fee94d391c60f78185225271d18652");
	}

	/**
	 * {@code format.json} (stamp, twin kinds, CityJSON's own attribute names, the tree
	 * kinds and decimals) is the core's {@code write_format_json} output at the same
	 * commit, byte for byte.
	 */
	@Test
	void theFormatFactsAreTheGeneratedFile() throws NoSuchAlgorithmException {
		assertThat(sha256(TesseraSchema.read(TesseraSchema.FORMAT)))
			.isEqualTo("245f38c663e6e81720d192f93f41164748963b38f8390e5c678692fcd9f7748b");
	}

	@Test
	void aMissingFileIsNamed() {
		assertThatIllegalStateException().isThrownBy(() -> TesseraSchema.read("0.3.0/none.json"))
			.withMessageContaining("none.json");
	}

	private static String sha256(String text) throws NoSuchAlgorithmException {
		return HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
	}

}
