package org.alexmond.tesseratools.geometry;

import java.util.List;

/**
 * Result of one geometry check. {@link #isValid()} is true when no implemented check
 * failed. {@link #notChecked()} lists catalogue numbers this version does not run.
 */
public final class GeometryReport {

	/**
	 * Catalogue numbers that are not run: a polygon whose interior is disconnected (205),
	 * a solid whose interior is disconnected (404), composite solids that overlap or do
	 * not touch (501, 503), and BuildingPart interiors that overlap (601).
	 */
	static final List<Integer> NOT_CHECKED = List.of(205, 404, 501, 503, 601);

	private final List<GeometryIssue> issues;

	GeometryReport(List<GeometryIssue> issues) {
		this.issues = List.copyOf(issues);
	}

	public boolean isValid() {
		return this.issues.isEmpty();
	}

	public List<GeometryIssue> getIssues() {
		return this.issues;
	}

	public boolean has(GeometryCode code) {
		for (GeometryIssue issue : this.issues) {
			if (issue.getCode() == code) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Catalogue numbers this version does not run. A valid report still has not run
	 * these.
	 * @return 205, 404, 501, 503, and 601
	 */
	public List<Integer> notChecked() {
		return NOT_CHECKED;
	}

}
