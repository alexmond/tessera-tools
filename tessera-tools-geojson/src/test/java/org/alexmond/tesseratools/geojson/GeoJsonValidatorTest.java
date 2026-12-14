package org.alexmond.tesseratools.geojson;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeoJsonValidatorTest {

	@Test
	void acceptsAPoint() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[10,20]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.hasWarnings()).isFalse();
	}

	@Test
	void acceptsACounterClockwisePolygonWithAClockwiseHole() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[
				  [[0,0],[10,0],[10,10],[0,10],[0,0]],
				  [[2,2],[2,4],[4,4],[4,2],[2,2]]
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getIssues()).isEmpty();
	}

	@Test
	void warnsWhenTheExteriorRingIsClockwise() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0],[0,1],[1,1],[1,0],[0,0]]]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.hasWarnings()).isTrue();
		assertThat(codes(report)).contains("winding");
	}

	@Test
	void warnsWhenAHoleIsCounterClockwise() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[
				  [[0,0],[10,0],[10,10],[0,10],[0,0]],
				  [[2,2],[4,2],[4,4],[2,4],[2,2]]
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).contains("winding");
	}

	@Test
	void rejectsAnOpenRing() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,1]]]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("ring");
	}

	@Test
	void rejectsALatitudeOutsideTheRange() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[0,91]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("position");
	}

	@Test
	void rejectsALongitudeOutsideTheRange() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[181,0]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(report.getErrors()).extracting(GeoJsonIssue::getCode).contains("position");
	}

	@Test
	void rejectsASelfIntersectingRing() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0],[1,1],[0,1],[1,0],[0,0]]]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("self-intersection");
	}

	@Test
	void rejectsAHoleOutsideTheShell() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[
				  [[0,0],[10,0],[10,10],[0,10],[0,0]],
				  [[20,20],[20,21],[21,21],[21,20],[20,20]]
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("hole-outside");
	}

	@Test
	void rejectsOverlappingMultiPolygonParts() {
		GeoJsonReport report = check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[0,0],[2,0],[2,2],[0,2],[0,0]]],
				  [[[1,1],[3,1],[3,3],[1,3],[1,1]]]
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).containsAnyOf("overlapping-parts", "self-intersection", "topology");
	}

	@Test
	void rejectsAPositionOutsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[5,2],"bbox":[0,0,3,4]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void acceptsAPositionInsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[1,2],"bbox":[0,0,3,4]}
				""");
		assertThat(report.isValid()).isTrue();
	}

	@Test
	void rejectsAShortBboxOnAThreeDimensionalPosition() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[0,0,5],"bbox":[0,0,0,0]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void rejectsAnAltitudeOutsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[0,0,5],"bbox":[0,0,0,1,1,4]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void acceptsAnAltitudeInsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[0,0,5],"bbox":[0,0,0,1,1,6]}
				""");
		assertThat(report.isValid()).isTrue();
	}

	@Test
	void rejectsAFeatureGeometryOutsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Feature","properties":{},"bbox":[0,0,1,1],
				 "geometry":{"type":"Point","coordinates":[5,5]}}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void rejectsAFeatureCollectionMemberOutsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"FeatureCollection","bbox":[0,0,1,1],"features":[
				  {"type":"Feature","properties":{},
				   "geometry":{"type":"Point","coordinates":[5,5]}}
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void rejectsAGeometryCollectionMemberOutsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","bbox":[0,0,1,1],"geometries":[
				  {"type":"Point","coordinates":[5,5]}
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void rejectsARingThatClosesInPlanButNotInAltitude() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0,1],[1,0,1],[1,1,1],[0,1,1],[0,0,2]]]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("ring");
	}

	@Test
	void warnsOnARepeatedPolygonVertex() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,0],[1,1],[0,1],[0,0]]]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).contains("duplicate-vertex");
	}

	@Test
	void warnsAboutACrsMemberButNotAPropertyOfThatName() {
		GeoJsonReport report = check("""
				{"type":"Feature","crs":{"type":"name"},"properties":{"crs":"kept"},
				 "geometry":{"type":"Point","coordinates":[0,0]}}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getWarnings()).hasSize(1);
		assertThat(report.getWarnings().get(0).getCode()).isEqualTo("crs");
		assertThat(report.getWarnings().get(0).getPath()).isEqualTo("/crs");
	}

	@Test
	void warnsWhenAnEdgeCrossesTheAntimeridian() {
		GeoJsonReport report = check("""
				{"type":"LineString","coordinates":[[170,0],[-170,0]]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).contains("antimeridian");
	}

	@Test
	void warnsWhenARingHasNoArea() {
		GeoJsonReport report = check("""
				{"type":"Polygon","coordinates":[[[0,0],[1,0],[2,0],[0,0]]]}
				""");
		assertThat(codes(report)).contains("zero-area");
	}

	@Test
	void rejectsBrokenJson() {
		GeoJsonReport report = check("{");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("json-syntax");
	}

	@Test
	void rejectsAJsonArray() {
		GeoJsonReport report = check("[1]");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("json-syntax");
	}

	@Test
	void warnsOnAnEmptyNestedGeometryCollection() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[]}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).contains("nested-collection");
	}

	@Test
	void acceptsAFeatureWithNoGeometry() {
		GeoJsonReport report = check("""
				{"type":"Feature","properties":null,"geometry":null}
				""");
		assertThat(report.isValid()).isTrue();
	}

	@Test
	void acceptsAGeometryCollection() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"Point","coordinates":[0,0]},
				  {"type":"LineString","coordinates":[[0,0],[1,1]]}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getIssues()).isEmpty();
	}

	@Test
	void rejectsMixedPositionLengths() {
		GeoJsonReport report = check("""
				{"type":"LineString","coordinates":[[0,0],[1,1,5]]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(report.getErrors()).extracting(GeoJsonIssue::getCode).containsExactly("dimension");
		assertThat(report.getErrors().get(0).getPath()).isEqualTo("/coordinates/1");
	}

	@Test
	void acceptsALineWhosePositionsShareALength() {
		GeoJsonReport report = check("""
				{"type":"LineString","coordinates":[[0,0,1],[1,1,2]]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getIssues()).isEmpty();
	}

	@Test
	void acceptsDifferentLengthsInSeparateGeometries() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"Point","coordinates":[0,0]},
				  {"type":"Point","coordinates":[1,1,2]}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).doesNotContain("dimension");
	}

	@Test
	void acceptsAPositionInsideAnAntimeridianBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[179,-18],"bbox":[177,-20,-178,-16]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getIssues()).isEmpty();
	}

	@Test
	void acceptsAPositionWestOfTheAntimeridianInsideTheBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[-179,-18],"bbox":[177,-20,-178,-16]}
				""");
		assertThat(report.isValid()).isTrue();
	}

	@Test
	void rejectsAPositionInTheGapOfAnAntimeridianBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[0,-18],"bbox":[177,-20,-178,-16]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void rejectsALatitudeOutsideAnAntimeridianBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[179,0],"bbox":[177,-20,-178,-16]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void doesNotTreatAReversedLatitudeAsAWrap() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[179,0],"bbox":[177,10,-178,-16]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void acceptsAnAltitudeInsideAnAntimeridianBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[179,-18,5],"bbox":[177,-20,0,-178,-16,10]}
				""");
		assertThat(report.isValid()).isTrue();
	}

	@Test
	void rejectsAnAltitudeOutsideAnAntimeridianBbox() {
		GeoJsonReport report = check("""
				{"type":"Point","coordinates":[179,-18,11],"bbox":[177,-20,0,-178,-16,10]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("bbox");
	}

	@Test
	void warnsWhenAFeatureIdIsRepeated() {
		GeoJsonReport report = check("""
				{"type":"FeatureCollection","features":[
				  {"type":"Feature","id":"a","properties":{},
				   "geometry":{"type":"Point","coordinates":[0,0]}},
				  {"type":"Feature","id":"a","properties":{},
				   "geometry":{"type":"Point","coordinates":[1,1]}}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getWarnings()).hasSize(1);
		assertThat(report.getWarnings().get(0).getCode()).isEqualTo("duplicate-id");
		assertThat(report.getWarnings().get(0).getPath()).isEqualTo("/features/1/id");
	}

	@Test
	void warnsWhenANumericFeatureIdIsRepeated() {
		GeoJsonReport report = check("""
				{"type":"FeatureCollection","features":[
				  {"type":"Feature","id":1,"properties":{},
				   "geometry":{"type":"Point","coordinates":[0,0]}},
				  {"type":"Feature","id":1.0,"properties":{},
				   "geometry":{"type":"Point","coordinates":[1,1]}}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).contains("duplicate-id");
	}

	@Test
	void acceptsAStringIdAndANumberIdWithTheSameDigits() {
		GeoJsonReport report = check("""
				{"type":"FeatureCollection","features":[
				  {"type":"Feature","id":"1","properties":{},
				   "geometry":{"type":"Point","coordinates":[0,0]}},
				  {"type":"Feature","id":1,"properties":{},
				   "geometry":{"type":"Point","coordinates":[1,1]}}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).doesNotContain("duplicate-id");
	}

	@Test
	void acceptsFeaturesWithNoId() {
		GeoJsonReport report = check("""
				{"type":"FeatureCollection","features":[
				  {"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[0,0]}},
				  {"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[1,1]}}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getIssues()).isEmpty();
	}

	@Test
	void warnsWhenAGeometryCollectionIsNested() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[
				    {"type":"Point","coordinates":[0,0]}
				  ]}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getWarnings()).hasSize(1);
		assertThat(report.getWarnings().get(0).getCode()).isEqualTo("nested-collection");
		assertThat(report.getWarnings().get(0).getPath()).isEqualTo("/geometries/0");
	}

	@Test
	void warnsOnceForEachNestedGeometryCollection() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[
				    {"type":"GeometryCollection","geometries":[
				      {"type":"Point","coordinates":[1,2]}
				    ]}
				  ]}
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(report.getWarnings()).extracting(GeoJsonIssue::getPath)
			.containsExactly("/geometries/0", "/geometries/0/geometries/0");
	}

	@Test
	void rejectsABadPositionInsideANestedGeometryCollection() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[
				    {"type":"Point","coordinates":[0,91]}
				  ]}
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("nested-collection", "position");
	}

	@Test
	void rejectsANonGeometryInsideANestedGeometryCollection() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[
				    {"type":"Feature","properties":{},"geometry":null}
				  ]}
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("schema");
	}

	private static GeoJsonReport check(String json) {
		return GeoJsonValidator.fromString(json).validate();
	}

	private static java.util.List<String> codes(GeoJsonReport report) {
		return report.getIssues().stream().map(GeoJsonIssue::getCode).toList();
	}

}
