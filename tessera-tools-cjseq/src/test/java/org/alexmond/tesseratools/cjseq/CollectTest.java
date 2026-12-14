package org.alexmond.tesseratools.cjseq;

import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CollectTest {

	@Test
	void roundTripKeepsWorldCoordinatesAndSlicedAppearance() {
		ObjectNode city = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","transform":{"scale":[0.5,0.5,1],"translate":[10,20,0]},
					"CityObjects":{
					  "a":{"type":"Building","children":["b"],"geometry":[{"type":"MultiPoint","boundaries":[0,1]}],"attributes":{"note":"keep"}},
					  "b":{"type":"BuildingPart","parents":["a"],"geometry":[{"type":"MultiPoint","boundaries":[1]}]}
					},
					"vertices":[[4,0,0],[10,2,0],[99,99,99]]}
					""");
		ObjectNode collected = CityJsonSeq.collect(CityJsonSeq.cat(city));

		assertThat(world(collected, "a", 0, 0)).isEqualTo(12.0);
		assertThat(world(collected, "a", 1, 1)).isEqualTo(21.0);
		assertThat(collected.at("/CityObjects/b/parents/0").asString()).isEqualTo("a");
		assertThat(collected.at("/CityObjects/a/attributes/note").asString()).isEqualTo("keep");
		assertThat(collected.get("vertices").toString()).doesNotContain("99");
	}

	@Test
	void duplicateVerticesMergeAndTheOriginShiftUpdatesTranslate() {
		List<JsonNode> lines = List.of(header(0), feature("a", "[[1,2,3],[1,2,3]]", "[0,1]"));
		ObjectNode collected = CityJsonSeq.collect(lines);

		assertThat(collected.get("vertices")).hasSize(1);
		assertThat(collected.get("vertices").get(0).get(0).asInt()).isZero();
		assertThat(collected.at("/CityObjects/a/geometry/0/boundaries/0").asInt()).isZero();
		assertThat(collected.at("/CityObjects/a/geometry/0/boundaries/1").asInt()).isZero();
		assertThat(collected.at("/transform/translate/0").asDouble()).isEqualTo(1.0);
		assertThat(collected.at("/transform/translate/1").asDouble()).isEqualTo(2.0);
		assertThat(collected.at("/transform/translate/2").asDouble()).isEqualTo(3.0);
	}

	@Test
	void aLaterHeaderCorrectsVerticesAndRefreshesTheExtent() {
		List<JsonNode> lines = List.of(header(0), feature("a", "[[10,0,0]]", "[0]"), header(100),
				feature("b", "[[5,0,0]]", "[0]"));
		ObjectNode collected = CityJsonSeq.collect(lines);

		assertThat(collected.at("/transform/translate/0").asDouble()).isEqualTo(10.0);
		assertThat(collected.get("vertices").get(0).get(0).asInt()).isZero();
		assertThat(collected.get("vertices").get(1).get(0).asInt()).isEqualTo(95);
		assertThat(collected.at("/metadata/geographicalExtent/0").asDouble()).isEqualTo(10.0);
		assertThat(collected.at("/metadata/geographicalExtent/3").asDouble()).isEqualTo(105.0);
	}

	@Test
	void theSameMaterialIsStoredOnce() {
		ObjectNode first = feature("a", "[[0,0,0]]", "[0]");
		first.set("appearance", Fixtures.parse("""
				{"materials":[{"name":"wall"}]}
				"""));
		((ObjectNode) first.at("/CityObjects/a/geometry/0")).set("material", Fixtures.parse("""
				{"theme":{"value":0}}
				"""));
		ObjectNode second = first.deepCopy();
		second.put("id", "b");
		ObjectNode objects = Fixtures
			.json("""
					{"b":{"type":"Building","geometry":[{"type":"MultiPoint","boundaries":[0],"material":{"theme":{"value":0}}}]}}
					""");
		second.set("CityObjects", objects);
		second.set("vertices", Fixtures.parse("""
				[[3,0,0]]
				"""));
		ObjectNode collected = CityJsonSeq.collect(List.of(header(0), first, second));

		assertThat(collected.at("/appearance/materials")).hasSize(1);
		assertThat(collected.at("/CityObjects/b/geometry/0/material/theme/value").asInt()).isZero();
	}

	@Test
	void anEmptyStreamAndAFeatureBeforeTheHeaderFail() {
		assertThatThrownBy(() -> CityJsonSeq.collect(List.of())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.collect(List.of(feature("a", "[[0,0,0]]", "[0]"))))
			.isInstanceOf(IllegalArgumentException.class);
		ObjectNode header = header(0);
		header.set("vertices", Fixtures.json("""
				{}
				"""));
		assertThatThrownBy(() -> CityJsonSeq.collect(List.of(header))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void anExtentOnAHeaderWithNoFeaturesIsLeftAlone() {
		ObjectNode collected = CityJsonSeq.collect(List.of(header(0)));
		assertThat(collected.at("/metadata/geographicalExtent/0").asDouble()).isZero();
		assertThat(collected.get("vertices")).isEmpty();
	}

	@Test
	void aZeroScaleCorrectionIsRejected() {
		ObjectNode base = header(0);
		base.set("transform", Fixtures.parse("""
				{"scale":[0,1,1],"translate":[0,0,0]}
				"""));
		List<JsonNode> lines = List.of(base, header(1), feature("a", "[[1,0,0]]", "[0]"));
		assertThatThrownBy(() -> CityJsonSeq.collect(lines)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("scale");
	}

	private static double world(ObjectNode city, String id, int boundary, int axis) {
		int index = city.at("/CityObjects/" + id + "/geometry/0/boundaries/" + boundary).asInt();
		double local = city.get("vertices").get(index).get(axis).asDouble();
		double scale = city.at("/transform/scale/" + axis).asDouble();
		double translate = city.at("/transform/translate/" + axis).asDouble();
		return (local * scale) + translate;
	}

	private static ObjectNode header(double translateX) {
		ObjectNode header = Fixtures.json("""
				{"type":"CityJSON","version":"2.0","CityObjects":{},"vertices":[],
				"metadata":{"geographicalExtent":[0,0,0,1,1,1]}}
				""");
		header.set("transform", Fixtures.json("""
				{"scale":[1,1,1],"translate":[%s,0,0]}
				""".formatted(translateX)));
		return header;
	}

	private static ObjectNode feature(String id, String vertices, String boundaries) {
		return Fixtures
			.json("""
					{"type":"CityJSONFeature","id":"%s","CityObjects":{"%s":{"type":"Building","geometry":[{"type":"MultiPoint","boundaries":%s}]}},"vertices":%s}
					"""
				.formatted(id, id, boundaries, vertices));
	}

}
