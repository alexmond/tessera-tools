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
 * ({@code twinOf}) may carry the kind object of a kind it copies;</li>
 * <li>{@value #SEVERAL}: more than one kind object on one object (K4), a plan twin
 * included;</li>
 * <li>{@value #FACET_MISSING}: a field without the facet that judges it, for example a
 * {@code +material} without {@code +assessment.material};</li>
 * <li>{@value #FIELD_MISSING}: a facet without the field it judges, for example a
 * {@code +assessment.diameter} without {@code +diameter_m};</li>
 * <li>{@value #FACET_INCOMPLETE}: a field whose facet does not hold what it must, for
 * example its {@code basis};</li>
 * <li>{@value #PAIR_KIND}: a field or a facet on an object of another kind, for example a
 * {@code +use} on a {@code passage}, which is a BuildingRoom too;</li>
 * <li>{@value #DECLARATION}: an extension's declaration is malformed.</li>
 * </ul>
 * A rule runs only when at least one extension declares the list it needs; otherwise its
 * code is listed as not checked (a format 0.3.0 extension declares none). The four rules
 * on a field and its facet run on the pairs the extensions list
 * ({@link ExtensionVocabulary#facetFields}); without a pair there is nothing to check, so
 * they are not listed. An extension file cannot state a rule between two attributes, so
 * on a publication copy validated alone nothing else reports these. On a main file and
 * its GeoJSON file the format's JSON Schemas do ({@link #leavingPairsToTheSchemas}).
 *
 * <p>
 * The rules read {@code +} names ({@code +kind}, {@code +assessment}, {@code +street}).
 * On a Tessera model ({@link #readingPlainNames}) and in {@link #geoJson} they read an
 * object whose attributes have no {@code +} name in plain names ({@code kind},
 * {@code assessment}, {@code street}), as a main CityJSON file and a GeoJSON feature
 * write them. A plain attribute of a foreign file is not read.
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

	public static final String FACET_MISSING = "facet-missing";

	public static final String FIELD_MISSING = "field-missing";

	public static final String FACET_INCOMPLETE = "facet-incomplete";

	public static final String PAIR_KIND = "facet-field-own-kind";

	public static final String DECLARATION = "vocabulary-declaration";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final List<ExtensionVocabulary> vocabularies;

	private final Map<String, Set<String>> kindExtensions = new LinkedHashMap<>();

	private final Map<String, Set<String>> kindObjects = new LinkedHashMap<>();

	private final Map<String, ExtensionVocabulary.Twin> twins = new LinkedHashMap<>();

	private final Set<String> facets = new LinkedHashSet<>();

	private final boolean kinds;

	private final boolean facetList;

	private final Set<FacetField> pairs = new LinkedHashSet<>();

	private final boolean plain;

	private final boolean plainPairs;

	private VocabularyChecks(List<ExtensionVocabulary> vocabularies, boolean plain, boolean plainPairs) {
		this.vocabularies = List.copyOf(vocabularies);
		this.plain = plain;
		this.plainPairs = plainPairs;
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
			this.pairs.addAll(vocabulary.facetFields());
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
		return new VocabularyChecks(vocabularies, false, true);
	}

	/**
	 * The same rules on a Tessera model's main CityJSON file, which writes plain names:
	 * an object with no {@code +} attribute is read in plain names.
	 * @return the rules
	 */
	public VocabularyChecks readingPlainNames() {
		return new VocabularyChecks(this.vocabularies, true, this.plainPairs);
	}

	/**
	 * The same rules without the pairs of a field and its facet on objects in plain
	 * names: for a run that checks these files against the format's JSON Schemas too,
	 * which state the pairs, so that a fault is reported once.
	 * @return the rules
	 */
	public VocabularyChecks leavingPairsToTheSchemas() {
		return new VocabularyChecks(this.vocabularies, this.plain, false);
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
	 * The check on a model's GeoJSON file: the properties of every feature, in plain
	 * names. A finding's path is the feature's {@code properties.id}, else its
	 * {@code id}, else {@code /features/N}.
	 * @return the check, named {@value #NAME}
	 */
	public Check geoJson() {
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
				JsonNode features = doc.path("features");
				for (int i = 0; i < features.size(); i++) {
					JsonNode properties = features.get(i).path("properties");
					findings.addAll(object(featureId(features.get(i), i), properties, true));
				}
				return CheckResult.of(NAME, findings, notChecked());
			}

		};
	}

	private static String featureId(JsonNode feature, int index) {
		for (JsonNode id : List.of(feature.path("properties").path("id"), feature.path("id"))) {
			if (id.isString() || id.isNumber()) {
				return id.asString();
			}
		}
		return "/features/" + index;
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
	 * The rules on one CityObject's attributes: in {@code +} names, or in plain names
	 * when these rules read them ({@link #readingPlainNames}) and no attribute has a
	 * {@code +} name.
	 * @param id the object id
	 * @param attributes its {@code attributes}
	 * @return the findings
	 */
	public List<Finding> object(String id, JsonNode attributes) {
		return object(id, attributes, this.plain);
	}

	private List<Finding> object(String id, JsonNode attributes, boolean readPlain) {
		List<Finding> findings = new ArrayList<>();
		if (!attributes.isObject()) {
			return findings;
		}
		boolean plus = !readPlain;
		for (String name : attributes.propertyNames()) {
			plus |= name.startsWith("+");
		}
		String prefix = plus ? "+" : "";
		if (this.kinds) {
			kindRules(id, attributes, prefix, findings);
		}
		findings.addAll(facets(id, attributes.get(prefix + "assessment"), prefix + "assessment"));
		if (plus || this.plainPairs) {
			this.pairs.forEach((pair) -> pairRules(pair, id, attributes, prefix, findings));
		}
		return findings;
	}

	/**
	 * The rules on one pair of a field and its facet, as the core's profile schemas state
	 * them. On an object of another kind only the kind is reported: adding the missing
	 * half would not help there.
	 */
	private static void pairRules(FacetField pair, String id, JsonNode attributes, String prefix,
			List<Finding> findings) {
		boolean field = attributes.has(prefix + pair.field());
		JsonNode facet = attributes.path(prefix + "assessment").path(pair.facet());
		boolean judged = !facet.isMissingNode();
		String fieldName = prefix + pair.field();
		String facetName = prefix + "assessment." + pair.facet();
		JsonNode kind = attributes.path(prefix + "kind");
		boolean needed = field && pair.judges(attributes.path(prefix + pair.field()));
		boolean wrongField = field && pair.fieldOnKindsOnly();
		if ((judged || wrongField) && !pair.on(kind.isString() ? kind.asString() : null)) {
			String carried = (wrongField && judged) ? fieldName + " and " + facetName
					: wrongField ? fieldName : facetName;
			findings.add(Finding.error(PAIR_KIND, id,
					"Object '" + id + "' has " + carried + ", but its " + prefix + "kind is "
							+ (kind.isString() ? "'" + kind.asString() + "'" : "not given") + "; only "
							+ String.join(" or ", pair.kinds()) + " has it"));
		}
		else if (needed && !judged && pair.fieldNeedsFacet()) {
			findings.add(Finding.error(FACET_MISSING, id,
					"Object '" + id + "' has " + fieldName + " but no " + facetName + "; it needs its judgement"
							+ (pair.facetHolds().isEmpty() ? "" : " (" + String.join(", ", pair.facetHolds()) + ")")));
		}
		else if (judged && !field && pair.facetNeedsField()) {
			findings.add(Finding.error(FIELD_MISSING, id,
					"Object '" + id + "' has " + facetName + " but has no " + fieldName + " for it to judge"));
		}
		else if (needed && facet.isObject()) {
			List<String> missing = pair.facetHolds()
				.stream()
				.filter((name) -> !facet.has(name) && (prefix.isEmpty() || !pair.stated().contains(name)))
				.toList();
			if (!missing.isEmpty()) {
				findings.add(Finding.error(FACET_INCOMPLETE, id, "Object '" + id + "' has " + fieldName + ", but its "
						+ facetName + " has no " + String.join(", ", missing)));
			}
		}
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

	/**
	 * The kind rules on one object. A kind object is named {@code +name} in the
	 * vocabulary and in the messages, whatever form the object writes it in.
	 */
	private void kindRules(String id, JsonNode attributes, String prefix, List<Finding> findings) {
		String kindName = prefix + "kind";
		JsonNode kindNode = attributes.get(kindName);
		String kind = (kindNode != null && kindNode.isString()) ? kindNode.asString() : null;
		if (kind != null && !this.kindExtensions.containsKey(kind)) {
			findings.add(Finding.error(KIND, id, kindName + " '" + kind
					+ "' is not declared by any of the file's extensions; declared: " + words(this.kindExtensions)));
		}
		List<String> present = new ArrayList<>();
		attributes.propertyNames().forEach((name) -> {
			String plusName = prefix.isEmpty() ? "+" + name : name;
			if (name.startsWith(prefix) && this.kindObjects.containsKey(plusName)) {
				present.add(plusName);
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
									+ ", but the object's " + kindName + " '" + kind + "' is a plan twin of "
									+ String.join(", ", twin.kinds()) + " and may carry only their kind object"));
				}
			}
			else if (kind == null || !owners.contains(kind)) {
				findings.add(Finding.error(OWN_KIND, id,
						"Kind object " + kindObject + " belongs to kind " + String.join(" or ", owners)
								+ ", but the object's " + kindName + " is "
								+ ((kind != null) ? "'" + kind + "'" : "not given")));
			}
		}
	}

	private static String words(Map<String, Set<String>> words) {
		return words.isEmpty() ? "none" : String.join(", ", words.keySet());
	}

}
