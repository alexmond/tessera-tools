package org.alexmond.tesseratools.common;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * JSON for a sequence result. Both executables print this shape. The type is
 * {@code check_report}. No Spring.
 */
public final class CheckReportJson {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private CheckReportJson() {
	}

	/**
	 * Pretty JSON for this result.
	 * @param file the file name shown in the report
	 * @param result the sequence result
	 * @return the JSON text
	 */
	public static String text(String file, SequenceResult result) {
		return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(node(file, result));
	}

	/**
	 * The report as a JSON object, for a caller that adds members or prints it on one
	 * line.
	 * @param file the file name shown in the report
	 * @param result the sequence result
	 * @return the {@code check_report} object
	 */
	public static ObjectNode node(String file, SequenceResult result) {
		if (result == null) {
			throw new IllegalArgumentException("A result is required");
		}
		ObjectNode root = MAPPER.createObjectNode();
		root.put("type", "check_report");
		root.put("file", (file != null) ? file : "");
		root.put("valid", result.isValid());
		root.put("has_warnings", result.hasWarnings());
		if (result.hasWaived()) {
			root.put("has_waived", true);
		}
		ArrayNode validators = root.putArray("validators");
		for (CheckResult check : result.getResults()) {
			validators.add(validator(check));
		}
		return root;
	}

	private static ObjectNode validator(CheckResult check) {
		ObjectNode node = MAPPER.createObjectNode();
		node.put("name", check.getName());
		node.put("ran", check.ran());
		node.put("valid", check.isValid());
		node.put("has_warnings", check.hasWarnings());
		if (check.hasWaived()) {
			node.put("has_waived", true);
		}
		ArrayNode skipped = node.putArray("not_checked");
		for (String code : check.notChecked()) {
			skipped.add(code);
		}
		ArrayNode findings = node.putArray("findings");
		for (Finding finding : check.getFindings()) {
			findings.add(finding(finding));
		}
		return node;
	}

	private static ObjectNode finding(Finding finding) {
		ObjectNode node = MAPPER.createObjectNode();
		node.put("code", finding.getCode());
		node.put("path", finding.getPath());
		node.put("message", finding.getMessage());
		node.put("warning", finding.isWarning());
		if (finding.isWaived()) {
			ObjectNode waived = node.putObject("waived");
			waived.put("who", finding.getWaiver().who());
			waived.put("date", finding.getWaiver().date());
			waived.put("reason", finding.getWaiver().reason());
		}
		return node;
	}

}
