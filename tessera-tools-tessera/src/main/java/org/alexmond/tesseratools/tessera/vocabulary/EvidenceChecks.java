package org.alexmond.tesseratools.tessera.vocabulary;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.networknt.schema.SchemaException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.alexmond.tesseratools.cjval.ExtensionRefException;
import org.alexmond.tesseratools.cjval.schema.ExtensionRefs;
import org.alexmond.tesseratools.cjval.schema.SchemaMessages;
import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The {@code evidence} check: a foreign file that uses only the tessera evidence layer
 * ({@code tessera-evidence}). In a CityJSON file that is {@code +assessment} and
 * {@code +dating} on a CityObject and {@code +sources} at the root; the extension's own
 * schema is applied by cjval. In a GeoJSON file it is {@code properties.assessment},
 * {@code properties.dating} and a {@code sources} member, checked against the evidence
 * layer's GeoJSON schema, which the caller supplies.
 * <ul>
 * <li>{@value #BEYOND} (warning): a {@code +} name in a CityJSON file outside the
 * evidence layer; another extension may sit beside the layer, so this does not make the
 * file invalid;</li>
 * <li>{@value #SCHEMA}: a GeoJSON file that fails the evidence schema;</li>
 * <li>the facet rule of {@link VocabularyChecks} on each GeoJSON feature, with the facet
 * names the schema declares.</li>
 * </ul>
 */
public final class EvidenceChecks {

	/**
	 * The check name.
	 */
	public static final String NAME = "evidence";

	public static final String BEYOND = "beyond-evidence";

	public static final String SCHEMA = "evidence-schema";

	private static final Set<String> ATTRIBUTES = Set.of("+assessment", "+dating");

	private static final Set<String> ROOT = Set.of("+sources");

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private EvidenceChecks() {
	}

	/**
	 * The check on a CityJSON file: no {@code +} name outside the evidence layer.
	 * @return the check, named {@value #NAME}
	 */
	public static Check cityJson() {
		return new Check() {

			@Override
			public String name() {
				return NAME;
			}

			@Override
			public CheckResult check(String text) {
				JsonNode doc = parse(text);
				if (doc == null) {
					return syntax(text);
				}
				List<Finding> findings = new ArrayList<>();
				doc.propertyNames().forEach((name) -> {
					if (name.startsWith("+") && !ROOT.contains(name)) {
						findings.add(Finding.warning(BEYOND, "", "Root property " + name
								+ " is not part of the evidence layer (" + String.join(", ", ROOT) + ")"));
					}
				});
				doc.path("CityObjects")
					.properties()
					.forEach((entry) -> entry.getValue().path("attributes").propertyNames().forEach((name) -> {
						if (name.startsWith("+") && !ATTRIBUTES.contains(name)) {
							findings.add(Finding.warning(BEYOND, entry.getKey(),
									"Attribute " + name + " is not part of the evidence layer (+assessment, +dating)"));
						}
					}));
				return CheckResult.of(NAME, findings, List.of());
			}

		};
	}

	/**
	 * The check on a GeoJSON file against the evidence layer's GeoJSON schema.
	 * @param schemaJson the schema text; a {@code tesseraVocabulary} member at its top
	 * gives the facet names
	 * @return the check, named {@value #NAME}
	 * @throws IllegalArgumentException when the schema is not JSON
	 * @throws ExtensionRefException when the schema refers to another file
	 */
	public static Check geoJson(String schemaJson) {
		JsonNode schema = parse(schemaJson);
		if (schema == null || !schema.isObject()) {
			throw new IllegalArgumentException("The evidence schema is not a JSON object");
		}
		String id = schema.path("$id").asString("");
		ExtensionRefs.checkSelfContained(schema, id.isEmpty() ? "the evidence schema" : id);
		VocabularyChecks vocabulary = VocabularyChecks.of(List.of(schemaJson));
		return new Check() {

			@Override
			public String name() {
				return NAME;
			}

			@Override
			public CheckResult check(String text) {
				JsonNode doc = parse(text);
				if (doc == null) {
					return syntax(text);
				}
				List<Finding> findings = vocabulary.declarations();
				for (String error : validate(schema, doc, id)) {
					findings.add(Finding.error(SCHEMA, "", error));
				}
				JsonNode features = doc.path("features");
				for (int i = 0; i < features.size(); i++) {
					JsonNode properties = features.get(i).path("properties");
					findings.addAll(vocabulary.facets(featureId(features.get(i), i), properties.get("assessment"),
							"assessment"));
				}
				List<String> notChecked = vocabulary.notChecked().contains(VocabularyChecks.FACET)
						? List.of(VocabularyChecks.FACET) : List.of();
				return CheckResult.of(NAME, findings, notChecked);
			}

		};
	}

	private static List<String> validate(JsonNode schema, JsonNode doc, String id) {
		try {
			return SchemaMessages.validate(schema, doc, 20, null);
		}
		catch (SchemaException ex) {
			throw new ExtensionRefException(id, "(unknown)", "which could not be loaded (" + ex.getMessage() + ")");
		}
	}

	private static String featureId(JsonNode feature, int index) {
		JsonNode id = feature.get("id");
		if (id != null && (id.isString() || id.isNumber())) {
			return id.asString();
		}
		return "/features/" + index;
	}

	private static JsonNode parse(String text) {
		try {
			return MAPPER.readTree(text);
		}
		catch (JacksonException ex) {
			return null;
		}
	}

	private static CheckResult syntax(String text) {
		String message;
		try {
			MAPPER.readTree(text);
			message = "Not JSON";
		}
		catch (JacksonException ex) {
			message = ex.getOriginalMessage();
		}
		return CheckResult.of(NAME, List.of(Finding.error("json_syntax", "", message)), List.of());
	}

}
