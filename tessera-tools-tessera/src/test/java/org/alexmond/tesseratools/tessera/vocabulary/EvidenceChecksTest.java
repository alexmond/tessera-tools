package org.alexmond.tesseratools.tessera.vocabulary;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The evidence-only check on small files.
 */
class EvidenceChecksTest {

	@Test
	void aCityJsonFileMayCarryOnlyTheEvidenceNames() {
		String city = """
				{"type":"CityJSON","version":"2.0","+sources":{},"+census":{},
				 "CityObjects":{"b":{"type":"Building","attributes":{"name":"x","+assessment":{},"+dating":{},
				 "+roof":"flat"}}},"vertices":[]}
				""";
		List<Finding> findings = EvidenceChecks.cityJson().check(city).getFindings();
		assertThat(findings).extracting(Finding::getCode, Finding::getPath)
			.containsExactly(tuple(EvidenceChecks.BEYOND, ""), tuple(EvidenceChecks.BEYOND, "b"));
		assertThat(findings.get(0).getMessage()).contains("+census");
		assertThat(findings.get(1).getMessage()).contains("+roof");
	}

	@Test
	void aGeoJsonSchemaWithoutFacetNamesLeavesTheFacetRuleNotChecked() {
		String schema = """
				{"$schema":"http://json-schema.org/draft-07/schema#","$id":"https://example.org/evidence.json",
				 "type":"object","required":["features"]}
				""";
		CheckResult result = EvidenceChecks.geoJson(schema)
			.check("{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"geometry\":null,"
					+ "\"properties\":{\"assessment\":{\"anything\":{}}}}]}");
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).containsExactly(VocabularyChecks.FACET);
		assertThat(EvidenceChecks.geoJson(schema).check("{\"type\":\"FeatureCollection\"}").getFindings())
			.extracting(Finding::getCode)
			.containsExactly(EvidenceChecks.SCHEMA);
	}

	@Test
	void aSchemaThatIsNotAnObjectIsRefused() {
		assertThatThrownBy(() -> EvidenceChecks.geoJson("[]")).isInstanceOf(IllegalArgumentException.class);
	}

}
