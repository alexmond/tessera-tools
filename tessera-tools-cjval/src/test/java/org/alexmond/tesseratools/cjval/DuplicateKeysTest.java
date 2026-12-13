package org.alexmond.tesseratools.cjval;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of cjval {@code tests/duplicate_keys.rs}. The Rust test re-serializes first, which
 * drops the repeated key. The raw file is the case that stays invalid.
 */
class DuplicateKeysTest {

	@Test
	void containsSameKey() {
		Cases.valid(Cases.check(Cases.write(Cases.json("cases/duplicate-keys.json"))), "schema");
	}

	@Test
	void rawDuplicateKeys() {
		ValSummary schema = Cases.checkFile("cases/duplicate-keys.json").get("schema");
		assertThat(schema.getErrors()).anyMatch((error) -> error.contains("Duplicate keys in 'CityObjects'"));
	}

}
