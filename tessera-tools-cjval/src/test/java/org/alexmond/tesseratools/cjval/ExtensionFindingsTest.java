package org.alexmond.tesseratools.cjval;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each finding an extension's schema produces names that extension.
 */
class ExtensionFindingsTest {

	@Test
	void eachSchemaFindingNamesItsExtension() {
		Map<String, ValSummary> results = Cases.checkFile("f040/b1-two-ext-broken.city.json",
				"f040/tessera-evidence.ext.json", "f040/tessera-theatre.ext.json");
		List<String> errors = results.get("extensions").getErrors();
		assertThat(errors).hasSizeGreaterThanOrEqualTo(2);
		assertThat(errors).allSatisfy((error) -> assertThat(error).containsPattern("\\[extension:tessera-[a-z]+\\]$"));
		assertThat(errors).anySatisfy((error) -> assertThat(error).endsWith("[extension:tessera-evidence]"));
		assertThat(errors).anySatisfy((error) -> assertThat(error).endsWith("[extension:tessera-theatre]"));
	}

	@Test
	void aRootPropertyFindingNamesItsExtension() {
		List<String> errors = Cases.checkFile("f040/a2b-bad-sources.city.json", "f040/tessera-evidence.ext.json")
			.get("extensions")
			.getErrors();
		assertThat(errors).isNotEmpty()
			.allSatisfy((error) -> assertThat(error).endsWith("[extension:tessera-evidence]"));
	}

}
