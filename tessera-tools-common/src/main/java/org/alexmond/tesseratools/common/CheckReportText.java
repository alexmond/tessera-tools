package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Status line and finding lines for a sequence result. No Spring.
 */
public final class CheckReportText {

	private CheckReportText() {
	}

	/**
	 * One line for the whole file. Warnings do not make it invalid.
	 * @param result the sequence result
	 * @return {@code File is valid}, {@code File is valid but has warnings}, or
	 * {@code File is invalid}; a valid file with waived findings says so
	 */
	public static String status(SequenceResult result) {
		if (result == null) {
			throw new IllegalArgumentException("A result is required");
		}
		if (!result.isValid()) {
			return "File is invalid";
		}
		String status = result.hasWarnings() ? "File is valid but has warnings" : "File is valid";
		return result.hasWaived() ? status + ", with waived findings" : status;
	}

	/**
	 * One line per finding. A skipped check has no line.
	 * @param result the sequence result
	 * @return lines in check order
	 */
	public static List<String> lines(SequenceResult result) {
		if (result == null) {
			throw new IllegalArgumentException("A result is required");
		}
		List<String> lines = new ArrayList<>();
		for (CheckResult check : result.getResults()) {
			for (Finding finding : check.getFindings()) {
				lines.add(line(check.getName(), finding));
			}
		}
		return List.copyOf(lines);
	}

	private static String line(String name, Finding finding) {
		String where = finding.getPath().isEmpty() ? "" : " " + finding.getPath();
		String waived = finding.isWaived() ? " [waived: " + finding.getWaiver().text() + "]" : "";
		return name + ": " + finding.getCode() + where + ": " + finding.getMessage() + waived;
	}

}
