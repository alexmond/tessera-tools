package org.alexmond.tesseratools.geojson.schema;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The geojson.org Draft 7 schema, compiled once with NetworkNT.
 */
public final class GeoJsonSchemas {

	private static final String ID = "https://geojson.org/schema/GeoJSON.json";

	private static final Schema SCHEMA = compile();

	private GeoJsonSchemas() {
	}

	public static List<GeoJsonIssue> errors(JsonNode node) {
		List<GeoJsonIssue> issues = new ArrayList<>();
		for (Error error : SCHEMA.validate(node)) {
			String path = (error.getInstanceLocation() != null) ? error.getInstanceLocation().toString() : "";
			issues.add(GeoJsonIssue.error("schema", path, error.getMessage()));
		}
		return issues;
	}

	private static Schema compile() {
		JsonNode tree = read();
		SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);
		return registry.getSchema(SchemaLocation.of(ID), tree);
	}

	private static JsonNode read() {
		try (InputStream in = GeoJsonSchemas.class.getResourceAsStream("/geojson/GeoJSON.json")) {
			if (in == null) {
				throw new IllegalStateException("Missing schema /geojson/GeoJSON.json");
			}
			return JsonMapper.builder().build().readTree(in);
		}
		catch (IOException ex) {
			throw new IllegalStateException("Cannot read GeoJSON schema", ex);
		}
	}

}
