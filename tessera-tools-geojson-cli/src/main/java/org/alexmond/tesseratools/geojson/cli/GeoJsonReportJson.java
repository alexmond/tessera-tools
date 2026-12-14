package org.alexmond.tesseratools.geojson.cli;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;
import org.alexmond.tesseratools.geojson.GeoJsonReport;

/**
 * The JSON object {@code geojson --report} prints.
 */
final class GeoJsonReportJson {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private GeoJsonReportJson() {
	}

	static String text(String file, GeoJsonReport report) {
		ObjectNode root = MAPPER.createObjectNode();
		root.put("type", "geojson_report");
		root.put("file", file);
		root.put("valid", report.isValid());
		root.put("has_warnings", report.hasWarnings());
		ArrayNode issues = root.putArray("issues");
		for (GeoJsonIssue issue : report.getIssues()) {
			ObjectNode one = issues.addObject();
			one.put("code", issue.getCode());
			one.put("path", issue.getPath());
			one.put("message", issue.getMessage());
			one.put("warning", issue.isWarning());
		}
		return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
	}

}
