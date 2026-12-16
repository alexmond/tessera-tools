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
	 * The pin the Tessera core sent for format 0.3.0 (core commit 1627f89c). A new pin
	 * changes these values and nothing else.
	 */
	@Test
	void theFilesAreThePinnedFiles() throws NoSuchAlgorithmException {
		TesseraSchema schema = new TesseraSchema();
		assertThat(sha256(schema.extension()))
			.isEqualTo("0a7eb92b5d14a054be67fb4bee71f53d64d4cd575604794d5637774857eb5ebe");
		assertThat(sha256(schema.cityJsonSchema()))
			.isEqualTo("d3afa6dbc6034917383b538a847a4eaa699a089f578a7510de3f8d227fc41576");
		assertThat(sha256(schema.geoJsonSchema()))
			.isEqualTo("b47b0c7104677c98005db4b32bb61250b2e7b55e68f2ce58225e14601e1f710e");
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
