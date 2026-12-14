package org.alexmond.tesseratools.cjseq;

import java.util.List;
import java.util.Random;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilterTest {

	@Test
	void boxAndRadiusUseTheHeaderTransformAndStrictEdges() {
		List<JsonNode> lines = sample();

		assertThat(ids(CityJsonSeq.filterBox(lines, 0, -1, 10, 1, Keep.MATCHING))).containsExactly("a");
		assertThat(ids(CityJsonSeq.filterBox(lines, 5, -1, 10, 1, Keep.MATCHING))).isEmpty();
		assertThat(ids(CityJsonSeq.filterRadius(lines, 0, 0, 5, Keep.MATCHING))).containsExactly("a");
		assertThat(ids(CityJsonSeq.filterRadius(lines, 0, 0, 4, Keep.MATCHING))).isEmpty();
		assertThat(ids(CityJsonSeq.filterRadius(lines, 0, 0, 5, Keep.OTHERS))).containsExactly("b");
	}

	@Test
	void typeFilterKeepsTheFeatureIdAndCanInvert() {
		List<JsonNode> lines = sample();

		assertThat(ids(CityJsonSeq.filterType(lines, "Road", Keep.MATCHING))).containsExactly("b");
		assertThat(ids(CityJsonSeq.filterType(lines, "Building", Keep.OTHERS))).containsExactly("b");
		assertThat(CityJsonSeq.filterType(lines, "Tunnel", Keep.MATCHING)).hasSize(1);
	}

	@Test
	void randomKeepsTheHeaderAndIsRepeatable() {
		List<JsonNode> lines = sample();
		List<String> first = ids(CityJsonSeq.filterRandom(lines, 2, new Random(1), Keep.MATCHING));
		List<String> second = ids(CityJsonSeq.filterRandom(lines, 2, new Random(1), Keep.MATCHING));

		assertThat(first).isEqualTo(second);
		assertThat(ids(CityJsonSeq.filterRandom(lines, 1, new Random(1), Keep.MATCHING))).containsExactly("a", "b");
		assertThat(ids(CityJsonSeq.filterRandom(lines, 1, new Random(1), Keep.OTHERS))).isEmpty();
		assertThat(CityJsonSeq.filterRandom(lines, 1, new Random(1), Keep.MATCHING).get(0).get("type").asString())
			.isEqualTo("CityJSON");
	}

	@Test
	void aFeatureWithNoVerticesDoesNotMatchABox() {
		List<JsonNode> lines = List.of(sample().get(0), feature("e", "Building", "[]", "[]"));
		assertThat(ids(CityJsonSeq.filterBox(lines, -1, -1, 1, 1, Keep.MATCHING))).isEmpty();
		assertThat(ids(CityJsonSeq.filterBox(lines, -1, -1, 1, 1, Keep.OTHERS))).containsExactly("e");
	}

	@Test
	void badRecordsAndBadArgumentsFail() {
		ObjectNode odd = Fixtures.json("""
				{"type":"Other"}
				""");
		assertThatThrownBy(() -> CityJsonSeq.filterType(List.of(odd), "Building", Keep.MATCHING))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.filterType(null, "Building", Keep.MATCHING))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.filterRandom(sample(), 0, new Random(1), Keep.MATCHING))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.filterBox(sample(), 0, 0, 1, 1, null))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void ndjsonSkipsBlankLinesAndRoundTrips() {
		String text = "\r\n" + CityJsonSeq.writeNdjson(sample()).replace("\n", "\r\n") + "\n";
		List<JsonNode> read = CityJsonSeq.readNdjson(text);
		assertThat(read).hasSize(3);
		assertThat(CityJsonSeq.writeNdjson(read)).isEqualTo(CityJsonSeq.writeNdjson(sample()));
		assertThatThrownBy(() -> CityJsonSeq.readNdjson("{")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Line 1");
		assertThatThrownBy(() -> CityJsonSeq.readNdjson("1")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Line 1");
		assertThatThrownBy(() -> CityJsonSeq.readNdjson(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CityJsonSeq.writeNdjson(null)).isInstanceOf(IllegalArgumentException.class);
	}

	private static List<String> ids(List<JsonNode> lines) {
		return lines.stream()
			.filter((line) -> "CityJSONFeature".equals(line.get("type").asString()))
			.map((line) -> line.get("id").asString())
			.toList();
	}

	private static List<JsonNode> sample() {
		ObjectNode header = Fixtures
			.json("""
					{"type":"CityJSON","version":"2.0","transform":{"scale":[1,1,1],"translate":[0,0,0]},"CityObjects":{},"vertices":[]}
					""");
		return List.of(header, feature("a", "Building", "[[0,0,0],[10,0,0]]", "[0,1]"),
				feature("b", "Road", "[[30,0,0]]", "[0]"));
	}

	private static ObjectNode feature(String id, String type, String vertices, String boundaries) {
		return Fixtures
			.json("""
					{"type":"CityJSONFeature","id":"%s","CityObjects":{"%s":{"type":"%s","geometry":[{"type":"MultiPoint","boundaries":%s}]}},"vertices":%s}
					"""
				.formatted(id, id, type, boundaries, vertices));
	}

}
