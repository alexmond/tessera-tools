package org.alexmond.tesseratools.cjseq;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Converts between CityJSON and CityJSONSeq, and filters a CityJSONSeq stream.
 *
 * <p>
 * The behaviour follows <a href="https://github.com/cityjson/cjseq">cjseq</a> for
 * CityJSON 1.1 and 2.0. A feature is one top-level CityObject plus every object reachable
 * through {@code children}. cjseq copies only the first child level. This library copies
 * the whole child tree.
 *
 * <p>
 * {@code cat} defaults to document order. Pass {@link FeatureOrder#LEXICOGRAPHICAL} for
 * {@code cjseq cat --order lexicographical}. cjseq's own default is hash-map order.
 *
 * <p>
 * {@code collect} merges duplicate vertices, shifts the vertex list so its minimum is the
 * origin, and adds that shift to {@code transform.translate}. When
 * {@code metadata.geographicalExtent} is already present, it is recomputed. Texture
 * vertex indexes are shifted by the texture vertices already collected, so the collected
 * file keeps valid texture indexes.
 *
 * <p>
 * This class has no Spring.
 */
public final class CityJsonSeq {

	private CityJsonSeq() {
	}

	public static List<JsonNode> cat(JsonNode city) {
		return Cat.cat(city, FeatureOrder.DOCUMENT);
	}

	public static List<JsonNode> cat(JsonNode city, FeatureOrder order) {
		return Cat.cat(city, order);
	}

	public static ObjectNode collect(Iterable<JsonNode> records) {
		return Collect.collect(records);
	}

	public static List<JsonNode> readNdjson(String ndjson) {
		if (ndjson == null) {
			throw new IllegalArgumentException("CityJSONSeq text is required");
		}
		String[] lines = ndjson.split("\n", -1);
		List<JsonNode> records = new ArrayList<>();
		for (int i = 0; i < lines.length; i++) {
			String line = stripCarriageReturn(lines[i]);
			if (!line.isBlank()) {
				records.add(parseLine(line, i + 1));
			}
		}
		return records;
	}

	public static String writeNdjson(List<JsonNode> records) {
		if (records == null) {
			throw new IllegalArgumentException("CityJSONSeq records are required");
		}
		StringBuilder out = new StringBuilder();
		for (JsonNode record : records) {
			out.append(Jsons.MAPPER.writeValueAsString(record)).append('\n');
		}
		return out.toString();
	}

	/**
	 * Keeps a feature when its vertex centroid, in transform coordinates, is strictly
	 * inside the box. The box edge is outside, matching {@code cjseq filter --bbox}.
	 */
	public static List<JsonNode> filterBox(List<JsonNode> records, double minX, double minY, double maxX, double maxY,
			Keep keep) {
		return SeqFilters.boundingBox(records, minX, minY, maxX, maxY, keep);
	}

	/**
	 * Compares {@code type} with the CityObject named by the feature {@code id}.
	 */
	public static List<JsonNode> filterType(List<JsonNode> records, String type, Keep keep) {
		return SeqFilters.cityObjectType(records, type, keep);
	}

	/**
	 * Keeps a feature when its centroid is within {@code radius} of {@code (x, y)},
	 * including the circle boundary. This matches {@code cjseq filter --radius}.
	 */
	public static List<JsonNode> filterRadius(List<JsonNode> records, double x, double y, double radius, Keep keep) {
		return SeqFilters.radius(records, x, y, radius, keep);
	}

	/**
	 * Keeps each feature with probability {@code 1 / oneIn}. {@code oneIn} of 1 keeps
	 * every feature. The header line is always kept.
	 */
	public static List<JsonNode> filterRandom(List<JsonNode> records, int oneIn, Random random, Keep keep) {
		return SeqFilters.random(records, oneIn, random, keep);
	}

	private static String stripCarriageReturn(String line) {
		if (line.endsWith("\r")) {
			return line.substring(0, line.length() - 1);
		}
		return line;
	}

	private static JsonNode parseLine(String line, int number) {
		try {
			JsonNode node = Jsons.MAPPER.readTree(line);
			if (!node.isObject()) {
				throw new IllegalArgumentException("Line " + number + " is not a JSON object");
			}
			return node;
		}
		catch (JacksonException ex) {
			throw new IllegalArgumentException("Line " + number + " is not JSON", ex);
		}
	}

}
