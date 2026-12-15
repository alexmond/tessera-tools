package org.alexmond.tesseratools.cjval.schema;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.BasicDialectRegistry;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Draft201909;
import com.networknt.schema.dialect.Draft202012;
import com.networknt.schema.dialect.Draft4;
import com.networknt.schema.dialect.Draft6;
import com.networknt.schema.dialect.Draft7;
import com.networknt.schema.keyword.KeywordType;
import com.networknt.schema.resource.SchemaIdResolvers;

import org.alexmond.tesseratools.cjval.json.Jsons;

import tools.jackson.databind.JsonNode;

/**
 * CityJSON Draft 7 schemas vendored from cjval 0.10.0 (specs 1.0.3, 1.1.3, 2.0.2).
 */
public final class CityJsonSchemas {

	private static final Map<Integer, SchemaRegistry> REGISTRIES = new ConcurrentHashMap<>();

	private static final Map<Integer, SchemaRegistry> STOCK_REGISTRIES = new ConcurrentHashMap<>();

	/**
	 * Draft 7 as cjval 0.10.0 runs it. Its jsonschema 0.19.1 also applies
	 * {@code dependentRequired}, {@code dependentSchemas} and {@code prefixItems} under
	 * Draft 7, so an extension that uses them is checked by them. One difference is left:
	 * beside {@code prefixItems}, Rust applies {@code items} only to the items after the
	 * prefix; Draft 7 here applies it to every item.
	 */
	private static final Dialect CJVAL_DRAFT_7 = Dialect.builder(Draft7.getInstance())
		.keyword(KeywordType.DEPENDENT_REQUIRED)
		.keyword(KeywordType.DEPENDENT_SCHEMAS)
		.keyword(KeywordType.PREFIX_ITEMS)
		.build();

	/**
	 * {@link #CJVAL_DRAFT_7} with {@link VerdictFirstOneOf} in place of the stock
	 * {@code oneOf}.
	 */
	private static final Dialect DRAFT_7 = Dialect.builder(CJVAL_DRAFT_7).keyword(VerdictFirstOneOf.KEYWORD).build();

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
		return compile(schema, versionFile, true);
	}

	/**
	 * Compiles with or without {@link VerdictFirstOneOf}. Both give the same messages;
	 * tests compare them.
	 */
	static Schema compile(JsonNode schema, int versionFile, boolean verdictFirst) {
		SchemaRegistry registry = verdictFirst ? REGISTRIES.computeIfAbsent(versionFile, CityJsonSchemas::registry)
				: STOCK_REGISTRIES.computeIfAbsent(versionFile, CityJsonSchemas::stockRegistry);
		String id = schema.path("$id").asString();
		if (id == null || id.isEmpty()) {
			return registry.getSchema(schema);
		}
		return registry.getSchema(SchemaLocation.of(id), schema);
	}

	private static SchemaRegistry registry(int versionFile) {
		return registry(DRAFT_7, versionFile);
	}

	private static SchemaRegistry stockRegistry(int versionFile) {
		return registry(CJVAL_DRAFT_7, versionFile);
	}

	private static SchemaRegistry registry(Dialect draft7, int versionFile) {
		BasicDialectRegistry dialects = new BasicDialectRegistry(List.of(draft7, Draft4.getInstance(),
				Draft6.getInstance(), Draft201909.getInstance(), Draft202012.getInstance()));
		return SchemaRegistry.withDefaultDialect(draft7, (builder) -> builder.dialectRegistry(dialects)
			.schemaIdResolvers((resolvers) -> map(resolvers, versionFile)));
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
