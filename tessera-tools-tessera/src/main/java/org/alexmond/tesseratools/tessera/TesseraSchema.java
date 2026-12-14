package org.alexmond.tesseratools.tessera;

/**
 * Placeholder for the {@code tessera} extension validator. The schema it will load is
 * release 0.3.0. This seed vendors no schema, including 0.2.0. Geometry checks that apply
 * to any CityJSON file live in {@code tessera-tools-geometry}. Extension rules, including
 * evidence, will be checked here once 0.3.0 is published. No Spring.
 */
public final class TesseraSchema {

	/**
	 * Schema release this library will validate.
	 * @return {@code 0.3.0}
	 */
	public String release() {
		return "0.3.0";
	}

	/**
	 * CityJSON extension name.
	 * @return {@code tessera}
	 */
	public String extensionName() {
		return "tessera";
	}

	/**
	 * Whether the published 0.3.0 schema is in this jar.
	 * @return false until that release is added
	 */
	public boolean published() {
		return false;
	}

}
