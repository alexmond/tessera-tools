package org.alexmond.tesseratools.cjval;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Errors and warnings from one validation, in cjval's check order.
 */
public final class CheckResults {

	private final Map<String, ValSummary> errors = new LinkedHashMap<>();

	private final Map<String, ValSummary> warnings = new LinkedHashMap<>();

	public Map<String, ValSummary> getErrors() {
		return this.errors;
	}

	public Map<String, ValSummary> getWarnings() {
		return this.warnings;
	}

}
