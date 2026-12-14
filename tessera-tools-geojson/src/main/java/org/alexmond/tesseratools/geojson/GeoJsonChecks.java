package org.alexmond.tesseratools.geojson;

import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The GeoJSON check, as one step in a {@code CheckSequence}. No Spring.
 */
public final class GeoJsonChecks {

	private GeoJsonChecks() {
	}

	/**
	 * Checks one GeoJSON document.
	 * @return the check
	 */
	public static Check file() {
		return new GeoJsonFile();
	}

	private static final class GeoJsonFile implements Check {

		@Override
		public String name() {
			return "geojson";
		}

		@Override
		public CheckResult check(String text) {
			List<Finding> findings = new ArrayList<>();
			for (GeoJsonIssue issue : GeoJsonValidator.fromString(text).validate().getIssues()) {
				findings.add(one(issue));
			}
			return CheckResult.of("geojson", findings, List.of());
		}

		private static Finding one(GeoJsonIssue issue) {
			if (issue.isWarning()) {
				return Finding.warning(issue.getCode(), issue.getPath(), issue.getMessage());
			}
			return Finding.error(issue.getCode(), issue.getPath(), issue.getMessage());
		}

	}

}
