package org.alexmond.tesseratools.cli;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * Prints each cjval warning once in one run. The {@code tessera} check runs cjval on the
 * {@code +} copy of the main file and passes its warnings on under code
 * {@code cjval-warning}; when raw cjval already ran on the main file and reported the
 * same warning, the {@code tessera} copy of it is dropped. A {@code tessera-copy} check
 * is not wrapped: raw cjval never reads a publication copy.
 */
final class CjvalOnce {

	private final Set<String> seen = new HashSet<>();

	/**
	 * The raw cjval check, remembering each warning it reports.
	 * @param cjval the raw cjval check
	 * @return the same check
	 */
	Check remember(Check cjval) {
		return new Check() {

			@Override
			public String name() {
				return cjval.name();
			}

			@Override
			public CheckResult check(String text) {
				CheckResult result = cjval.check(text);
				for (Finding finding : result.getFindings()) {
					if (finding.isWarning()) {
						CjvalOnce.this.seen.add(finding.getCode() + ": " + finding.getMessage());
					}
				}
				return result;
			}

		};
	}

	/**
	 * The {@code tessera} check, without the cjval warnings raw cjval already reported.
	 * @param tessera the {@code tessera} check
	 * @return the same check, filtered
	 */
	Check drop(Check tessera) {
		return new Check() {

			@Override
			public String name() {
				return tessera.name();
			}

			@Override
			public CheckResult check(String text) {
				CheckResult result = tessera.check(text);
				if (!result.ran() || CjvalOnce.this.seen.isEmpty()) {
					return result;
				}
				List<Finding> kept = new ArrayList<>();
				for (Finding finding : result.getFindings()) {
					boolean same = finding.isWarning() && "cjval-warning".equals(finding.getCode())
							&& CjvalOnce.this.seen.contains(finding.getMessage());
					if (!same) {
						kept.add(finding);
					}
				}
				return CheckResult.of(result.getName(), kept, result.notChecked());
			}

		};
	}

}
