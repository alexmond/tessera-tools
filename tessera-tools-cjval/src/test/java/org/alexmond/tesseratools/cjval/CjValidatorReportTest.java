package org.alexmond.tesseratools.cjval;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Covers the report and the accessors the Rust tests do not call.
 */
class CjValidatorReportTest {

	@Test
	void reportForMinimalCity() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/minimal.json"));
		assertThat(validator.isCityJson()).isTrue();
		assertThat(validator.isEmptyCityJson()).isTrue();
		assertThat(validator.isCityJsonFeature()).isFalse();
		assertThat(validator.getInputCityJsonVersion()).isEqualTo(11);
		assertThat(validator.getCityJsonSchemaVersion()).isEqualTo("1.1.3");
		assertThat(validator.getCjseqFeatureId()).isEmpty();
		assertThat(validator.getExtensionUrls()).isNull();
		assertThat(validator.isValid()).isTrue();

		CjReport report = validator.getReport("minimal.json");
		assertThat(report.getType()).isEqualTo("cjval_report");
		assertThat(report.getCjvalVersion()).isEqualTo(CjValidator.LIBRARY_VERSION);
		assertThat(report.getFile()).isEqualTo("minimal.json");
		assertThat(report.isValid()).isTrue();
		assertThat(report.hasWarnings()).isFalse();
		assertThat(report.getTimestamp()).contains("T");
		assertThat(report.getChecks().getErrors()).containsKey("schema");
		assertThat(report.getChecks().getErrors().get("schema").status()).isTrue();
		assertThat(report.getChecks().getWarnings()).containsKey("duplicate_vertices");
	}

	@Test
	void unrunCheckStaysNullInTheReport() {
		CjReport report = CjValidator.fromString("{").getReport("broken.json");
		assertThat(report.getChecks().getErrors().get("json_syntax").status()).isFalse();
		assertThat(report.getChecks().getErrors().get("schema").status()).isNull();
	}

	@Test
	void version10SchemaLabel() {
		CjValidator validator = CjValidator.fromString("""
				{"type":"CityJSON","version":"1.0","CityObjects":{},"vertices":[]}
				""");
		assertThat(validator.getInputCityJsonVersion()).isEqualTo(10);
		assertThat(validator.getCityJsonSchemaVersion()).isEqualTo("1.0.3");
	}

	@Test
	void extensionUrlsAndFeatureId() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/ext-11.json"));
		assertThat(validator.getExtensionUrls()).containsEntry("Generic",
				"https://www.cityjson.org/extensions/download/generic.ext.json");
		validator.readFeature(Cases.text("cases/feature-2.json"));
		assertThat(validator.isCityJsonFeature()).isTrue();
		assertThat(validator.getCjseqFeatureId()).isEqualTo("id-1");
	}

	@Test
	void duplicateVerticesAreWarnings() {
		CjReport report = CjValidator.fromString(Cases.text("cases/duplicate-vertices.json")).getReport("dup.json");
		assertThat(report.isValid()).isTrue();
		assertThat(report.hasWarnings()).isTrue();
	}

	@Test
	void rejectsBadExtensionAndFeature() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/minimal.json"));
		assertThatThrownBy(() -> validator.addExtension("{")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> validator.readFeature("{\"type\":\"CityJSON\"}"))
			.hasMessage("Not a CityJSONFeature object");
		assertThatThrownBy(() -> validator.readFeature("{")).isInstanceOf(IllegalArgumentException.class);
	}

}
