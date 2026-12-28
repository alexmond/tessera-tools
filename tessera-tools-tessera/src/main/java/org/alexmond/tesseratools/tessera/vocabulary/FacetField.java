package org.alexmond.tesseratools.tessera.vocabulary;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * One pair of an attribute and the facet of {@code +assessment} that judges it, a row of
 * an extension's {@code tesseraVocabulary.facetFields} (format 0.5.0). An extension file
 * cannot state a rule between two attributes, so it lists the pairs instead.
 *
 * @param facet the facet, without {@code +}
 * @param field the attribute, without {@code +}
 * @param facetNeedsField whether the facet may not stand without the field
 * @param fieldNeedsFacet whether the field may not stand without the facet
 * @param facetHolds what the facet must hold when the field is there
 * @param stated those of {@code facetHolds} the extension's own schema of the facet
 * requires already, so that cjval reports them in a file with {@code +} names
 * @param kinds the kinds that take the facet; {@code *} is every kind
 * @param fieldOnKindsOnly whether the field stands on these kinds only
 * @param values the values of the field for which {@code fieldNeedsFacet} and
 * {@code facetHolds} count (format 0.6.0); empty is every value
 */
public record FacetField(String facet, String field, boolean facetNeedsField, boolean fieldNeedsFacet,
		List<String> facetHolds, List<String> stated, List<String> kinds, boolean fieldOnKindsOnly,
		List<String> values) {

	private static final String EVERY = "*";

	/**
	 * The pair of format 0.4.0, whose extension files list none: what a room was used
	 * for.
	 */
	static final FacetField ROOM_USE = new FacetField("use", "use", true, true, List.of(), List.of(), List.of("room"),
			true);

	public FacetField {
		facetHolds = List.copyOf(facetHolds);
		stated = List.copyOf(stated);
		kinds = List.copyOf(kinds);
		values = List.copyOf(values);
	}

	/**
	 * A pair that counts for every value of the field.
	 * @param facet the facet
	 * @param field the attribute
	 * @param facetNeedsField whether the facet may not stand without the field
	 * @param fieldNeedsFacet whether the field may not stand without the facet
	 * @param facetHolds what the facet must hold when the field is there
	 * @param stated those of {@code facetHolds} the extension's own schema requires
	 * @param kinds the kinds that take the facet
	 * @param fieldOnKindsOnly whether the field stands on these kinds only
	 */
	public FacetField(String facet, String field, boolean facetNeedsField, boolean fieldNeedsFacet,
			List<String> facetHolds, List<String> stated, List<String> kinds, boolean fieldOnKindsOnly) {
		this(facet, field, facetNeedsField, fieldNeedsFacet, facetHolds, stated, kinds, fieldOnKindsOnly, List.of());
	}

	/**
	 * Reads one row.
	 * @param row the row
	 * @param document the extension document it is from
	 * @return the pair, or null when the row is malformed
	 */
	static FacetField read(JsonNode row, JsonNode document) {
		List<String> holds = words(row.path("facetHolds"));
		List<String> kinds = words(row.path("kinds"));
		List<String> values = row.has("fieldValues") ? words(row.path("fieldValues")) : List.of();
		String facet = row.path("facet").asString("");
		String field = row.path("field").asString("");
		boolean flags = row.path("facetNeedsField").isBoolean() && row.path("fieldNeedsFacet").isBoolean()
				&& row.path("fieldOnKindsOnly").isBoolean();
		boolean noValues = values == null || (row.has("fieldValues") && values.isEmpty());
		if (facet.isEmpty() || field.isEmpty() || holds == null || kinds == null || kinds.isEmpty() || noValues
				|| !flags) {
			return null;
		}
		return new FacetField(facet, field, row.path("facetNeedsField").asBoolean(),
				row.path("fieldNeedsFacet").asBoolean(), holds, stated(facet, kinds, document), kinds,
				row.path("fieldOnKindsOnly").asBoolean(), values);
	}

	private static List<String> words(JsonNode array) {
		if (!array.isArray()) {
			return null;
		}
		List<String> out = new ArrayList<>();
		for (JsonNode word : array) {
			if (!word.isString() || word.asString().isEmpty()) {
				return null;
			}
			out.add(word.asString());
		}
		return out;
	}

	/**
	 * What every {@code +assessment} of the extension requires of this facet, in the
	 * facet's own schema or a direct {@code allOf} of it. A facet of some kinds only is
	 * not looked for on the object types that do not have it.
	 */
	private static List<String> stated(String facet, List<String> kinds, JsonNode document) {
		List<String> out = null;
		for (JsonNode attributes : document.path("extraAttributes")) {
			JsonNode assessment = attributes.path("+assessment");
			JsonNode schema = assessment.path("properties").path(facet);
			if (assessment.isMissingNode() || (schema.isMissingNode() && !kinds.contains(EVERY))) {
				continue;
			}
			List<String> required = new ArrayList<>();
			schema.path("required").forEach((name) -> required.add(name.asString("")));
			schema.path("allOf")
				.forEach((part) -> part.path("required").forEach((name) -> required.add(name.asString(""))));
			if (out == null) {
				out = required;
			}
			else {
				out.retainAll(required);
			}
		}
		return (out != null) ? out : List.of();
	}

	/**
	 * Whether a value of the field is one this pair needs the facet for.
	 */
	boolean judges(JsonNode value) {
		return this.values.isEmpty() || (value.isString() && this.values.contains(value.asString()));
	}

	boolean on(String kind) {
		return this.kinds.contains(EVERY) || (kind != null && this.kinds.contains(kind));
	}

}
