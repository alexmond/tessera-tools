package org.alexmond.tesseratools.cjseq;

/**
 * Order of the features written by {@link CityJsonSeq#cat}.
 */
public enum FeatureOrder {

	/**
	 * Top-level CityObjects in the order they appear in the CityJSON object.
	 */
	DOCUMENT,

	/**
	 * Top-level CityObject ids in lexicographical order. This matches
	 * {@code cjseq cat --order lexicographical}.
	 */
	LEXICOGRAPHICAL

}
