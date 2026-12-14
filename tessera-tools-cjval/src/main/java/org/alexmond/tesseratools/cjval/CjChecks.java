package org.alexmond.tesseratools.cjval;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The CityJSON schema and structure check, as one step in a {@code CheckSequence}.
 * {@link CjReport} stays the cjval 0.10.0 report. This class maps that report into the
 * shared result. No Spring.
 */
public final class CjChecks {

	private CjChecks() {
	}

	/**
	 * Checks one CityJSON document. Extension text is read by the caller. The library
	 * does not download extensions.
	 * @param fileName the name written into the cjval report
	 * @param extensionJson extension documents, in the order they should be added
	 * @return the check
	 */
	public static Check file(String fileName, List<String> extensionJson) {
		return new CjFile(fileName, extensionJson);
	}

	private static CheckResult from(CjReport report) {
		List<Finding> findings = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		collect(report.getChecks().getErrors(), false, findings, skipped);
		collect(report.getChecks().getWarnings(), true, findings, skipped);
		return CheckResult.of("cjval", findings, skipped);
	}

	private static void collect(Map<String, ValSummary> checks, boolean warning, List<Finding> findings,
			List<String> skipped) {
		for (Map.Entry<String, ValSummary> entry : checks.entrySet()) {
			ValSummary summary = entry.getValue();
			if (summary.status() == null) {
				skipped.add(entry.getKey());
				continue;
			}
			for (String error : summary.getErrors()) {
				findings.add(one(entry.getKey(), error, warning));
			}
		}
	}

	private static Finding one(String code, String message, boolean warning) {
		return warning ? Finding.warning(code, "", message) : Finding.error(code, "", message);
	}

	private static final class CjFile implements Check {

		private final String fileName;

		private final List<String> extensions;

		private CjFile(String fileName, List<String> extensionJson) {
			this.fileName = (fileName != null) ? fileName : "";
			this.extensions = copy(extensionJson);
		}

		@Override
		public String name() {
			return "cjval";
		}

		@Override
		public CheckResult check(String text) {
			CjValidator validator = CjValidator.fromString(text);
			for (String extension : this.extensions) {
				validator.addExtension(extension);
			}
			return from(validator.getReport(this.fileName));
		}

		private static List<String> copy(List<String> extensionJson) {
			if (extensionJson == null) {
				return List.of();
			}
			List<String> copy = new ArrayList<>();
			for (String extension : extensionJson) {
				if (extension == null) {
					throw new IllegalArgumentException("An extension is required");
				}
				copy.add(extension);
			}
			return List.copyOf(copy);
		}

	}

}
