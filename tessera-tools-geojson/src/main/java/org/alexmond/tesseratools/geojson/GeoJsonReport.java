package org.alexmond.tesseratools.geojson;

import java.util.ArrayList;
import java.util.List;

/**
 * The result of checking one GeoJSON document.
 */
public final class GeoJsonReport {

	private final List<GeoJsonIssue> issues;

	GeoJsonReport(List<GeoJsonIssue> issues) {
		this.issues = List.copyOf(issues);
	}

	/**
	 * Whether every error check passed. Warnings do not count.
	 * @return false when any error is present
	 */
	public boolean isValid() {
		for (GeoJsonIssue issue : this.issues) {
			if (!issue.isWarning()) {
				return false;
			}
		}
		return true;
	}

	public boolean hasWarnings() {
		for (GeoJsonIssue issue : this.issues) {
			if (issue.isWarning()) {
				return true;
			}
		}
		return false;
	}

	public List<GeoJsonIssue> getErrors() {
		return filter(false);
	}

	public List<GeoJsonIssue> getWarnings() {
		return filter(true);
	}

	public List<GeoJsonIssue> getIssues() {
		return this.issues;
	}

	private List<GeoJsonIssue> filter(boolean warning) {
		List<GeoJsonIssue> found = new ArrayList<>();
		for (GeoJsonIssue issue : this.issues) {
			if (issue.isWarning() == warning) {
				found.add(issue);
			}
		}
		return List.copyOf(found);
	}

}
