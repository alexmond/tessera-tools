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
	void rejectsANestedGeometryCollectionBySchema() {
		GeoJsonReport report = check("""
				{"type":"GeometryCollection","geometries":[
				  {"type":"GeometryCollection","geometries":[]}
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("schema");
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
	}

	private static GeoJsonReport check(String json) {
		return GeoJsonValidator.fromString(json).validate();
	}

	private static java.util.List<String> codes(GeoJsonReport report) {
		return report.getIssues().stream().map(GeoJsonIssue::getCode).toList();
	}

}
