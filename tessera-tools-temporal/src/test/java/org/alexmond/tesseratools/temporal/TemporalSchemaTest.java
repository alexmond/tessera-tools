package org.alexmond.tesseratools.temporal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class TemporalSchemaTest {

	/**
	 * The pin the Tessera core sent for format 0.3.0 (core commit 585f5f96, interim).
	 */
	private static final String PINNED_SHA256 = "c6ed1c8ec78187e492643873351712322afe23d697f9f5f701664f40c923bf73";

	@Test
	void carriesTheTemporalExtensionOfRelease030() {
		TemporalSchema schema = new TemporalSchema();
		assertThat(schema.release()).isEqualTo("0.3.0");
		assertThat(schema.extensionName()).isEqualTo("tessera_temporal");
		assertThat(schema.folderName()).isEqualTo("tessera-temporal");
		assertThat(schema.published()).isTrue();
		assertThat(schema.extension()).contains("\"name\": \"tessera_temporal\"");
	}

	@Test
	void theExtensionIsThePinnedFile() throws NoSuchAlgorithmException {
		byte[] digest = MessageDigest.getInstance("SHA-256")
			.digest(new TemporalSchema().extension().getBytes(StandardCharsets.UTF_8));
		assertThat(HexFormat.of().formatHex(digest)).isEqualTo(PINNED_SHA256);
	}

	@Test
	void aMissingFileIsNamed() {
		assertThatIllegalStateException().isThrownBy(() -> TemporalSchema.read("0.3.0/none.json"))
			.withMessageContaining("none.json");
	}

}
