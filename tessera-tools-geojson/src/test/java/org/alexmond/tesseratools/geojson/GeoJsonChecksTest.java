package org.alexmond.tesseratools.geojson;

import org.alexmond.tesseratools.common.CheckResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeoJsonChecksTest {

	@Test
	void aBadLatitudeIsAnErrorFinding() {
		CheckResult result = GeoJsonChecks.file().check("{\"type\":\"Point\",\"coordinates\":[0,91]}");
		assertThat(result.getName()).isEqualTo("geojson");
		assertThat(result.isValid()).isFalse();
		assertThat(result.getFindings().get(0).getCode()).isEqualTo("position");
		assertThat(result.getFindings().get(0).isWarning()).isFalse();
	}

}
