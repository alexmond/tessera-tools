package org.alexmond.tesseratools.cli;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;

/**
 * A check bound to its own file: it ignores the sequence's text, reads the text it was
 * given, and carries a name that says which file it checked.
 *
 * @param name the name in the report
 * @param check the check
 * @param text the text it checks, or null to check the sequence's text
 */
record Bound(String name, Check check, String text) implements Check {

	@Override
	public CheckResult check(String sequenceText) {
		CheckResult result = this.check.check((this.text != null) ? this.text : sequenceText);
		if (!result.ran()) {
			return CheckResult.notRun(this.name);
		}
		return CheckResult.of(this.name, result.getFindings(), result.notChecked());
	}

}
