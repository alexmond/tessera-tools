package org.alexmond.tesseratools.cjseq;

import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatTest {

	@Test
	void documentOrderKeepsTheWholeChildTreeAndDropsUnusedVertices() {
		ObjectNode city = tree();
		ObjectNode snapshot = city.deepCopy();
		List<JsonNode> lines = CityJsonSeq.cat(city);

		assertThat(lines).hasSize(3);
		assertThat(lines.get(0).get("CityObjects")).isEmpty();
		assertThat(lines.get(0).get("vertices")).isEmpty();
		assertThat(lines.get(0).get("extensions").get("tessera").get("url").asString())
			.isEqualTo("https://example.test/tessera");
		assertThat(lines.get(1).get("id").asString()).isEqualTo("b");
		assertThat(lines.get(1).get("CityObjects").size()).isEqualTo(3);
		assertThat(lines.get(1).at("/CityObjects/i/geometry/0/boundaries/0").asInt()).isEqualTo(2);
		assertThat(lines.get(1).get("vertices")).hasSize(3);
		assertThat(lines.get(1).at("/CityObjects/b/attributes/+note").asString()).isEqualTo("keep");
		assertThat(lines.get(2).get("id").asString()).isEqualTo("a");
		assertThat(city).isEqualTo(snapshot);
	}

	@Test
	void lexicographicalOrderSortsTopLevelIds() {
		List<JsonNode> lines = CityJsonSeq.cat(tree(), FeatureOrder.LEXICOGRAPHICAL);

		assertThat(lines.get(1).get("id").asString()).isEqualTo("a");
		assertThat(lines.get(2).get("id").asString()).isEqualTo("b");
	}

	@Test
	void version11IsAcceptedAndOtherVersionsAreRejected() {
		ObjectNode city = Fixtures.json("""
				{"type":"CityJSON","version":"1.1","CityObjects":{},"vertices":[]}
				""");
		assertThat(CityJsonSeq.cat(city)).hasSize(1);

		city.put("version", "1.0");
		assertThatThrownBy(() -> CityJsonSeq.cat(city)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("1.0");
		assertThatThrownBy(() -> CityJsonSeq.cat(Fixtures.parse("[]"))).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.cat(tree(), null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void missingChildAndBadVertexIndexFail() {
		ObjectNode missing = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","CityObjects":{"b":{"type":"Building","children":["gone"]}},"vertices":[]}
					""");
		assertThatThrownBy(() -> CityJsonSeq.cat(missing)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("gone");

		ObjectNode bad = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","CityObjects":{"b":{"type":"Building","geometry":[{"type":"MultiPoint","boundaries":[5]}]}},"vertices":[[0,0,0]]}
					""");
		assertThatThrownBy(() -> CityJsonSeq.cat(bad)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("5");
	}

	@Test
	void aCycleDoesNotRepeatTheCityObject() {
		ObjectNode city = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","CityObjects":{"b":{"type":"Building","children":["b"]}},"vertices":[]}
					""");
		JsonNode feature = CityJsonSeq.cat(city).get(1);
		assertThat(feature.get("CityObjects").size()).isEqualTo(1);
	}

	@Test
	void materialsTexturesAndTemplatesAreSlicedOntoTheRightLine() {
		List<JsonNode> lines = CityJsonSeq.cat(appearanceCity());
		JsonNode header = lines.get(0);
		JsonNode instance = lines.get(1);
		JsonNode surface = lines.get(2);

		assertThat(header.at("/geometry-templates/templates/0/boundaries/0").asInt()).isEqualTo(0);
		assertThat(header.at("/geometry-templates/templates/0/material/theme/value").asInt()).isZero();
		assertThat(header.at("/appearance/materials/0/name").asString()).isEqualTo("b");
		assertThat(instance.get("id").asString()).isEqualTo("g");
		assertThat(instance.at("/CityObjects/g/geometry/0/boundaries/0").asInt()).isZero();
		assertThat(instance.at("/CityObjects/g/geometry/0/template").asInt()).isZero();
		assertThat(instance.get("vertices").get(0).get(0).asInt()).isEqualTo(5);
		assertThat(instance.has("geometry-templates")).isFalse();
		assertThat(surface.at("/appearance/materials/0/name").asString()).isEqualTo("wall");
		assertThat(surface.at("/CityObjects/s/geometry/0/material/theme/value").asInt()).isZero();
		assertThat(surface.at("/CityObjects/s/geometry/0/material/theme/values/1").isNull()).isTrue();
		assertThat(surface.at("/CityObjects/s/geometry/0/texture/theme/values/0/0/0").asInt()).isZero();
		assertThat(surface.at("/CityObjects/s/geometry/0/texture/theme/values/0/0/1").asInt()).isZero();
		assertThat(surface.at("/appearance/textures/0/image").asString()).isEqualTo("b.png");
		assertThat(surface.at("/appearance/vertices-texture").size()).isEqualTo(3);
		assertThat(surface.at("/appearance/default-theme-material").asString()).isEqualTo("roof");
	}

	@Test
	void multiSolidIndexesAreCompacted() {
		ObjectNode city = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","CityObjects":{"m":{"type":"Building","geometry":[{"type":"MultiSolid","boundaries":[[[[[2,5,2,5]]]]]}]}},"vertices":[[0,0,0],[1,0,0],[2,0,0],[3,0,0],[4,0,0],[5,0,0]]}
					""");
		JsonNode feature = CityJsonSeq.cat(city).get(1);
		assertThat(feature.at("/CityObjects/m/geometry/0/boundaries/0/0/0/0/0").asInt()).isZero();
		assertThat(feature.at("/CityObjects/m/geometry/0/boundaries/0/0/0/0/1").asInt()).isEqualTo(1);
		assertThat(feature.get("vertices")).hasSize(2);
		assertThat(feature.get("vertices").get(1).get(0).asInt()).isEqualTo(5);
	}

	private static ObjectNode tree() {
		return Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","transform":{"scale":[1,1,1],"translate":[0,0,0]},
					"extensions":{"tessera":{"url":"https://example.test/tessera"}},
					"CityObjects":{
					  "b":{"type":"Building","children":["p"],"attributes":{"+note":"keep"},"geometry":[{"type":"MultiPoint","boundaries":[0]}]},
					  "p":{"type":"BuildingPart","parents":["b"],"children":["i"],"geometry":[{"type":"MultiPoint","boundaries":[1]}]},
					  "i":{"type":"BuildingInstallation","parents":["p"],"geometry":[{"type":"MultiPoint","boundaries":[2]}]},
					  "a":{"type":"Road","geometry":[{"type":"MultiPoint","boundaries":[3]}]}
					},
					"vertices":[[1,0,0],[2,0,0],[3,0,0],[4,0,0],[9,9,9]]}
					""");
	}

	private static ObjectNode appearanceCity() {
		return Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0",
					"appearance":{"default-theme-material":"roof","materials":[{"name":"roof"},{"name":"wall"},{"name":"b"}],
					  "textures":[{"image":"a.png"},{"image":"b.png"}],
					  "vertices-texture":[[0,0],[1,0],[1,1],[0,1],[0.5,0.5]]},
					"geometry-templates":{"templates":[{"type":"MultiPoint","boundaries":[0],"material":{"theme":{"value":2}}}],"vertices-templates":[[0,0,0]]},
					"CityObjects":{
					  "g":{"type":"GenericCityObject","geometry":[{"type":"GeometryInstance","template":0,"boundaries":[1]}]},
					  "s":{"type":"Building","geometry":[{"type":"MultiSurface","boundaries":[[[0,1,2,0]]],
					    "material":{"theme":{"value":1,"values":[1,null]}},
					    "texture":{"theme":{"values":[[[1,4,3,2]]]}}}]}
					},
					"vertices":[[0,0,0],[5,0,0],[6,0,0]]}
					""");
	}

}
