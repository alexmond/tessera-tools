package org.alexmond.tesseratools.common;

/**
 * Who accepted a finding, when, and why: the owner's decision recorded with a waived
 * finding. No Spring.
 *
 * @param who the person who accepted it
 * @param date the day it was accepted, {@code YYYY-MM-DD}
 * @param reason why it is accepted
 */
public record Waiver(String who, String date, String reason) {

	public Waiver {
		if (who == null || who.isBlank() || date == null || date.isBlank() || reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("A waiver needs who, date and reason");
		}
	}

	/**
	 * The reason with who and when, on one line.
	 * @return for example {@code drawn from the 1932 plan (alex, 2026-12-16)}
	 */
	public String text() {
		return this.reason + " (" + this.who + ", " + this.date + ")";
	}

}
