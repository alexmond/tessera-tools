package org.alexmond.tesseratools.cjval;

import java.util.Map;

import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

/**
 * Port of cjval {@code tests/cityjsonfeature.rs}.
 */
class CityJsonFeatureTest {

	@Test
	void featureValid() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/feature-1.json"));
		Cases.valid(validator.validate(), "schema");

		validator.readFeature(Cases.text("cases/feature-2.json"));
		Cases.valid(validator.validate(), "schema");
	}

	@Test
	void featureAFewCases() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/feature-1.json"));
		Cases.valid(validator.validate(), "schema");

		ObjectNode feature = Cases.json("cases/feature-2.json");
		validator.readFeature(Cases.write(feature));
		Cases.valid(validator.validate(), "schema");

		feature.put("version2", "2.0");
		validator.readFeature(Cases.write(feature));
		Cases.valid(validator.validate(), "schema");

		feature.put("version", "2.0");
		validator.readFeature(Cases.write(feature));
		Cases.invalid(validator.validate(), "schema");

		((ObjectNode) feature.at("/CityObjects/id-1/geometry/0")).put("lod", "1.5");
		validator.readFeature(Cases.write(feature));
		Cases.invalid(validator.validate(), "schema");
	}

	@Test
	void featureExtension() {
		CjValidator validator = CjValidator.fromString(Cases.text("cases/feature-1.json"));
		validator.addExtension(Cases.text("schemas/extensions/20/generic.ext.json"));
		Cases.valid(validator.validate(), "schema");

		validator.readFeature(Cases.text("cases/feature-3.json"));
		Map<String, ValSummary> results = validator.validate();
		Cases.valid(results, "schema");
		Cases.valid(results, "extensions");
	}

}
