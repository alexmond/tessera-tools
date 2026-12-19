package org.alexmond.tesseratools.tessera.vocabulary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The rules the open lists of format 0.4.0 need, as the {@code vocabulary} check. In
 * 0.4.0 {@code +kind} and the {@code +assessment} facet names are open strings in the
 * schemas, so a misspelt word passes them. The words come from what the file's extensions
 * declare ({@link ExtensionVocabulary}); there is no built-in word list. Each finding's
 * path is the object id.
 * <ul>
 * <li>{@value #KIND}: a {@code +kind} word no extension declares;</li>
 * <li>{@value #FACET}: a facet name in {@code +assessment} no extension declares;</li>
 * <li>{@value #OWN_KIND}: a kind object on an object of another kind; a plan twin kind
 * ({@code twinOf}, F20) may carry the kind object of a kind it copies;</li>
 * <li>{@value #SEVERAL}: more than one kind object on one object (K4), a plan twin
 * included;</li>
 * <li>{@value #DECLARATION}: an extension's declaration is malformed.</li>
 * </ul>
 * A rule runs only when at least one extension declares the list it needs; otherwise its
 * code is listed as not checked (a format 0.3.0 extension declares none).
 */
public final class VocabularyChecks {

	/**
	 * The check name.
	 */
	public static final String NAME = "vocabulary";

	public static final String KIND = "kind-undeclared";

	public static final String FACET = "facet-undeclared";

	public static final String OWN_KIND = "kind-object-own-kind";

	public static final String SEVERAL = "kind-objects-several";

	public static final String DECLARATION = "vocabulary-declaration";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final List<ExtensionVocabulary> vocabularies;

	private final Map<String, Set<String>> kindExtensions = new LinkedHashMap<>();

	private final Map<String, Set<String>> kindObjects = new LinkedHashMap<>();

	private final Map<String, ExtensionVocabulary.Twin> twins = new LinkedHashMap<>();

	private final Set<String> facets = new LinkedHashSet<>();

	private final boolean kinds;

	private final boolean facetList;

	private VocabularyChecks(List<ExtensionVocabulary> vocabularies) {
		this.vocabularies = List.copyOf(vocabularies);
		boolean anyKinds = false;
		boolean anyFacets = false;
		for (ExtensionVocabulary vocabulary : vocabularies) {
			anyKinds |= vocabulary.declaresKinds();
			anyFacets |= vocabulary.declaresFacets();
			vocabulary.kinds().forEach((word, kindObject) -> {
				this.kindExtensions.computeIfAbsent(word, (key) -> new TreeSet<>()).add(vocabulary.extension());
				if (kindObject != null) {
					this.kindObjects.computeIfAbsent(kindObject, (key) -> new TreeSet<>()).add(word);
				}
			});
			this.twins.putAll(vocabulary.twins());
			this.facets.addAll(vocabulary.facets());
		}
		this.kinds = anyKinds;
		this.facetList = anyFacets;
	}

	/**
	 * The rules over the vocabularies of these documents.
	 * @param documentJson extension files (or GeoJSON schemas); one without a declaration
	 * adds nothing
	 * @return the rules
	 */
	public static VocabularyChecks of(List<String> documentJson) {
		List<ExtensionVocabulary> vocabularies = new ArrayList<>();
		for (String text : documentJson) {
			ExtensionVocabulary vocabulary = ExtensionVocabulary.read(text);
			if (vocabulary != null) {
				vocabularies.add(vocabulary);
			}
		}
		return new VocabularyChecks(vocabularies);
	}

	/**
	 * Whether any of the documents declares a vocabulary.
	 * @return true when at least one does
	 */
	public boolean declared() {
		return !this.vocabularies.isEmpty();
	}

	/**
	 * The check on a CityJSON file: the attributes of every CityObject.
	 * @return the check, named {@value #NAME}
	 */
	public Check cityJson() {
		return new Check() {

			@Override
			public String name() {
				return NAME;
			}

			@Override
			public CheckResult check(String text) {
				JsonNode doc;
				try {
					doc = MAPPER.readTree(text);
				}
				catch (JacksonException ex) {
					return CheckResult.of(NAME, List.of(Finding.error("json_syntax", "", ex.getOriginalMessage())),
							List.of());
				}
				List<Finding> findings = declarations();
				doc.path("CityObjects")
					.properties()
					.forEach((entry) -> findings.addAll(object(entry.getKey(), entry.getValue().path("attributes"))));
				return CheckResult.of(NAME, findings, notChecked());
			}

		};
	}

	/**
	 * The problems in the declarations themselves.
	 * @return one finding per problem
	 */
	public List<Finding> declarations() {
		List<Finding> findings = new ArrayList<>();
		for (ExtensionVocabulary vocabulary : this.vocabularies) {
			for (String problem : vocabulary.problems()) {
				findings.add(Finding.error(DECLARATION, "", "Extension '" + vocabulary.extension() + "': " + problem));
			}
		}
		return findings;
	}

	/**
	 * The rule codes this set of declarations cannot check.
	 * @return the codes, empty when every rule runs
	 */
	public List<String> notChecked() {
		List<String> codes = new ArrayList<>();
		if (!this.kinds) {
			codes.add(KIND);
			codes.add(OWN_KIND);
			codes.add(SEVERAL);
		}
		if (!this.facetList) {
			codes.add(FACET);
		}
		return codes;
	}

	/**
	 * The rules on one CityObject's attributes.
	 * @param id the object id
	 * @param attributes its {@code attributes}
	 * @return the findings
	 */
	public List<Finding> object(String id, JsonNode attributes) {
		List<Finding> findings = new ArrayList<>();
		if (!attributes.isObject()) {
			return findings;
		}
		if (this.kinds) {
			kindRules(id, attributes, findings);
		}
		findings.addAll(facets(id, attributes.get("+assessment"), "+assessment"));
		return findings;
	}

	/**
	 * The facet rule on one assessment object.
	 * @param id the object id
	 * @param assessment the assessment object, or null
	 * @param label how the assessment is named in the file ({@code +assessment}, or
	 * {@code assessment} in a GeoJSON file)
	 * @return the findings
	 */
	public List<Finding> facets(String id, JsonNode assessment, String label) {
		List<Finding> findings = new ArrayList<>();
		if (!this.facetList || assessment == null || !assessment.isObject()) {
			return findings;
		}
		assessment.propertyNames().forEach((facet) -> {
			if (!this.facets.contains(facet)) {
				findings.add(Finding.error(FACET, id,
						"Facet '" + facet + "' in " + label
								+ " is not declared by any of the file's extensions; declared: "
								+ String.join(", ", this.facets)));
			}
		});
		return findings;
	}

	private void kindRules(String id, JsonNode attributes, List<Finding> findings) {
		JsonNode kindNode = attributes.get("+kind");
		String kind = (kindNode != null && kindNode.isString()) ? kindNode.asString() : null;
		if (kind != null && !this.kindExtensions.containsKey(kind)) {
			findings.add(Finding.error(KIND, id, "+kind '" + kind
					+ "' is not declared by any of the file's extensions; declared: " + words(this.kindExtensions)));
		}
		List<String> present = new ArrayList<>();
		attributes.propertyNames().forEach((name) -> {
			if (this.kindObjects.containsKey(name)) {
				present.add(name);
			}
		});
		if (present.size() > 1) {
			findings.add(Finding.error(SEVERAL, id, "The object has " + present.size() + " kind objects ("
					+ String.join(", ", present) + "); an object has at most one (K4)"));
		}
		ExtensionVocabulary.Twin twin = (kind != null) ? this.twins.get(kind) : null;
		for (String kindObject : present) {
			Set<String> owners = this.kindObjects.get(kindObject);
			if (twin != null) {
				if (owners.stream().noneMatch(twin.kinds()::contains)) {
					findings.add(Finding.error(OWN_KIND, id,
							"Kind object " + kindObject + " belongs to kind " + String.join(" or ", owners)
									+ ", but the object's +kind '" + kind + "' is a plan twin of "
									+ String.join(", ", twin.kinds()) + " and may carry only their kind object (F20)"));
				}
			}
			else if (kind == null || !owners.contains(kind)) {
				findings.add(Finding.error(OWN_KIND, id,
						"Kind object " + kindObject + " belongs to kind " + String.join(" or ", owners)
								+ ", but the object's +kind is " + ((kind != null) ? "'" + kind + "'" : "not given")));
			}
		}
	}

	private static String words(Map<String, Set<String>> words) {
		return words.isEmpty() ? "none" : String.join(", ", words.keySet());
	}

}
