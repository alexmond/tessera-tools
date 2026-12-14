package org.alexmond.tesseratools.cjval.cli;

import java.util.Map;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.CjReport;
import org.alexmond.tesseratools.cjval.ValSummary;

/**
 * The JSON object {@code cjval --report} prints. Field names match cjval 0.10.0.
 */
final class CjvalReportJson {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private CjvalReportJson() {
	}

	static String text(CjReport report) {
		ObjectNode root = MAPPER.createObjectNode();
		root.put("type", report.getType());
		root.put("cjval_version", report.getCjvalVersion());
		root.put("file", report.getFile());
		root.put("timestamp", report.getTimestamp());
		root.put("valid", report.isValid());
		root.put("has_warnings", report.hasWarnings());
		ObjectNode checks = root.putObject("checks");
		checks.set("errors", summaries(report.getChecks().getErrors()));
		checks.set("warnings", summaries(report.getChecks().getWarnings()));
		return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
	}

	private static ObjectNode summaries(Map<String, ValSummary> checks) {
		ObjectNode node = MAPPER.createObjectNode();
		for (Map.Entry<String, ValSummary> entry : checks.entrySet()) {
			node.set(entry.getKey(), one(entry.getValue()));
		}
		return node;
	}

	private static ObjectNode one(ValSummary summary) {
		ObjectNode node = MAPPER.createObjectNode();
		if (summary.status() == null) {
			node.putNull("valid");
		}
		else {
			node.put("valid", summary.status());
		}
		ArrayNode errors = node.putArray("errors");
		for (String error : summary.getErrors()) {
			errors.add(error);
		}
		return node;
	}

}
