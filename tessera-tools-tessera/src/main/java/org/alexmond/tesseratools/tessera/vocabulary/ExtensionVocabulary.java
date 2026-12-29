package org.alexmond.tesseratools.tessera.vocabulary;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The words one extension declares for the open lists of format 0.4.0: its {@code +kind}
 * words, the kind object of each, and its {@code +assessment} facet names. This class is
 * the one place that knows where an extension writes them; the rules in
 * {@link VocabularyChecks} only see this type.
 *
 * <p>
 * Proposed place: a top-level member {@value #MEMBER} of the extension file (CityJSON
 * Extension 2.0: the extension schema has no {@code additionalProperties: false} at the
 * top, so it permits an extra member):
 *
 * <pre>
 * "tesseraVocabulary": {
 *   "kinds": {
 *     "theatre": {"kindObject": "+theatre"},
 *     "odeion": {"kindObject": "+theatre"},
 *     "building": {},
 *     "corridor": {"twinOf": {"field": "corridor_of", "kinds": ["street"]}}
 *   },
 *   "facets": ["object", "position", "shape", "material"],
 *   "facetFields": [{"facet": "material", "field": "material", "facetNeedsField": false,
 *     "fieldNeedsFacet": true, "facetHolds": ["evidence", "basis"], "kinds": ["*"],
 *     "fieldOnKindsOnly": false}]
 * }
 * </pre>
 *
 * A kind with no {@code kindObject} has none. A kind with {@code twinOf} is a plan twin:
 * it names its source in {@code field}, copies one of {@code kinds}, and may carry the
 * kind object of that source kind. {@code facetFields} (format 0.5.0) lists the pairs of
 * an attribute and the facet that judges it ({@link FacetField}); a row may hold
 * {@code fieldValues} (format 0.6.0), the values that need the facet. Each member is
 * optional; an extension declares only what it brings. The same member may sit at the top
 * of a GeoJSON JSON Schema, where it is an unknown keyword that validators ignore.
 */
public final class ExtensionVocabulary {

	/**
	 * The top-level member of the extension file.
	 */
	public static final String MEMBER = "tesseraVocabulary";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final String extension;

	private final Map<String, String> kinds;

	private final Map<String, Twin> twins;

	private final Set<String> facets;

	private final boolean declaresKinds;

	private final boolean declaresFacets;

	private final List<FacetField> facetFields;

	private final List<String> problems;

	private ExtensionVocabulary(String extension, Map<String, String> kinds, Map<String, Twin> twins,
			boolean declaresKinds, Set<String> facets, boolean declaresFacets, List<FacetField> facetFields,
			List<String> problems) {
		this.extension = extension;
		this.kinds = Collections.unmodifiableMap(kinds);
		this.twins = Collections.unmodifiableMap(twins);
		this.declaresKinds = declaresKinds;
		this.facets = Collections.unmodifiableSet(facets);
		this.declaresFacets = declaresFacets;
		this.facetFields = List.copyOf(facetFields);
		this.problems = List.copyOf(problems);
	}

	/**
	 * Reads the declaration of one extension (or GeoJSON schema).
	 * @param documentJson the extension file text
	 * @return the vocabulary, or null when the document has no {@value #MEMBER}
	 */
	public static ExtensionVocabulary read(String documentJson) {
		JsonNode document;
		try {
			document = MAPPER.readTree(documentJson);
		}
		catch (JacksonException ex) {
			return null;
		}
		return read(document);
	}

	/**
	 * Reads the declaration of one extension (or GeoJSON schema).
	 * @param document the extension document
	 * @return the vocabulary, or null when the document has no {@value #MEMBER}
	 */
	public static ExtensionVocabulary read(JsonNode document) {
		JsonNode member = document.get(MEMBER);
		if (member == null) {
			return null;
		}
		String name = document.path("name").asString("");
		if (name.isEmpty()) {
			name = document.path("$id").asString("");
		}
		List<String> problems = new ArrayList<>();
		Map<String, String> kinds = new LinkedHashMap<>();
		Map<String, Twin> twins = new LinkedHashMap<>();
		Set<String> facets = new LinkedHashSet<>();
		if (!member.isObject()) {
			problems.add(MEMBER + " is not an object");
			return new ExtensionVocabulary(name, kinds, twins, false, facets, false, List.of(), problems);
		}
		JsonNode kindNode = member.get("kinds");
		if (kindNode != null) {
			readKinds(kindNode, kinds, twins, problems);
		}
		JsonNode facetNode = member.get("facets");
		if (facetNode != null) {
			readFacets(facetNode, facets, problems);
		}
		List<FacetField> facetFields = new ArrayList<>();
		JsonNode pairNode = member.get("facetFields");
		if (pairNode != null) {
			readFacetFields(pairNode, document, facetFields, problems);
		}
		else if (facets.contains("use") && declaresAttribute(document, "+use")) {
			facetFields.add(FacetField.ROOM_USE);
		}
		return new ExtensionVocabulary(name, kinds, twins, kindNode != null, facets, facetNode != null, facetFields,
				problems);
	}

	private static boolean declaresAttribute(JsonNode document, String name) {
		for (JsonNode attributes : document.path("extraAttributes")) {
			if (attributes.has(name)) {
				return true;
			}
		}
		return false;
	}

