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
	 * The pin the Tessera core sent for format 0.3.0 (core commit 6d85155e). A new pin
	 * changes these values and nothing else.
	 */
	@Test
	void theFilesAreThePinnedFiles() throws NoSuchAlgorithmException {
		TesseraSchema schema = new TesseraSchema();
		assertThat(sha256(schema.extension()))
			.isEqualTo("4342603fe8a11b66c172143521e275b6971f731e030aadb24952d44a2f66299f");
		assertThat(sha256(schema.cityJsonSchema()))
			.isEqualTo("454a957b854e97a1e36c062fdc62d617ba81b71d97090f0f4b032949384bcf46");
		assertThat(sha256(schema.geoJsonSchema()))
			.isEqualTo("57c8beaec08c7d8274e13e8a1cb8851abd9e6f3ee73ce646cddabe99ab84d961");
	}

	/**
	 * {@code format.json} (the twin kinds and CityJSON's own attribute names) is written
	 * by {@code parity/expected_objects.py} from the same core commit.
	 */
	@Test
	void theFormatFactsAreTheGeneratedFile() throws NoSuchAlgorithmException {
		assertThat(sha256(TesseraSchema.read(TesseraSchema.FORMAT)))
			.isEqualTo("798e4cb3aee815f19b91093bf7ab275ba9961aa3c2bd54295364d0bfa92fe3a9");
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
