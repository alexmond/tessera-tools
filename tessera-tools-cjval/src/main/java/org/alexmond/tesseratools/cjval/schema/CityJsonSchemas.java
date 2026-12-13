package org.alexmond.tesseratools.cjval.schema;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.resource.SchemaIdResolvers;

import org.alexmond.tesseratools.cjval.json.Jsons;

import tools.jackson.databind.JsonNode;

/**
 * CityJSON Draft 7 schemas vendored from cjval 0.10.0 (specs 1.0.3, 1.1.3, 2.0.2).
 */
public final class CityJsonSchemas {

	private static final Map<Integer, SchemaRegistry> REGISTRIES = new ConcurrentHashMap<>();

	private CityJsonSchemas() {
	}

	public static JsonNode cityJson(int versionFile) {
		return read(folder(versionFile) + "/cityjson.min.schema.json");
	}

	public static JsonNode cityJsonFeature(int versionFile) {
		return read(folder(versionFile) + "/cityjsonfeature.min.schema.json");
	}

	public static String versionOf(int versionFile) {
		if (versionFile == 10) {
			return "1.0.3";
		}
		String id = cityJson(versionFile).path("$id").asString();
		int start = id.indexOf("/schemas/") + "/schemas/".length();
		return id.substring(start, start + 5);
	}

	public static Schema compile(JsonNode schema, int versionFile) {
		SchemaRegistry registry = REGISTRIES.computeIfAbsent(versionFile, CityJsonSchemas::registry);
		String id = schema.path("$id").asString();
		if (id == null || id.isEmpty()) {
			return registry.getSchema(schema);
		}
		return registry.getSchema(SchemaLocation.of(id), schema);
	}

	private static SchemaRegistry registry(int versionFile) {
		return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
				(builder) -> builder.schemaIdResolvers((resolvers) -> map(resolvers, versionFile)));
	}

	private static void map(SchemaIdResolvers.Builder resolvers, int versionFile) {
		String folder = folder(versionFile);
		if (versionFile == 20) {
			prefix(resolvers, "2.0.0", folder);
			prefix(resolvers, "2.0.2", folder);
		}
		else if (versionFile == 11) {
			prefix(resolvers, "1.1.0", folder);
			prefix(resolvers, "1.1.3", folder);
		}
	}

	private static void prefix(SchemaIdResolvers.Builder resolvers, String version, String folder) {
		resolvers.mapPrefix("https://www.cityjson.org/schemas/" + version, "classpath:cjval/schemas/" + folder);
	}

	private static String folder(int versionFile) {
		if (versionFile == 10) {
			return "10";
		}
		if (versionFile == 11) {
			return "11";
		}
		return "20";
	}

	private static JsonNode read(String relative) {
		String path = "/cjval/schemas/" + relative;
		try (InputStream in = CityJsonSchemas.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Missing schema " + path);
			}
			return Jsons.mapper().readTree(in);
		}
		catch (IOException ex) {
			throw new IllegalStateException("Cannot read schema " + path, ex);
		}
	}

}