	private static void readFacetFields(JsonNode node, JsonNode document, List<FacetField> facetFields,
			List<String> problems) {
		if (!node.isArray()) {
			problems.add(MEMBER + ".facetFields is not an array");
			return;
		}
		for (JsonNode row : node) {
			FacetField pair = FacetField.read(row, document);
			if (pair != null) {
				facetFields.add(pair);
			}
			else {
				problems.add(MEMBER + ".facetFields holds a row that is not {\"facet\", \"field\", \"facetNeedsField\","
						+ " \"fieldNeedsFacet\", \"facetHolds\", \"kinds\", \"fieldOnKindsOnly\"}, with or without \"fieldValues\": "
						+ row);
			}
		}
	}

	private static void readKinds(JsonNode node, Map<String, String> kinds, Map<String, Twin> twins,
			List<String> problems) {
		if (!node.isObject()) {
			problems.add(MEMBER + ".kinds is not an object");
			return;
		}
		node.properties().forEach((entry) -> {
			JsonNode kindObject = entry.getValue().get("kindObject");
			if (!entry.getValue().isObject()) {
				problems.add(MEMBER + ".kinds." + entry.getKey() + " is not an object");
			}
			else if (kindObject != null && !(kindObject.isString() && kindObject.asString().startsWith("+"))) {
				problems.add(MEMBER + ".kinds." + entry.getKey() + ".kindObject is not a \"+\" attribute name");
			}
			kinds.put(entry.getKey(), (kindObject != null && kindObject.isString()) ? kindObject.asString() : null);
			JsonNode twinOf = entry.getValue().get("twinOf");
			if (twinOf != null) {
				Twin twin = twin(twinOf);
				if (twin == null) {
					problems.add(MEMBER + ".kinds." + entry.getKey()
							+ ".twinOf is not {\"field\": a name, \"kinds\": a list of kind words}");
				}
				else if (kindObject != null) {
					problems.add(MEMBER + ".kinds." + entry.getKey()
							+ " has both twinOf and kindObject; a twin carries its source's kind object");
				}
				else {
					twins.put(entry.getKey(), twin);
				}
			}
		});
	}

	private static Twin twin(JsonNode node) {
		JsonNode field = node.get("field");
		JsonNode kinds = node.get("kinds");
		if (!node.isObject() || field == null || !field.isString() || field.asString().isEmpty() || kinds == null
				|| !kinds.isArray() || kinds.isEmpty()) {
			return null;
		}
		List<String> words = new ArrayList<>();
		for (JsonNode kind : kinds) {
			if (!kind.isString()) {
				return null;
			}
			words.add(kind.asString());
		}
		return new Twin(field.asString(), words);
	}

	private static void readFacets(JsonNode node, Set<String> facets, List<String> problems) {
		if (!node.isArray()) {
			problems.add(MEMBER + ".facets is not an array");
			return;
		}
		for (JsonNode facet : node) {
			if (facet.isString()) {
				facets.add(facet.asString());
			}
			else {
				problems.add(MEMBER + ".facets holds a value that is not a string: " + facet);
			}
		}
	}

	/**
	 * The extension's {@code name} (for a GeoJSON schema, its {@code $id}).
	 * @return the name, or an empty string
	 */
	public String extension() {
		return this.extension;
	}

	/**
	 * The kind words and the kind object of each.
	 * @return word to kind object ({@code +name}), or to null for a kind without one
	 */
	public Map<String, String> kinds() {
		return this.kinds;
	}

	/**
	 * The plan twin kinds ({@code twinOf}): each also appears in {@link #kinds()}, with
	 * no kind object of its own.
	 * @return twin kind to its link field and source kinds
	 */
	public Map<String, Twin> twins() {
		return this.twins;
	}

	/**
	 * Whether the extension declares a kind list (it may be empty).
	 * @return true when {@code kinds} is present
	 */
	public boolean declaresKinds() {
		return this.declaresKinds;
	}

	/**
	 * The facet names.
	 * @return the names, in order
	 */
	public Set<String> facets() {
		return this.facets;
	}

	/**
	 * Whether the extension declares a facet list (it may be empty).
	 * @return true when {@code facets} is present
	 */
	public boolean declaresFacets() {
		return this.declaresFacets;
	}

	/**
	 * The pairs of an attribute and the facet that judges it. An extension with no
	 * {@code facetFields} (format 0.4.0) that has the attribute {@code +use} and the
	 * facet {@code use} gives that one pair: a room and what it was used for.
	 * @return the pairs, in order; empty when it brings none
	 */
	public List<FacetField> facetFields() {
		return this.facetFields;
	}

	/**
	 * What is wrong with the declaration itself.
	 * @return one line per problem, empty when none
	 */
	public List<String> problems() {
		return this.problems;
	}

	/**
	 * A plan twin kind: the field that names its source feature and the kinds it copies.
	 *
	 * @param field the link field, for example {@code corridor_of}
	 * @param kinds the source kinds
	 */
	public record Twin(String field, List<String> kinds) {

		public Twin {
			kinds = List.copyOf(kinds);
		}

	}

}
