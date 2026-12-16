package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;
import org.alexmond.tesseratools.temporal.TemporalSchema;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The format check of a Tessera model, format 0.3.0: the core's
 * {@code tessera.format.validator} in Java. {@link #validate} runs F1, F2, F5, F6 and F7
 * on a main file pair; {@link #validateCopy} runs F3 and F7 on a publication copy. The
 * extensions and schemas come from this jar. Thread-safe once built.
 */
public final class TesseraValidator {

	/**
	 * The CityJSON schema's file name in a release folder.
	 */
	public static final String CITYJSON_SCHEMA = "tessera-model.cityjson.schema.json";

	/**
	 * The GeoJSON schema's file name in a release folder.
	 */
	public static final String GEOJSON_SCHEMA = "tessera-model.geojson.schema.json";

	/**
	 * The {@code tessera} extension's file name.
	 */
	public static final String EXTENSION = "tessera.ext.json";

	/**
	 * The format facts' file name: twins, {@code cityjson_own}, the tree kinds and the
	 * stamp.
	 */
	public static final String FORMAT = "format.json";

	/**
	 * The {@code tessera_temporal} extension's file name.
	 */
	public static final String TEMPORAL_EXTENSION = "tessera-temporal.ext.json";

	private final Schema cityJsonSchema;

	private final Schema geoJsonSchema;

	private final Map<String, String> extensionText = new LinkedHashMap<>();

	private final Map<String, JsonNode> extensionRef = new LinkedHashMap<>();

	private final Map<String, Set<String>> extensionFields = new LinkedHashMap<>();

	private final Set<String> rootNames = new LinkedHashSet<>();

	private final Set<String> cityJsonOwn = new LinkedHashSet<>();

	private final Map<String, FormatRules.Twin> twins = new LinkedHashMap<>();

	private final JsonNode stamp;

	private final FormatTree tree;

	private final ModelRules rules;

	/**
	 * Loads the 0.3.0 files from this jar and compiles the two schemas.
	 */
	public TesseraValidator() {
		this(new TesseraSchema().cityJsonSchema(), new TesseraSchema().geoJsonSchema(), new TesseraSchema().extension(),
				new TemporalSchema().extension(), TesseraSchema.read(TesseraSchema.FORMAT));
	}

	/**
	 * The jar's schemas and extensions with another {@code format.json}: for tests of the
	 * rules it carries.
	 * @param format the {@code format.json} text
	 * @return the validator
	 */
	static TesseraValidator withFormat(String format) {
		return new TesseraValidator(new TesseraSchema().cityJsonSchema(), new TesseraSchema().geoJsonSchema(),
				new TesseraSchema().extension(), new TemporalSchema().extension(), format);
	}

	/**
	 * A city's own schemas and extensions with the jar's {@code format.json}. Prefer
	 * {@link #fromReleaseFolder}, which takes every file from the city's folder.
	 * @param cityJsonSchema the CityJSON schema text
	 * @param geoJsonSchema the GeoJSON schema text
	 * @param extension the {@code tessera} extension text
	 * @param temporalExtension the {@code tessera_temporal} extension text, or null when
	 * the release has none
	 * @return the validator
	 */
	public static TesseraValidator of(String cityJsonSchema, String geoJsonSchema, String extension,
			String temporalExtension) {
		return of(cityJsonSchema, geoJsonSchema, extension, temporalExtension,
				TesseraSchema.read(TesseraSchema.FORMAT));
	}

	/**
	 * A city's own built files, every one given: nothing comes from this jar.
	 * @param cityJsonSchema the CityJSON schema text
	 * @param geoJsonSchema the GeoJSON schema text
	 * @param extension the {@code tessera} extension text
	 * @param temporalExtension the {@code tessera_temporal} extension text, or null when
	 * the release has none
	 * @param format the {@code format.json} text: twins, {@code cityjson_own}, the tree
	 * kinds and the stamp
	 * @return the validator
	 */
	public static TesseraValidator of(String cityJsonSchema, String geoJsonSchema, String extension,
			String temporalExtension, String format) {
		return new TesseraValidator(cityJsonSchema, geoJsonSchema, extension, temporalExtension, format);
	}

	/**
	 * A city's own built files, from the release folder the core writes:
	 * {@value #CITYJSON_SCHEMA}, {@value #GEOJSON_SCHEMA}, {@value #EXTENSION} and
	 * {@value #FORMAT} are required, {@value #TEMPORAL_EXTENSION} is read when present.
	 * Only these files are used: nothing comes from this jar.
	 * @param folder the release folder
	 * @return the validator
	 * @throws IOException when the folder or a required file cannot be read
	 */
	public static TesseraValidator fromReleaseFolder(Path folder) throws IOException {
		if (!Files.isDirectory(folder)) {
			throw new IOException("Cannot read schema folder " + folder);
		}
		Path temporal = folder.resolve(TEMPORAL_EXTENSION);
		String cityJson = readFile(folder.resolve(CITYJSON_SCHEMA));
		String geoJson = readFile(folder.resolve(GEOJSON_SCHEMA));
		String extension = readFile(folder.resolve(EXTENSION));
		String temporalText = Files.isRegularFile(temporal) ? readFile(temporal) : null;
		String format = readFile(folder.resolve(FORMAT));
		JsonNode facts = read(format);
		for (String key : List.of("twins", "cityjson_own", "tree")) {
			if (!facts.has(key)) {
				throw new IOException("Cannot use " + folder.resolve(FORMAT) + ": it has no \"" + key + "\"");
			}
		}
		try {
			return of(cityJson, geoJson, extension, temporalText, format);
		}
		catch (RuntimeException ex) {
			throw new IOException("Cannot use schema folder " + folder + ": " + ex.getMessage(), ex);
		}
	}

	/**
	 * Reads one release file and checks that it is a JSON object, so a broken file is
	 * named.
	 */
	private static String readFile(Path path) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Cannot read file " + path);
		}
		String text = Files.readString(path);
		JsonNode node;
		try {
			node = read(text);
		}
		catch (JacksonException ex) {
			throw new IOException("Cannot parse " + path + ": " + ex.getOriginalMessage(), ex);
		}
		if (!node.isObject()) {
			throw new IOException("Cannot use " + path + ": it is not a JSON object");
		}
		return text;
	}

	private TesseraValidator(String cityJsonSchema, String geoJsonSchema, String extension, String temporalExtension,
			String formatText) {
		SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
		this.cityJsonSchema = compile(registry, cityJsonSchema);
		this.geoJsonSchema = compile(registry, geoJsonSchema);
		addExtension(extension);
		if (temporalExtension != null) {
			addExtension(temporalExtension);
		}
		JsonNode format = read(formatText);
		this.tree = format.has("tree") ? FormatTree.of(format.path("tree")) : null;
		Map<String, Integer> decimals = new LinkedHashMap<>();
		format.path("decimals").properties().forEach((field) -> decimals.put(field.getKey(), field.getValue().asInt()));
		this.rules = new ModelRules(decimals);
		format.path("cityjson_own").forEach((name) -> this.cityJsonOwn.add(name.asText()));
		for (Map.Entry<String, JsonNode> twin : format.path("twins").properties()) {
			List<String> kinds = new ArrayList<>();
			twin.getValue().path("kinds").forEach((kind) -> kinds.add(kind.asText()));
			this.twins.put(twin.getKey(), new FormatRules.Twin(twin.getValue().path("field").asText(), kinds));
		}
		if (format.path("stamp").isObject()) {
			this.stamp = format.get("stamp").deepCopy();
		}
		else {
			// No stamp key: the stamp is the tessera extension's own name and version,
			// from the same files as everything else.
			JsonNode ext = read(extension);
			ObjectNode want = Jsons.mapper().createObjectNode();
			want.put("name", ext.path("name").asString(""));
			want.put("version", ext.path("version").asString(""));
			this.stamp = want;
		}
	}

	/**
	 * The format check of a main file pair: F1 and F5 on the GeoJSON file (when given),
	 * F2, F4, F6 and F7 on the CityJSON file, and the format rules on both (a finding on
	 * the GeoJSON file says so in its message).
	 * @param city the CityJSON document
	 * @param geo the GeoJSON document, or null
	 * @return what was found
	 */
	public FormatReport validate(JsonNode city, JsonNode geo) {
		Map<String, List<String>> geojson = Map.of();
		Map<String, List<String>> twinErrors = Map.of();
		if (geo != null) {
			geojson = FormatRules.schemaErrors(this.geoJsonSchema, geo);
			twinErrors = FormatRules.twinErrors(this.geoJsonSchema, geo, this.twins);
		}
		Map<String, List<String>> cityjson = FormatRules.schemaErrors(this.cityJsonSchema, city);
		List<String> stampProblems = FormatRules.stampProblems(geo, city, this.stamp);
		List<String> used = FormatRules.extensionsUsed(city, this.extensionFields);
		Map<String, JsonNode> named = new LinkedHashMap<>();
		used.forEach((name) -> named.put(name, this.extensionRef.get(name)));
		ObjectNode plus = FormatRules.plusCopy(city, this.cityJsonOwn, named);
		List<String> treeProblems = (this.tree != null) ? this.tree.problems(city) : List.of();
		List<RuleFinding> ruleFindings = new ArrayList<>(this.rules.check(city));
		if (geo != null) {
			this.rules.check(geo)
				.forEach((found) -> ruleFindings
					.add(new RuleFinding(found.rule(), found.id(), "in the GeoJSON file: " + found.message())));
		}
		Cjval cjval = cjval(plus, used);
		return new FormatReport(geojson, cityjson, twinErrors, stampProblems, Map.of(), cjval.errors(), treeProblems,
				ruleFindings, cjval.warnings());
	}

	/**
	 * F3 and F7 on a publication copy: it says what the main file says, and cjval passes
	 * it with the extensions it names. The format rules run on it too.
	 * @param copy the publication copy
	 * @param main the main CityJSON document
	 * @return what was found
	 */
	public FormatReport validateCopy(JsonNode copy, JsonNode main) {
		Map<String, List<String>> problems = FormatRules.copyProblems(main, copy, this.rootNames, this.cityJsonOwn);
		List<String> named = new ArrayList<>();
		copy.path("extensions").propertyNames().forEach((name) -> {
			if (this.extensionText.containsKey(name)) {
				named.add(name);
			}
		});
		Cjval cjval;
		if (named.isEmpty()) {
			cjval = new Cjval(
					List.of("the copy names none of the extensions " + String.join(", ", this.extensionText.keySet())
							+ " in `extensions`, so cjval cannot check its attributes"),
					List.of());
		}
		else {
			cjval = cjval(copy, named);
		}
		return new FormatReport(Map.of(), Map.of(), Map.of(), List.of(), problems, cjval.errors(), List.of(),
				this.rules.check(copy), cjval.warnings());
	}

	/**
	 * The extension files of the Extensions a file names in its {@code extensions}
	 * member, of those this format carries at the same {@code url}: what cjval checks a
	 * main file with. An Extension named at another address is not this format's file and
	 * is left out.
	 * @param doc a CityJSON document
	 * @return extension name to its file text, in the order the file names them
	 */
	public Map<String, String> extensionsNamed(JsonNode doc) {
		Map<String, String> out = new LinkedHashMap<>();
		doc.path("extensions").properties().forEach((named) -> {
			String text = this.extensionText.get(named.getKey());
			JsonNode ref = this.extensionRef.get(named.getKey());
			if (text != null && ref.path("url").equals(named.getValue().path("url"))) {
				out.put(named.getKey(), text);
			}
		});
		return out;
	}

	/**
	 * Whether the format files carry the kinds table the tree rule (F4: K2, K7) needs.
	 * Without it {@link #validate} does not run that rule.
	 * @return true when F4 runs
	 */
	public boolean checksTree() {
		return this.tree != null;
	}

	/**
	 * The stamp this format writes.
	 * @return {@code {name, version}}
	 */
	public JsonNode stamp() {
		return this.stamp.deepCopy();
	}

	private Cjval cjval(JsonNode doc, List<String> names) {
		List<String> texts = new ArrayList<>();
		names.forEach((name) -> texts.add(this.extensionText.get(name)));
		CheckResult result = CjChecks.file("model.city.json", texts).check(doc.toString());
		List<String> errors = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		for (Finding finding : result.getFindings()) {
			(finding.isWarning() ? warnings : errors).add(finding.getCode() + ": " + finding.getMessage());
		}
		return new Cjval(errors, warnings);
	}

	private void addExtension(String text) {
		JsonNode extension = read(text);
		String name = extension.path("name").asText();
		this.extensionText.put(name, text);
		ObjectNode ref = Jsons.mapper().createObjectNode();
		ref.put("url", extension.path("url").asText());
		ref.put("version", extension.path("version").asText());
		this.extensionRef.put(name, ref);
		Set<String> fields = new LinkedHashSet<>();
		for (JsonNode attributes : extension.path("extraAttributes")) {
			attributes.propertyNames().forEach((attribute) -> fields.add(bare(attribute)));
		}
		this.extensionFields.put(name, fields);
		extension.path("extraRootProperties").propertyNames().forEach(this.rootNames::add);
	}

	private static String bare(String name) {
		return name.startsWith("+") ? name.substring(1) : name;
	}

	private static Schema compile(SchemaRegistry registry, String text) {
		JsonNode schema = read(text);
		String id = schema.path("$id").asText();
		return (id == null || id.isEmpty()) ? registry.getSchema(schema)
				: registry.getSchema(SchemaLocation.of(id), schema);
	}

	private static JsonNode read(String text) {
		return Jsons.mapper().readTree(text);
	}

	/**
	 * cjval's errors and warnings on one file, each {@code code: message}.
	 */
	private record Cjval(List<String> errors, List<String> warnings) {
	}

}
