package org.alexmond.tesseratools.cjval;

import java.util.ArrayList;
import java.util.List;

/**
 * One cjval check. {@code valid} stays null when the check did not run.
 */
public final class ValSummary {

	private Boolean valid;

	private final List<String> errors = new ArrayList<>();

	private boolean warning;

	/**
	 * Marks this check as a warning. A warning does not make the file invalid.
	 */
	public void markWarning() {
		this.warning = true;
	}

	/**
	 * Records that the check ran and found nothing.
	 */
	public void markValid() {
		this.valid = Boolean.TRUE;
	}

	/**
	 * Records one problem and marks the check failed.
	 * @param error the message, in the cjval wording
	 */
	public void addError(String error) {
		this.errors.add(error);
		this.valid = Boolean.FALSE;
	}

	/**
	 * Whether this check is a warning rather than an error.
	 * @return true for the three warning checks
	 */
	public boolean isWarning() {
		return this.warning;
	}

	/**
	 * Whether the check ran and passed.
	 * @return false when it failed or did not run
	 */
	public boolean isValid() {
		return Boolean.TRUE.equals(this.valid);
	}

	/**
	 * Whether the check ran and failed.
	 * @return false when it passed or did not run
	 */
	public boolean hasErrors() {
		return Boolean.FALSE.equals(this.valid);
	}

	/**
	 * The raw result. Null when this check did not run.
	 * @return true when it passed, false when it failed, null when it did not run
	 */
	public Boolean status() {
		return this.valid;
	}

	public List<String> getErrors() {
		return List.copyOf(this.errors);
	}

}
