package org.alexmond.tesseratools.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Runs checks on one text, in the order they were given. By default every check runs.
 * {@link #stopWhenInvalid()} skips the rest after the first failure. {@link #withWaivers}
 * applies the owner's waivers to each result before that decision, so a check whose only
 * errors are waived passes. No Spring.
 */
public final class CheckSequence {

	private final List<Check> checks;

	private final boolean stopWhenInvalid;

	private final Waivers waivers;

	private CheckSequence(List<Check> checks, boolean stopWhenInvalid, Waivers waivers) {
		this.checks = checks;
		this.stopWhenInvalid = stopWhenInvalid;
		this.waivers = waivers;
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
		return new CheckSequence(List.copyOf(Arrays.asList(checks)), false, Waivers.NONE);
	}

	/**
	 * The same checks, stopping after the first check that does not pass.
	 * @return a sequence that skips later checks after a failure
	 */
	public CheckSequence stopWhenInvalid() {
		return new CheckSequence(this.checks, true, this.waivers);
	}

	/**
	 * The same checks with the owner's waivers: skipped rules are dropped, accepted
	 * findings are marked waived, and a last result named {@value Waivers#CHECK} warns of
	 * each waiver that accepted nothing.
	 * @param waivers the waivers
	 * @return a sequence that applies them
	 */
	public CheckSequence withWaivers(Waivers waivers) {
		if (waivers == null) {
			throw new IllegalArgumentException("Waivers are required");
		}
		return new CheckSequence(this.checks, this.stopWhenInvalid, waivers);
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
		Waivers.Run run = this.waivers.start();
		boolean failed = false;
		for (Check check : this.checks) {
			if (this.stopWhenInvalid && failed) {
				results.add(CheckResult.notRun(check.name()));
				continue;
			}
			results.add(run.apply(one(check, text)));
			if (!results.get(results.size() - 1).isValid()) {
				failed = true;
			}
		}
		CheckResult unused = run.unused();
		if (unused != null) {
			results.add(unused);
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
