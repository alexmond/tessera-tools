package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.List;

/**
 * The result of one check. {@link #isValid()} is true only when the check ran and no
 * error was found. Warnings and waived findings do not count. No Spring.
 */
public final class CheckResult {

	private final String name;

	private final boolean ran;

	private final List<Finding> findings;

	private final List<String> notChecked;

	private CheckResult(String name, boolean ran, List<Finding> findings, List<String> notChecked) {
		if (name == null || name.isEmpty()) {
			throw new IllegalArgumentException("A check name is required");
		}
		this.name = name;
		this.ran = ran;
		this.findings = copyFindings(findings);
		this.notChecked = copyNames(notChecked);
	}

	/**
	 * A check that ran.
	 * @param name the check name
	 * @param findings errors and warnings, in the order they were found
	 * @param notChecked codes or check names this run did not execute
	 * @return the result
	 */
	public static CheckResult of(String name, List<Finding> findings, List<String> notChecked) {
		return new CheckResult(name, true, findings, notChecked);
	}

	/**
	 * A check that was not run, because an earlier check in the sequence failed.
	 * @param name the check name
	 * @return a result that is not valid
	 */
	public static CheckResult notRun(String name) {
		return new CheckResult(name, false, List.of(), List.of());
	}

	public String getName() {
		return this.name;
	}

	/**
	 * Whether the check body ran.
	 * @return false when the sequence skipped it
	 */
	public boolean ran() {
		return this.ran;
	}

	/**
	 * Whether this check passed.
	 * @return false when it did not run or found an error
	 */
	public boolean isValid() {
		if (!this.ran) {
			return false;
		}
		for (Finding finding : this.findings) {
			if (!finding.isWarning() && !finding.isWaived()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether a warning was found that the owner did not waive.
	 * @return true when there is one
	 */
	public boolean hasWarnings() {
		for (Finding finding : this.findings) {
			if (finding.isWarning() && !finding.isWaived()) {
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
		for (Finding finding : this.findings) {
			if (finding.isWaived()) {
				return true;
			}
		}
		return false;
	}

	public List<Finding> getFindings() {
		return this.findings;
	}

	/**
	 * Codes or check names that this run did not execute. A passing result can still list
	 * some.
	 * @return the skipped codes, in the order supplied
	 */
	public List<String> notChecked() {
		return this.notChecked;
	}

	private static List<Finding> copyFindings(List<Finding> findings) {
		if (findings == null) {
			throw new IllegalArgumentException("Findings are required");
		}
		List<Finding> copy = new ArrayList<>();
		for (Finding finding : findings) {
			if (finding == null) {
				throw new IllegalArgumentException("A finding is required");
			}
			copy.add(finding);
		}
		return List.copyOf(copy);
	}

	private static List<String> copyNames(List<String> names) {
		if (names == null) {
			throw new IllegalArgumentException("Not-checked codes are required");
		}
		List<String> copy = new ArrayList<>();
		for (String name : names) {
			if (name == null || name.isEmpty()) {
				throw new IllegalArgumentException("A not-checked code is required");
			}
			copy.add(name);
		}
		return List.copyOf(copy);
	}

}
