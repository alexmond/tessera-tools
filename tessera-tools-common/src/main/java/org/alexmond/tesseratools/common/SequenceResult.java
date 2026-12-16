package org.alexmond.tesseratools.common;

import java.util.List;

/**
 * The result of running a sequence. The file passes only when every check ran and passed.
 * No Spring.
 */
public final class SequenceResult {

	private final List<CheckResult> results;

	SequenceResult(List<CheckResult> results) {
		this.results = List.copyOf(results);
	}

	/**
	 * Whether every check ran and passed. Warnings do not count.
	 * @return false when any check failed or was skipped
	 */
	public boolean isValid() {
		for (CheckResult result : this.results) {
			if (!result.isValid()) {
				return false;
			}
		}
		return true;
	}

	public boolean hasWarnings() {
		for (CheckResult result : this.results) {
			if (result.hasWarnings()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether any finding was waived.
	 * @return true when there is one
	 */
	public boolean hasWaived() {
		for (CheckResult result : this.results) {
			if (result.hasWaived()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Check results in the order the sequence ran them.
	 * @return the results
	 */
	public List<CheckResult> getResults() {
		return this.results;
	}

	/**
	 * The first result with this name.
	 * @param name the check name
	 * @return the result, or null when no check used that name
	 */
	public CheckResult result(String name) {
		for (CheckResult result : this.results) {
			if (result.getName().equals(name)) {
				return result;
			}
		}
		return null;
	}

}
