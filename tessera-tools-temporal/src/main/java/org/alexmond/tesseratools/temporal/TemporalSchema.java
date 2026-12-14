package org.alexmond.tesseratools.temporal;

/**
 * Placeholder for the {@code tessera_temporal} extension validator. The extension name
 * has no hyphen. Its public folder is {@code tessera-temporal}. The schema it will load
 * is release 0.3.0. This seed vendors no schema. No Spring.
 */
public final class TemporalSchema {

	/**
	 * Schema release this library will validate.
	 * @return {@code 0.3.0}
	 */
	public String release() {
		return "0.3.0";
	}

	/**
	 * CityJSON extension name. The name pattern refuses a hyphen.
	 * @return {@code tessera_temporal}
	 */
	public String extensionName() {
		return "tessera_temporal";
	}

	/**
	 * Public folder name. This spelling has a hyphen. The extension name does not.
	 * @return {@code tessera-temporal}
	 */
	public String folderName() {
		return "tessera-temporal";
	}

	/**
	 * Whether the published 0.3.0 schema is in this jar.
	 * @return false until that release is added
	 */
	public boolean published() {
		return false;
	}

}
