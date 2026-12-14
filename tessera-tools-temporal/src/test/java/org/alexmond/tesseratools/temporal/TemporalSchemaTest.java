package org.alexmond.tesseratools.temporal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TemporalSchemaTest {

	@Test
	void targetsSchemaRelease030AndCarriesNoSchema() throws IOException {
		TemporalSchema schema = new TemporalSchema();
		assertThat(schema.release()).isEqualTo("0.3.0");
		assertThat(schema.extensionName()).isEqualTo("tessera_temporal");
		assertThat(schema.folderName()).isEqualTo("tessera-temporal");
		assertThat(schema.published()).isFalse();
		assertNoSchemaFiles();
	}

	private static void assertNoSchemaFiles() throws IOException {
		Path resources = Path.of("src/main/resources");
		if (!Files.isDirectory(resources)) {
			return;
		}
		try (var files = Files.walk(resources)) {
			assertThat(files.filter(Files::isRegularFile)).isEmpty();
		}
	}

}
