package org.alexmond.tesseratools.cjseq;

/**
 * Which features a filter writes. The CityJSON header line is always kept.
 */
public enum Keep {

	/**
	 * Keep features that match the filter. This is {@code cjseq filter} without
	 * {@code --exclude}.
	 */
	MATCHING,

	/**
	 * Keep features that do not match. This is {@code cjseq filter --exclude}.
	 */
	OTHERS

}
