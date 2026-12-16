package org.alexmond.tesseratools.common;

/**
 * One finding from a check. A warning does not make the file invalid, and neither does a
 * finding the owner waived. No Spring.
 */
public final class Finding {

	private final String code;

	private final String path;

	private final String message;

	private final boolean warning;

	private final Waiver waiver;

	private Finding(String code, String path, String message, boolean warning) {
		this(code, path, message, warning, null);
	}

	private Finding(String code, String path, String message, boolean warning, Waiver waiver) {
		if (code == null || code.isEmpty()) {
			throw new IllegalArgumentException("A code is required");
		}
		if (message == null) {
			throw new IllegalArgumentException("A message is required");
		}
		this.code = code;
		this.path = (path != null) ? path : "";
		this.message = message;
		this.warning = warning;
		this.waiver = waiver;
	}

	/**
	 * An error. It makes the check invalid.
	 * @param code short name of the failure
	 * @param path object id or JSON path, or empty
	 * @param message what failed
	 * @return the finding
	 */
	public static Finding error(String code, String path, String message) {
		return new Finding(code, path, message, false);
	}

	/**
	 * A warning. It does not make the check invalid.
	 * @param code short name of the warning
	 * @param path object id or JSON path, or empty
	 * @param message what was found
	 * @return the finding
	 */
	public static Finding warning(String code, String path, String message) {
		return new Finding(code, path, message, true);
	}

	public String getCode() {
		return this.code;
	}

	/**
	 * Object id or JSON path. Empty when the finding is about the whole file.
	 * @return the path, or an empty string
	 */
	public String getPath() {
		return this.path;
	}

	public String getMessage() {
		return this.message;
	}

	public boolean isWarning() {
		return this.warning;
	}

	/**
	 * This finding, accepted by the owner.
	 * @param waiver who accepted it, when and why
	 * @return the waived finding
	 */
	public Finding waived(Waiver waiver) {
		if (waiver == null) {
			throw new IllegalArgumentException("A waiver is required");
		}
		return new Finding(this.code, this.path, this.message, this.warning, waiver);
	}

	/**
	 * Whether the owner accepted this finding. A waived finding does not make the file
	 * invalid and is not counted as a warning.
	 * @return true when waived
	 */
	public boolean isWaived() {
		return this.waiver != null;
	}

	/**
	 * Who accepted this finding, when and why.
	 * @return the waiver, or null when the finding is not waived
	 */
	public Waiver getWaiver() {
		return this.waiver;
	}

}
