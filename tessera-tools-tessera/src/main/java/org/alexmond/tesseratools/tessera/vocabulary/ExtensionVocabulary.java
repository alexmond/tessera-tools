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
 *     "building": {}
 *   },
 *   "facets": ["object", "position", "shape"]
 * }
 * </pre>
 *
 * A kind with no {@code kindObject} has none. {@code kinds} and {@code facets} are each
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

	private final Set<String> facets;

	private final boolean declaresKinds;

	private final boolean declaresFacets;

	private final List<String> problems;

	private ExtensionVocabulary(String extension, Map<String, String> kinds, boolean declaresKinds, Set<String> facets,
			boolean declaresFacets, List<String> problems) {
		this.extension = extension;
		this.kinds = Collections.unmodifiableMap(kinds);
		this.declaresKinds = declaresKinds;
		this.facets = Collections.unmodifiableSet(facets);
		this.declaresFacets = declaresFacets;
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
		Set<String> facets = new LinkedHashSet<>();
		if (!member.isObject()) {
			problems.add(MEMBER + " is not an object");
			return new ExtensionVocabulary(name, kinds, false, facets, false, problems);
		}
		JsonNode kindNode = member.get("kinds");
		if (kindNode != null) {
			readKinds(kindNode, kinds, problems);
		}
		JsonNode facetNode = member.get("facets");
		if (facetNode != null) {
			readFacets(facetNode, facets, problems);
		}
		return new ExtensionVocabulary(name, kinds, kindNode != null, facets, facetNode != null, problems);
	}

	private static void readKinds(JsonNode node, Map<String, String> kinds, List<String> problems) {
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
		});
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
	 * What is wrong with the declaration itself.
	 * @return one line per problem, empty when none
	 */
	public List<String> problems() {
		return this.problems;
	}

}
