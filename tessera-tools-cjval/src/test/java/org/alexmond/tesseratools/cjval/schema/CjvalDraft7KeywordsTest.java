package org.alexmond.tesseratools.cjval.schema;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.cjval.json.Jsons;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * cjval 0.10.0 runs its schemas as Draft 7, but its jsonschema 0.19.1 also applies
 * {@code dependentRequired}, {@code dependentSchemas} and {@code prefixItems}. An
 * extension that uses them must fail here as it fails there.
 */
class CjvalDraft7KeywordsTest {

	private static final String DRAFT_7 = "\"$schema\": \"http://json-schema.org/draft-07/schema#\", ";

	@Test
	void dependentRequiredIsChecked() {
		String schema = "{" + DRAFT_7 + "\"type\": \"object\", "
				+ "\"dependentRequired\": {\"source_kind\": [\"evidence\", \"basis\"]}}";
		assertThat(errors(schema, "{\"source_kind\": \"guessed\"}")).hasSize(2);
		assertThat(errors(schema, "{\"source_kind\": \"guessed\", \"evidence\": \"x\", \"basis\": \"y\"}")).isEmpty();
		assertThat(errors(schema, "{}")).isEmpty();
	}

	@Test
	void dependentSchemasIsChecked() {
		String schema = "{" + DRAFT_7 + "\"type\": \"object\", "
				+ "\"dependentSchemas\": {\"a\": {\"required\": [\"b\"]}}}";
		assertThat(errors(schema, "{\"a\": 1}")).hasSize(1);
		assertThat(errors(schema, "{\"a\": 1, \"b\": 2}")).isEmpty();
	}

	@Test
	void prefixItemsIsChecked() {
		String schema = "{" + DRAFT_7 + "\"prefixItems\": [{\"type\": \"integer\"}, {\"type\": \"string\"}]}";
		assertThat(errors(schema, "[1, 2]")).hasSize(1);
		assertThat(errors(schema, "[1, \"a\", true]")).isEmpty();
	}

	@Test
	void bothRegistriesAgree() {
		String schema = "{" + DRAFT_7 + "\"type\": \"object\", "
				+ "\"dependentRequired\": {\"source_kind\": [\"evidence\"]}}";
		JsonNode node = Jsons.mapper().readTree("{\"source_kind\": \"guessed\"}");
		JsonNode compiled = Jsons.mapper().readTree(schema);
		assertThat(CityJsonSchemas.compile(compiled, 20, true).validate(node)).hasSize(1);
		assertThat(CityJsonSchemas.compile(compiled, 20, false).validate(node)).hasSize(1);
	}

	private static List<String> errors(String schema, String node) {
		return SchemaMessages.validate(Jsons.mapper().readTree(schema), Jsons.mapper().readTree(node), 20, null);
	}

}
