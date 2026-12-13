package org.alexmond.tesseratools.cjval;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.check.ExtensionCheck;
import org.alexmond.tesseratools.cjval.check.MaterialCheck;
import org.alexmond.tesseratools.cjval.check.ParentCheck;
import org.alexmond.tesseratools.cjval.check.RootPropertyCheck;
import org.alexmond.tesseratools.cjval.check.SemanticsCheck;
import org.alexmond.tesseratools.cjval.check.TextureCheck;
import org.alexmond.tesseratools.cjval.check.VertexCheck;
import org.alexmond.tesseratools.cjval.json.DuplicateKeys;
import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.cjval.schema.CityJsonSchemas;
import org.alexmond.tesseratools.cjval.schema.SchemaMessages;

/**
 * CityJSON validator. The check order and early returns match cjval 0.10.0. This
 * library's own version is {@code 0.1.0}; it is a port of that release.
 */
public final class CjValidator {

	/**
	 * Version written into a {@code --report}. The ported behaviour is cjval 0.10.0.
	 */
	public static final String LIBRARY_VERSION = "0.1.0";

	private static final List<String> ERRORS = List.of("json_syntax", "schema", "extensions",
			"parents_children_consistency", "wrong_vertex_index", "semantics_arrays", "textures", "materials");

	private static final List<String> WARNINGS = List.of("extra_root_properties", "duplicate_vertices",
			"unused_vertices");

	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

	private JsonNode city = Jsons.mapper().nullNode();

	private final List<JsonNode> extensions = new ArrayList<>();

	private String syntaxError;

	private boolean duplicateKeys;

	private boolean cityJson = true;

	private boolean feature;

	private int versionFile;

	private String schemaVersion = "-1";

	private CjValidator() {
	}

	/**
	 * Reads a CityJSON document. Broken JSON is stored and reported by
	 * {@link #validate()}.
	 * @param json the file text
	 * @return a validator for that text
	 */
	public static CjValidator fromString(String json) {
		CjValidator validator = new CjValidator();
		validator.readCity(json);
		return validator;
	}

	/**
	 * Adds one extension document. The library does not download extensions.
	 * @param extensionJson the extension file text
	 */
	public void addExtension(String extensionJson) {
		try {
			this.extensions.add(Jsons.mapper().readTree(extensionJson));
		}
		catch (JacksonException ex) {
			throw new IllegalArgumentException(ex.getMessage(), ex);
		}
	}

	/**
	 * Replaces the current document with one CityJSONFeature line. The parent file's
	 * version, extensions, and duplicate-key flag stay as they were.
	 * @param featureJson one feature object
	 */
	public void readFeature(String featureJson) {
		JsonNode node;
		try {
			node = Jsons.mapper().readTree(featureJson);
		}
		catch (JacksonException ex) {
			throw new IllegalArgumentException(ex.getMessage(), ex);
		}
		if (!"CityJSONFeature".equals(Jsons.text(node, "type"))) {
			throw new IllegalArgumentException("Not a CityJSONFeature object");
		}
		this.city = node;
		this.feature = true;
	}

	/**
	 * Runs every check. A syntax error, a schema error, or an extension error stops the
	 * run. Warnings run only when every error check passed.
	 * @return check name to summary, in cjval's order
	 */
	public Map<String, ValSummary> validate() {
		Map<String, ValSummary> results = newChecks();
		if (this.syntaxError != null) {
			results.get("json_syntax").addError(this.syntaxError);
			return results;
		}
		results.get("json_syntax").markValid();
		if (!passSchema(results) || !passExtensions(results)) {
			return results;
		}
		structural(results);
		warnings(results);
		return results;
	}

