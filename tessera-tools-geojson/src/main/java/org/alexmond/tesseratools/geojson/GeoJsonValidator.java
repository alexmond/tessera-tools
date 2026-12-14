package org.alexmond.tesseratools.geojson;

import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.geojson.check.GeometryChecks;
import org.alexmond.tesseratools.geojson.schema.GeoJsonSchemas;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks one GeoJSON document. The schema is the geojson.org Draft 7 schema, run by
 * NetworkNT on Jackson 3. Geometry rules the schema cannot express run after it passes.
 * This class has no Spring.
 */
public final class GeoJsonValidator {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final JsonNode node;

	private final String syntaxError;

	private GeoJsonValidator(JsonNode node, String syntaxError) {
		this.node = node;
		this.syntaxError = syntaxError;
	}

	public static GeoJsonValidator fromString(String json) {
		try {
			JsonNode node = MAPPER.readTree(json);
			if (node == null || !node.isObject()) {
				return new GeoJsonValidator(null, "Not a GeoJSON object");
			}
			return new GeoJsonValidator(node, null);
		}
		catch (JacksonException ex) {
			return new GeoJsonValidator(null, ex.getMessage());
		}
	}

	public GeoJsonReport validate() {
		List<GeoJsonIssue> issues = new ArrayList<>();
		if (this.syntaxError != null) {
			issues.add(GeoJsonIssue.error("json-syntax", "", this.syntaxError));
			return new GeoJsonReport(issues);
		}
		issues.addAll(GeoJsonSchemas.errors(this.node));
		if (!issues.isEmpty()) {
			return new GeoJsonReport(issues);
		}
		GeometryChecks.check(this.node, issues);
		return new GeoJsonReport(issues);
	}

}
