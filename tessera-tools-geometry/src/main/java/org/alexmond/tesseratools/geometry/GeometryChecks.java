package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The surface and solid check, as one step in a {@code CheckSequence}. No Spring.
 */
public final class GeometryChecks {

	private GeometryChecks() {
	}

	/**
	 * Checks surfaces and solids with the default tolerances.
	 * @return the check
	 */
	public static Check file() {
		return new GeometryFile();
	}

	private static final class GeometryFile implements Check {

		@Override
		public String name() {
			return "geometry";
		}

		@Override
		public CheckResult check(String text) {
			GeometryReport report = GeometryValidator.validate(text);
			List<Finding> findings = new ArrayList<>();
			for (GeometryIssue issue : report.getIssues()) {
				findings.add(Finding.error(Integer.toString(issue.getCode().getNumber()), issue.getObjectId(),
						issue.getMessage()));
			}
			List<String> skipped = new ArrayList<>();
			for (int code : report.notChecked()) {
				skipped.add(Integer.toString(code));
			}
			return CheckResult.of("geometry", findings, skipped);
		}

	}

}