	/**
	 * Whether every error check passed. Warnings do not count.
	 * @return false when any error check failed
	 */
	public boolean isValid() {
		Map<String, ValSummary> results = validate();
		for (String name : ERRORS) {
			if (results.get(name).hasErrors()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Builds the report cjval prints for {@code --report}.
	 * @param file the name to store; this method does not read it
	 * @return the report
	 */
	public CjReport getReport(String file) {
		Map<String, ValSummary> results = validate();
		CheckResults checks = new CheckResults();
		boolean errors = false;
		boolean warningsFound = false;
		for (Map.Entry<String, ValSummary> entry : results.entrySet()) {
			boolean warning = WARNINGS.contains(entry.getKey());
			if (entry.getValue().hasErrors()) {
				if (warning) {
					warningsFound = true;
				}
				else {
					errors = true;
				}
			}
			Map<String, ValSummary> target = warning ? checks.getWarnings() : checks.getErrors();
			target.put(entry.getKey(), entry.getValue());
		}
		return new CjReport("cjval_report", LIBRARY_VERSION, file, OffsetDateTime.now().format(STAMP), !errors,
				warningsFound, checks);
	}

	/**
	 * Names and urls declared in the file's {@code extensions} object.
	 * @return the map, or null when the file declares none
	 */
	public Map<String, String> getExtensionUrls() {
		ObjectNode declared = Jsons.object(this.city, "extensions");
		if (declared == null || declared.isEmpty()) {
			return null;
		}
		Map<String, String> urls = new LinkedHashMap<>();
		declared.properties().forEach((entry) -> {
			JsonNode url = entry.getValue().get("url");
			if (url != null && url.isTextual()) {
				urls.put(entry.getKey(), url.asText());
			}
		});
		return urls.isEmpty() ? null : urls;
	}

	public boolean isCityJson() {
		return this.cityJson;
	}

	public boolean isEmptyCityJson() {
		ObjectNode objects = Jsons.object(this.city, "CityObjects");
		ArrayNode vertices = Jsons.array(this.city, "vertices");
		return objects != null && objects.isEmpty() && vertices != null && vertices.isEmpty();
	}

	public boolean isCityJsonFeature() {
		return this.feature;
	}

	public int getInputCityJsonVersion() {
		return this.versionFile;
	}

	public String getCityJsonSchemaVersion() {
		return this.schemaVersion;
	}

	public String getCjseqFeatureId() {
		if (!this.feature) {
			return "";
		}
		String id = Jsons.text(this.city, "id");
		return (id != null) ? id : "";
	}

	private void readCity(String json) {
		try {
			this.city = Jsons.mapper().readTree(json);
		}
		catch (JacksonException ex) {
			this.syntaxError = ex.getMessage();
			this.cityJson = false;
			return;
		}
		if ("CityJSON".equals(Jsons.text(this.city, "type"))) {
			this.versionFile = versionCode(Jsons.text(this.city, "version"));
			if (this.versionFile != 0) {
				this.schemaVersion = CityJsonSchemas.versionOf(this.versionFile);
			}
		}
		else {
			this.cityJson = false;
		}
		this.duplicateKeys = DuplicateKeys.inCityObjects(json);
	}

	private boolean passSchema(Map<String, ValSummary> results) {
		List<String> errors = schemaErrors();
		if (!errors.isEmpty()) {
			record(results.get("schema"), errors);
			return false;
		}
		if (this.duplicateKeys) {
			results.get("schema").addError("Duplicate keys in 'CityObjects'");
			return false;
		}
		results.get("schema").markValid();
		return true;
	}

	private List<String> schemaErrors() {
		if (!this.cityJson) {
			return List.of("Not a CityJSON file");
		}
		if (!this.feature && this.versionFile == 0) {
			return List.of("CityJSON version " + shownVersion()
					+ " not supported (or missing) [only \"1.0\", \"1.1\", \"2.0\"]");
		}
		JsonNode schema = this.feature ? CityJsonSchemas.cityJsonFeature(this.versionFile)
				: CityJsonSchemas.cityJson(this.versionFile);
		return SchemaMessages.validate(schema, this.city, this.versionFile, null);
	}

	private String shownVersion() {
		JsonNode version = this.city.get("version");
		if (version == null || version.isNull()) {
			return "null";
		}
		if (version.isTextual()) {
			return "\"" + version.asText() + "\"";
		}
		return version.toString();
	}

	private boolean passExtensions(Map<String, ValSummary> results) {
		List<String> errors = ExtensionCheck.check(this.city, this.versionFile, this.extensions);
		if (!errors.isEmpty()) {
			record(results.get("extensions"), errors);
			return false;
		}
		results.get("extensions").markValid();
		return true;
	}

	private void structural(Map<String, ValSummary> results) {
		record(results.get("parents_children_consistency"), ParentCheck.check(this.city));
		record(results.get("wrong_vertex_index"), VertexCheck.wrong(this.city));
		record(results.get("semantics_arrays"), SemanticsCheck.check(this.city));
		record(results.get("textures"), TextureCheck.check(this.city));
		record(results.get("materials"), MaterialCheck.check(this.city));
	}

	private void warnings(Map<String, ValSummary> results) {
		for (ValSummary summary : results.values()) {
			if (summary.hasErrors()) {
				return;
			}
		}
		record(results.get("extra_root_properties"), RootPropertyCheck.check(this.city, this.feature));
		record(results.get("duplicate_vertices"), VertexCheck.duplicates(this.city));
		record(results.get("unused_vertices"), VertexCheck.unused(this.city));
	}

	private static void record(ValSummary summary, List<String> errors) {
		if (errors.isEmpty()) {
			summary.markValid();
			return;
		}
		for (String error : errors) {
			summary.addError(error);
		}
	}

	private static Map<String, ValSummary> newChecks() {
		Map<String, ValSummary> results = new LinkedHashMap<>();
		for (String name : ERRORS) {
			results.put(name, new ValSummary());
		}
		for (String name : WARNINGS) {
			ValSummary summary = new ValSummary();
			summary.markWarning();
			results.put(name, summary);
		}
		return results;
	}

	private static int versionCode(String version) {
		if ("2.0".equals(version)) {
			return 20;
		}
		if ("1.1".equals(version)) {
			return 11;
		}
		if ("1.0".equals(version)) {
			return 10;
		}
		return 0;
	}

}
