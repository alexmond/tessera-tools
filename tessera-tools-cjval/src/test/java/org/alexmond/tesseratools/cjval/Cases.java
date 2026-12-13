package org.alexmond.tesseratools.cjval;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loads the cjval fixtures and checks one file the way the Rust tests do.
 */
final class Cases {

	private Cases() {
	}

	static String text(String path) {
		try (InputStream in = Cases.class.getResourceAsStream("/" + path)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException(path, ex);
		}
	}

	static ObjectNode json(String path) {
		try {
			return (ObjectNode) Jsons.mapper().readTree(text(path));
		}
		catch (JacksonException ex) {
			throw new IllegalStateException(path, ex);
		}
	}

	static String write(JsonNode node) {
		return Jsons.mapper().writeValueAsString(node);
	}

	static ArrayNode array(JsonNode node, String pointer) {
		return (ArrayNode) node.at(pointer);
	}

	static Map<String, ValSummary> check(String json, String... extensionPaths) {
		CjValidator validator = CjValidator.fromString(json);
		for (String path : extensionPaths) {
			validator.addExtension(text(path));
		}
		return validator.validate();
	}

	static Map<String, ValSummary> checkFile(String path, String... extensionPaths) {
		return check(text(path), extensionPaths);
	}

	static void valid(Map<String, ValSummary> results, String check) {
		ValSummary summary = results.get(check);
		assertThat(summary.isValid()).as(check + " " + summary.getErrors()).isTrue();
	}

	static void invalid(Map<String, ValSummary> results, String check) {
		ValSummary summary = results.get(check);
		assertThat(summary.hasErrors()).as(check + " did not run or passed").isTrue();
	}

}
