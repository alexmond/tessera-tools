package org.alexmond.tesseratools.geometry;

import org.alexmond.tesseratools.common.CheckResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeometryChecksTest {

	@Test
	void openCubeIsAShellFinding() {
		String open = "[[[0,3,2,1]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]";
		CheckResult result = GeometryChecks.file().check(Cities.solid(open));
		assertThat(result.getName()).isEqualTo("geometry");
		assertThat(result.isValid()).isFalse();
		assertThat(result.getFindings().get(0).getCode()).isEqualTo("302");
		assertThat(result.notChecked()).contains("601");
	}

}
