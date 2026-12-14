package org.alexmond.tesseratools.cjval;

import java.util.List;

import org.alexmond.tesseratools.common.CheckResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CjChecksTest {

	@Test
	void brokenJsonFailsAndLeavesSchemaUnchecked() {
		CheckResult result = CjChecks.file("broken.json", List.of()).check("{");
		assertThat(result.getName()).isEqualTo("cjval");
		assertThat(result.isValid()).isFalse();
		assertThat(result.notChecked()).contains("schema");
		assertThat(result.getFindings().get(0).getCode()).isEqualTo("json_syntax");
	}

}
