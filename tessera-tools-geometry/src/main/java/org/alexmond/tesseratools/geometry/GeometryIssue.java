package org.alexmond.tesseratools.geometry;

/**
 * One geometry failure on a CityJSON object. Every issue makes the file invalid.
 */
public final class GeometryIssue {

	private final GeometryCode code;

	private final String objectId;

	private final String message;

	private GeometryIssue(GeometryCode code, String objectId, String message) {
		this.code = code;
		this.objectId = objectId;
		this.message = message;
	}

	static GeometryIssue of(GeometryCode code, String objectId, String message) {
		return new GeometryIssue(code, objectId, message);
	}

	public GeometryCode getCode() {
		return this.code;
	}

	/**
	 * CityObject id. Empty when the failure is the file itself.
	 * @return the object id, or an empty string
	 */
	public String getObjectId() {
		return this.objectId;
	}

	public String getMessage() {
		return this.message;
	}

	@Override
	public String toString() {
		return this.code.getNumber() + " " + this.objectId + " " + this.message;
	}

}
