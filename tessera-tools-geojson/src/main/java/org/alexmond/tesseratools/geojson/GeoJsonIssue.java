package org.alexmond.tesseratools.geojson;

/**
 * One finding from a GeoJSON check. A warning does not make the file invalid.
 */
public final class GeoJsonIssue {

	private final String code;

	private final String path;

	private final String message;

	private final boolean warning;

	private GeoJsonIssue(String code, String path, String message, boolean warning) {
		this.code = code;
		this.path = path;
		this.message = message;
		this.warning = warning;
	}

	public static GeoJsonIssue error(String code, String path, String message) {
		return new GeoJsonIssue(code, path, message, false);
	}

	public static GeoJsonIssue warning(String code, String path, String message) {
		return new GeoJsonIssue(code, path, message, true);
	}

	public String getCode() {
		return this.code;
	}

	public String getPath() {
		return this.path;
	}

	public String getMessage() {
		return this.message;
	}

	public boolean isWarning() {
		return this.warning;
	}

}
