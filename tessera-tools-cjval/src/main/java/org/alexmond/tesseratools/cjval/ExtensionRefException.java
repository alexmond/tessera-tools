package org.alexmond.tesseratools.cjval;

/**
 * An extension schema that cannot be used: it points at a file outside itself and outside
 * the CityJSON schemas. The run cannot go on, so the file is neither valid nor invalid.
 * Nothing is downloaded or read to resolve the reference.
 */
public final class ExtensionRefException extends IllegalArgumentException {

	private static final long serialVersionUID = 1L;

	private final String extension;

	private final String ref;

	/**
	 * A reference that cannot be followed.
	 * @param extension the extension's {@code name} (or a schema's {@code $id})
	 * @param ref the {@code $ref} as the extension writes it
	 * @param reason why it cannot be followed
	 */
	public ExtensionRefException(String extension, String ref, String reason) {
		super("Cannot check with '" + extension + "': its schema has $ref '" + ref + "', " + reason
				+ ". A schema may only refer to its own parts ('#/...') and, in an extension, to the CityJSON"
				+ " schemas; other files are not fetched.");
		this.extension = extension;
		this.ref = ref;
	}

	/**
	 * The extension's {@code name}.
	 * @return the name, or an empty string when the extension has none
	 */
	public String getExtension() {
		return this.extension;
	}

	/**
	 * The {@code $ref} as the extension writes it.
	 * @return the reference
	 */
	public String getRef() {
		return this.ref;
	}

}
