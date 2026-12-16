package org.alexmond.tesseratools.cjval;

/**
 * The JSON report cjval prints for {@code --report}. Field names match that schema.
 */
public final class CjReport {

	private final String type;

	private final String cjvalVersion;

	private final String file;

	private final String timestamp;

	private final boolean valid;

	private final boolean hasWarnings;

	private final CheckResults checks;

	/**
	 * A report with every field given.
	 * @param type report type, {@code cjval_report}
	 * @param cjvalVersion version of this library
	 * @param file name passed by the caller
	 * @param timestamp local time with a numeric offset
	 * @param valid true when no error check failed
	 * @param hasWarnings true when a warning check found something
	 * @param checks the per-check results
	 */
	public CjReport(String type, String cjvalVersion, String file, String timestamp, boolean valid, boolean hasWarnings,
			CheckResults checks) {
		this.type = type;
		this.cjvalVersion = cjvalVersion;
		this.file = file;
		this.timestamp = timestamp;
		this.valid = valid;
		this.hasWarnings = hasWarnings;
		this.checks = checks;
	}

	public String getType() {
		return this.type;
	}

	public String getCjvalVersion() {
		return this.cjvalVersion;
	}

	public String getFile() {
		return this.file;
	}

	public String getTimestamp() {
		return this.timestamp;
	}

	public boolean isValid() {
		return this.valid;
	}

	public boolean hasWarnings() {
		return this.hasWarnings;
	}

	public CheckResults getChecks() {
		return this.checks;
	}

}
