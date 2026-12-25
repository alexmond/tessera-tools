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
	void warnsWhenPartsShareAnEdge() {
		GeoJsonReport report = parts("14.0000000", "14.0000100", "14.0000100", "14.0000200");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).containsExactly("parts-touch");
	}

	@Test
	void warnsWhenPartsOverlapByOneStepOfTheSeventhDecimal() {
		GeoJsonReport report = parts("14.0000000", "14.0000101", "14.0000100", "14.0000200");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).containsExactly("parts-touch");
	}

	@Test
	void rejectsPartsThatOverlapByMoreThanOneStep() {
		GeoJsonReport report = parts("14.0000000", "14.0000102", "14.0000100", "14.0000200");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).doesNotContain("parts-touch").containsAnyOf("self-intersection", "overlapping-parts");
	}

	/**
	 * A slanted edge moved by one step in each direction: the strip is wider than one
	 * step across, but no point moved more than one step in longitude or latitude.
	 */
	@Test
	void oneStepCountsInEachDirection() {
		assertThat(codes(slanted(1))).containsExactly("parts-touch");
		assertThat(slanted(1).isValid()).isTrue();
		assertThat(slanted(2).isValid()).isFalse();
	}

	@Test
	void aThinOverlapThatTurnsACornerIsStillThin() {
		GeoJsonReport report = check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[14.0000000,40.0000000],[14.0000101,40.0000000],[14.0000101,40.0000101],[14.0000000,40.0000101],
				    [14.0000000,40.0000000]]],
				  [[[14.0000100,40.0000000],[14.0000200,40.0000000],[14.0000200,40.0000200],[14.0000000,40.0000200],
				    [14.0000000,40.0000100],[14.0000100,40.0000100],[14.0000100,40.0000000]]]
				]}
				""");
		assertThat(report.isValid()).isTrue();
		assertThat(codes(report)).containsExactly("parts-touch");
	}

	@Test
	void rejectsThePartsWhenOnlyOnePairOverlaps() {
		GeoJsonReport report = check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[0,0],[1,0],[1,1],[0,1],[0,0]]],
				  [[[1,0],[2,0],[2,1],[1,1],[1,0]]],
				  [[[1.5,0],[3,0],[3,1],[1.5,1],[1.5,0]]]
				]}
				""");
		assertThat(report.isValid()).isFalse();
	}

	@Test
	void rejectsTheSamePartTwice() {
		GeoJsonReport report = check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[0,0],[1,0],[1,1],[0,1],[0,0]]],
				  [[[0,0],[1,0],[1,1],[0,1],[0,0]]]
				]}
				""");
		assertThat(report.isValid()).isFalse();
	}

	@Test
	void aRingThatCrossesItselfStaysAnErrorBesidePartsThatTouch() {
		GeoJsonReport report = check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[0,0],[1,0],[1,1],[0,1],[0,0]]],
				  [[[1,0],[2,0],[2,1],[1,1],[1,0]]],
				  [[[5,0],[6,1],[5,1],[6,0],[5,0]]]
				]}
				""");
		assertThat(report.isValid()).isFalse();
		assertThat(codes(report)).contains("self-intersection");
	}

	/**
	 * Two rectangles side by side, given by their west and east longitudes.
	 */
	private static GeoJsonReport parts(String west1, String east1, String west2, String east2) {
		String ring = "[[[%1$s,40.0],[%2$s,40.0],[%2$s,40.00001],[%1$s,40.00001],[%1$s,40.0]]]";
		return check("{\"type\":\"MultiPolygon\",\"coordinates\":[" + ring.formatted(west1, east1) + ","
				+ ring.formatted(west2, east2) + "]}");
	}

	private static GeoJsonReport slanted(int steps) {
		return check("""
				{"type":"MultiPolygon","coordinates":[
				  [[[14.0000000,40.0000000],[14.000010%1$d,39.999989%2$d],[14.000020%1$d,39.999999%2$d],
				    [14.0000100,40.0000100],[14.0000000,40.0000000]]],
				  [[[14.0000100,39.9999900],[14.0000200,39.9999800],[14.0000300,39.9999900],[14.0000200,40.0000000],
				    [14.0000100,39.9999900]]]
				]}
				""".formatted(steps, 10 - steps));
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
