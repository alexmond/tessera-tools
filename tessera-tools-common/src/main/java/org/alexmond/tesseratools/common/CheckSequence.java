package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Runs checks on one text, in the order they were given. By default every check runs.
 * {@link #stopWhenInvalid()} skips the rest after the first failure. No Spring.
 */
public final class CheckSequence {

	private final List<Check> checks;

	private final boolean stopWhenInvalid;

	private CheckSequence(List<Check> checks, boolean stopWhenInvalid) {
		this.checks = checks;
		this.stopWhenInvalid = stopWhenInvalid;
	}

	/**
	 * A sequence that runs every check.
	 * @param checks the checks, in run order
	 * @return the sequence
	 */
	public static CheckSequence of(Check... checks) {
		if (checks == null || checks.length == 0) {
			throw new IllegalArgumentException("At least one check is required");
		}
		if (Arrays.asList(checks).contains(null)) {
			throw new IllegalArgumentException("A check is required");
		}
		return new CheckSequence(List.copyOf(Arrays.asList(checks)), false);
	}

	/**
	 * The same checks, stopping after the first check that does not pass.
	 * @return a sequence that skips later checks after a failure
	 */
	public CheckSequence stopWhenInvalid() {
		return new CheckSequence(this.checks, true);
	}

	/**
	 * Runs the checks on this text.
	 * @param text the file text
	 * @return one result per check, in order
	 */
	public SequenceResult run(String text) {
		if (text == null) {
			throw new IllegalArgumentException("Text is required");
		}
		List<CheckResult> results = new ArrayList<>();
		boolean failed = false;
		for (Check check : this.checks) {
			if (this.stopWhenInvalid && failed) {
				results.add(CheckResult.notRun(check.name()));
				continue;
			}
			results.add(one(check, text));
			if (!results.get(results.size() - 1).isValid()) {
				failed = true;
			}
		}
		return new SequenceResult(results);
	}

	private static CheckResult one(Check check, String text) {
		CheckResult result = check.check(text);
		if (result == null) {
			throw new IllegalArgumentException("Check " + check.name() + " returned no result");
		}
		return result;
	}

}
