package org.alexmond.tesseratools.cjval.schema;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The verdict-first {@code oneOf} must give the same messages as the stock one, valid
 * file or not.
 */
class VerdictFirstOneOfTest {

	private static final List<String> FIXTURES = List.of("cases/attributes.json", "cases/duplicate-vertices.json",
			"cases/ext-11.json", "cases/ext-20.json", "cases/feature-1.json", "cases/feature-2.json",
			"cases/feature-3.json", "cases/minimal.json", "cases/parents.json", "cases/potato.json",
			"cases/semantics-1.json", "cases/semantics-2.json", "cases/sem-v11.json", "cases/sem-v20-door.json",
			"cases/sem-v20.json", "cases/unused-1.json", "cases/unused-2.json", "cases/version.json",
			"cases/wrong-1.json", "cases/wrong-2.json", "cases/wrong-templates.json", "data/cjfake_invalid_0_copy.json",
			"data/japanese.city.json", "data/material.city.json", "data/material2.city.json",
			"data/material3.city.json", "data/noise1.city.json", "data/texture1.city.json", "data/texture2.city.json",
			"data/texture3.city.json", "data/texture4.city.json", "data/texture5.city.json", "data/texture6.city.json",
			"data/texture7.city.json", "demo-town.city.json");

	private static final List<String> MUTATED = List.of("cases/feature-2.json", "cases/wrong-templates.json",
			"data/japanese.city.json", "data/material.city.json", "data/texture3.city.json",
			"data/cjfake_invalid_0_copy.json", "demo-town.city.json");

	static Stream<Arguments> fixtures() {
		return FIXTURES.stream().map((path) -> Arguments.of(path, "as is"));
	}

	static Stream<Arguments> mutations() {
		List<Arguments> all = new ArrayList<>();
		for (String path : MUTATED) {
			for (String mutation : List.of("float index", "unknown geometry type", "no lod", "unknown object type",
					"no object type", "boundaries one level deeper", "boundaries one level shallower",
					"unknown surface type", "text vertex", "two geometry types")) {
				all.add(Arguments.of(path, mutation));
			}
		}
		return all.stream();
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("fixtures")
	void sameMessagesOnFixtures(String path, String mutation) {
		assertSame(read(path));
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("mutations")
	void sameMessagesOnBrokenCopies(String path, String mutation) {
		ObjectNode city = read(path);
		mutate(city, mutation);
		assertSame(city);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("breaking")
	void brokenCopiesFailTheSchema(String mutation) {
		ObjectNode city = read("demo-town.city.json");
		mutate(city, mutation);
		assertThat(assertSame(city)).isNotEmpty();
	}

	static Stream<String> breaking() {
		return Stream.of("float index", "unknown geometry type", "unknown object type", "no object type",
				"boundaries one level deeper", "text vertex", "two geometry types");
	}

	private static List<String> assertSame(JsonNode city) {
		int version = version(city);
		JsonNode schema = "CityJSONFeature".equals(city.path("type").asString())
				? CityJsonSchemas.cityJsonFeature(version) : CityJsonSchemas.cityJson(version);
		List<String> stock = messages(CityJsonSchemas.compile(schema, version, false), city);
		List<String> verdictFirst = messages(CityJsonSchemas.compile(schema, version, true), city);
		assertThat(verdictFirst).isEqualTo(stock);
		return stock;
	}

	private static List<String> messages(Schema schema, JsonNode city) {
		List<String> lines = new ArrayList<>();
		for (Error error : schema.validate(city)) {
			lines.add(error.getMessage() + " [path:" + error.getInstanceLocation() + "]");
		}
		return lines;
	}

	private static void mutate(ObjectNode city, String mutation) {
		ObjectNode object = firstObject(city);
		ObjectNode geometry = firstGeometry(object);
		switch (mutation) {
			case "float index" -> firstLeaf((ArrayNode) geometry.get("boundaries"), (leaf) -> leaf.set(0, 1.5));
			case "unknown geometry type" -> geometry.put("type", "Banana");
			case "no lod" -> geometry.remove("lod");
			case "unknown object type" -> object.put("type", "Shed");
			case "no object type" -> object.remove("type");
			case "boundaries one level deeper" ->
				geometry.set("boundaries", Jsons.mapper().createArrayNode().add(geometry.get("boundaries")));
			case "boundaries one level shallower" -> geometry.set("boundaries", geometry.get("boundaries").get(0));
			case "unknown surface type" -> {
				JsonNode surfaces = geometry.path("semantics").path("surfaces");
				if (surfaces.isArray() && !surfaces.isEmpty()) {
					((ObjectNode) surfaces.get(0)).put("type", "Wall");
				}
			}
			case "text vertex" -> ((ArrayNode) city.get("vertices")).set(0, "x");
			case "two geometry types" -> geometry.put("type", "MultiSurface").put("lod", "1");
			default -> throw new IllegalArgumentException(mutation);
		}
	}

	private static ObjectNode firstObject(ObjectNode city) {
		JsonNode objects = city.get("CityObjects");
		for (JsonNode object : objects) {
			if (object.path("geometry").isArray() && !object.path("geometry").isEmpty()) {
				return (ObjectNode) object;
			}
		}
		throw new IllegalStateException("No CityObject with a geometry");
	}

	private static ObjectNode firstGeometry(ObjectNode object) {
		return (ObjectNode) object.get("geometry").get(0);
	}

	private static void firstLeaf(ArrayNode array, Consumer<ArrayNode> change) {
		if (array.isEmpty()) {
			return;
		}
		if (array.get(0).isArray()) {
			firstLeaf((ArrayNode) array.get(0), change);
			return;
		}
		change.accept(array);
	}

	private static int version(JsonNode city) {
		String version = city.path("version").asString();
		if ("1.1".equals(version)) {
			return 11;
		}
		if ("1.0".equals(version)) {
			return 10;
		}
		return 20;
	}

	private static ObjectNode read(String path) {
		try (InputStream in = VerdictFirstOneOfTest.class.getResourceAsStream("/" + path)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + path);
			}
			return (ObjectNode) Jsons.mapper().readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			throw new IllegalStateException(path, ex);
		}
	}

}
