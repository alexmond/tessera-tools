package org.alexmond.tesseratools.spring;

import org.alexmond.tesseratools.cjval.CjReport;
import org.alexmond.tesseratools.cjval.CjValidator;

/**
 * Validates one CityJSON document in memory.
 */
public class Cjval {

	private final boolean failOnWarning;

	public Cjval(boolean failOnWarning) {
		this.failOnWarning = failOnWarning;
	}

	public CjReport validate(String json) {
		return CjValidator.fromString(json).getReport("input");
	}

	/**
	 * Accepts a report that has no errors. Warnings fail the check only when
	 * {@code tessera.tools.fail-on-warning} is true.
	 * @param report the report from {@link #validate}
	 * @return true when the document is acceptable
	 */
	public boolean accepts(CjReport report) {
		if (!report.isValid()) {
			return false;
		}
		return !this.failOnWarning || !report.hasWarnings();
	}

	public boolean isFailOnWarning() {
		return this.failOnWarning;
	}

}
