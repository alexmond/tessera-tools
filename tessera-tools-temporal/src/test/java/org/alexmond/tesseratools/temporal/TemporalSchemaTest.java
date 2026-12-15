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
	 * The pin the Tessera core sent for format 0.3.0 (core commit 6d85155e).
	 */
	private static final String PINNED_SHA256 = "4c4f5b92e91447f38276b0e46c104e09fa747335e8ad93efe52fc086e35408e2";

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
