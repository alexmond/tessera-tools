package org.alexmond.tesseratools.tessera;

/**
 * A finding of one published format rule.
 *
 * @param rule the rule's id, as the Tessera core publishes it
 * @param id the object id, or {@code (root)}
 * @param message what is wrong, in plain words
 */
public record RuleFinding(String rule, String id, String message) {

}
