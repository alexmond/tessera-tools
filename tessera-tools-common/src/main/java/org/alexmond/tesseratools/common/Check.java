package org.alexmond.tesseratools.common;

/**
 * One validator step. A sequence runs these in order on the same text. No Spring.
 */
public interface Check {

	/**
	 * Stable name used in the report, such as {@code cjval} or {@code geometry}.
	 * @return the check name
	 */
	String name();

	/**
	 * Runs this check on the file text.
	 * @param text the file text
	 * @return the result, never null
	 */
	CheckResult check(String text);

}
