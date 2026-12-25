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
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;
import org.alexmond.tesseratools.tessera.vocabulary.ExtensionVocabulary;
import org.alexmond.tesseratools.temporal.TemporalSchema;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The format check of a Tessera model: the core's {@code tessera.format.validator} in
 * Java. {@link #validate} runs F1, F2, F5, F6 and F7 on a main file pair;
 * {@link #validateCopy} runs F3 and F7 on a publication copy. The extensions and schemas
 * come from this jar ({@link #forFile} picks the format the file's stamp names) or from a
 * schema folder ({@link #fromReleaseFolder}).
 *
 * <p>
 * From format 0.4.0 on, a folder and this jar hold one {@code <name>.ext.json} per
 * extension. There each checked file is checked with every extension it declares in
 * {@code extensions}, read by name from the folder, and with no other;
 * {@link #declaredExtensions} names a declared extension the folder lacks. The plan twins
 * come from the declared extensions' {@code tesseraVocabulary} when one declares a
 * {@code twinOf}, else from {@code format.json}. Thread-safe once built.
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

	/**
	 * The end of an extension file's name in a format 0.4.0 folder:
	 * {@code <name>.ext.json}.
	 */
	public static final String EXTENSION_SUFFIX = ".ext.json";

	private static final Pattern EXTENSION_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]*");

	private final Schema cityJsonSchema;

	private final Schema geoJsonSchema;

	private final Map<String, String> extensionText = new LinkedHashMap<>();

	private final Map<String, JsonNode> extensionRef = new LinkedHashMap<>();

	private final Map<String, Set<String>> extensionFields = new LinkedHashMap<>();

	private final Set<String> rootNames = new LinkedHashSet<>();

	private final Set<String> cityJsonOwn = new LinkedHashSet<>();

	private final Map<String, FormatRules.Twin> twins = new LinkedHashMap<>();

	private final JsonNode stamp;

	/**
	 * Where each declared extension is read by name (format 0.4.0 and later), else null.
	 */
	private final Source byName;

	private final Map<String, Extension> loaded = new ConcurrentHashMap<>();

	private final FormatTree tree;

	private final ModelRules rules;

	/**
	 * Loads the 0.3.0 files from this jar and compiles the two schemas.
	 */
	public TesseraValidator() {
		this(new TesseraSchema().cityJsonSchema(), new TesseraSchema().geoJsonSchema(), new TesseraSchema().extension(),
				new TemporalSchema().extension(), TesseraSchema.read(TesseraSchema.FORMAT), null);
	}

	/**
	 * This jar's files of one format.
	 * @param release one of {@link TesseraSchema#RELEASES}
	 * @return the validator
	 * @throws IllegalArgumentException when the jar does not hold that format
	 */
	public static TesseraValidator bundled(String release) {
		if (!TesseraSchema.RELEASES.contains(release)) {
			throw new IllegalArgumentException("This jar holds the tessera formats "
					+ String.join(", ", TesseraSchema.RELEASES) + ", not " + release);
		}
		if (!ModelRules.atLeast(release, 4)) {
			return new TesseraValidator();
		}
		return new TesseraValidator(TesseraSchema.read(release + "/" + CITYJSON_SCHEMA),
				TesseraSchema.read(release + "/" + GEOJSON_SCHEMA), null, null,
				TesseraSchema.read(release + "/" + FORMAT), new Source(null, release));
	}

	/**
	 * This jar's files of the format a CityJSON file's stamp names; format 0.3.0 for a
	 * file with no stamp.
	 * @param city the CityJSON document
	 * @return the validator
	 * @throws IOException when the stamp names a format this jar does not hold
	 */
	public static TesseraValidator forFile(JsonNode city) throws IOException {
		return bundled(TesseraSchema.releaseOf(city));
	}

	/**
	 * The jar's schemas and extensions with another {@code format.json}: for tests of the
	 * rules it carries.
	 * @param format the {@code format.json} text
	 * @return the validator
	 */
	static TesseraValidator withFormat(String format) {
		return new TesseraValidator(new TesseraSchema().cityJsonSchema(), new TesseraSchema().geoJsonSchema(),
				new TesseraSchema().extension(), new TemporalSchema().extension(), format, null);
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
		return new TesseraValidator(cityJsonSchema, geoJsonSchema, extension, temporalExtension, format, null);
	}

	/**
	 * A city's own built files, from the schema folder the core writes:
	 * {@value #CITYJSON_SCHEMA}, {@value #GEOJSON_SCHEMA} and {@value #FORMAT} are
	 * required. In a format 0.3.0 folder {@value #EXTENSION} is required and
	 * {@value #TEMPORAL_EXTENSION} is read when present. In a folder whose
	 * {@code format.json} stamps 0.4.0 or later each extension a checked file declares is
	 * read, when it is needed, as {@code <name>.ext.json}; no other is read. Only the
	 * folder's files are used: nothing comes from this jar.
	 * @param folder the schema folder
	 * @return the validator
	 * @throws IOException when the folder or a required file cannot be read
	 */
	public static TesseraValidator fromReleaseFolder(Path folder) throws IOException {
		if (!Files.isDirectory(folder)) {
			throw new IOException("Cannot read schema folder " + folder);
		}
		String cityJson = readFile(folder.resolve(CITYJSON_SCHEMA));
		String geoJson = readFile(folder.resolve(GEOJSON_SCHEMA));
		boolean byName = readsByName(folder.resolve(FORMAT));
		String extension = null;
		String temporalText = null;
		if (!byName) {
			// the 0.3.0 order: the extension files first, then format.json
			Path temporal = folder.resolve(TEMPORAL_EXTENSION);
			extension = readFile(folder.resolve(EXTENSION));
			temporalText = Files.isRegularFile(temporal) ? readFile(temporal) : null;
		}
		String format = readFile(folder.resolve(FORMAT));
		JsonNode facts = read(format);
		for (String key : List.of("twins", "cityjson_own", "tree")) {
			if (!facts.has(key)) {
				throw new IOException("Cannot use " + folder.resolve(FORMAT) + ": it has no \"" + key + "\"");
			}
		}
		try {
			return new TesseraValidator(cityJson, geoJson, extension, temporalText, format,
					byName ? new Source(folder, null) : null);
		}
		catch (RuntimeException ex) {
			throw new IOException("Cannot use schema folder " + folder + ": " + ex.getMessage(), ex);
		}
	}

	/**
	 * Whether a folder holds one file per extension: its {@code format.json} stamps
	 * format 0.4.0 or later. A missing or broken {@code format.json} says no here;
	 * reading it names the problem.
	 */
	private static boolean readsByName(Path format) throws IOException {
		if (!Files.isRegularFile(format)) {
			return false;
		}
		JsonNode facts;
		try {
			facts = read(Files.readString(format));
		}
		catch (JacksonException ex) {
			return false;
		}
		String version = facts.path("stamp").path("version").asString("");
		return ModelRules.atLeast(version, 4);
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
			String formatText, Source byName) {
		SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
		this.cityJsonSchema = compile(registry, cityJsonSchema);
		this.geoJsonSchema = compile(registry, geoJsonSchema);
		this.byName = byName;
		if (extension != null) {
			addExtension(extension);
		}
		if (temporalExtension != null) {
			addExtension(temporalExtension);
		}
		JsonNode format = read(formatText);
		this.tree = format.has("tree") ? FormatTree.of(format.path("tree")) : null;
		Map<String, Integer> decimals = new LinkedHashMap<>();
		format.path("decimals").properties().forEach((field) -> decimals.put(field.getKey(), field.getValue().asInt()));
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
		this.rules = new ModelRules(decimals, this.stamp.path("version").asString(""));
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
		return validate(city, geo, false);
	}

	/**
	 * As {@link #validate(JsonNode, JsonNode)}, and with {@code quality} the rules
	 * {@code excavated-coverage} and {@code part-certainty} of the optional profile
	 * {@code tessera-quality} on both files.
	 * @param city the CityJSON document
	 * @param geo the GeoJSON document, or null
	 * @param quality whether to run the profile rules
	 * @return what was found
	 */
	public FormatReport validate(JsonNode city, JsonNode geo, boolean quality) {
		Map<String, Extension> declared = (this.byName != null) ? resolve(city) : null;
		Map<String, List<String>> geojson = Map.of();
		Map<String, List<String>> twinErrors = Map.of();
		if (geo != null) {
			geojson = FormatRules.schemaErrors(this.geoJsonSchema, geo);
			twinErrors = FormatRules.twinErrors(this.geoJsonSchema, geo, twins(declared));
		}
		Map<String, List<String>> cityjson = FormatRules.schemaErrors(this.cityJsonSchema, city);
		List<String> stampProblems = FormatRules.stampProblems(geo, city, this.stamp);
		Map<String, JsonNode> named = new LinkedHashMap<>();
		List<String> texts = new ArrayList<>();
		if (declared != null) {
			declared.forEach((name, extension) -> {
				named.put(name, extension.ref());
				texts.add(extension.text());
			});
		}
		else {
			for (String name : FormatRules.extensionsUsed(city, this.extensionFields)) {
				named.put(name, this.extensionRef.get(name));
				texts.add(this.extensionText.get(name));
			}
		}
		ObjectNode plus = FormatRules.plusCopy(city, this.cityJsonOwn, named);
		List<String> treeProblems = (this.tree != null) ? this.tree.problems(city) : List.of();
		List<RuleFinding> ruleFindings = new ArrayList<>(this.rules.check(city, quality));
		if (geo != null) {
			this.rules.check(geo, quality)
				.forEach((found) -> ruleFindings
					.add(new RuleFinding(found.rule(), found.id(), "in the GeoJSON file: " + found.message())));
		}
		Cjval cjval = cjval(plus, texts);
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
		return validateCopy(copy, main, false);
	}

	/**
	 * As {@link #validateCopy(JsonNode, JsonNode)}, and with {@code quality} the rules
	 * {@code excavated-coverage} and {@code part-certainty} of the optional profile
	 * {@code tessera-quality}.
	 * @param copy the publication copy
	 * @param main the main CityJSON document
	 * @param quality whether to run the profile rules
	 * @return what was found
	 */
	public FormatReport validateCopy(JsonNode copy, JsonNode main, boolean quality) {
		Set<String> roots = this.rootNames;
		List<String> texts = new ArrayList<>();
		if (this.byName != null) {
			roots = new LinkedHashSet<>();
			for (Extension extension : resolve(copy).values()) {
				roots.addAll(extension.rootNames());
				texts.add(extension.text());
			}
		}
		else {
			copy.path("extensions").propertyNames().forEach((name) -> {
				if (this.extensionText.containsKey(name)) {
					texts.add(this.extensionText.get(name));
				}
			});
		}
		Map<String, List<String>> problems = FormatRules.copyProblems(main, copy, roots, this.cityJsonOwn);
		Cjval cjval;
		if (texts.isEmpty()) {
			String known = (this.byName != null) ? "in " + this.byName.where()
					: String.join(", ", this.extensionText.keySet());
			cjval = new Cjval(List.of("the copy names none of the extensions " + known
					+ " in `extensions`, so cjval cannot check its attributes"), List.of());
		}
		else {
			cjval = cjval(copy, texts);
		}
		return new FormatReport(Map.of(), Map.of(), Map.of(), List.of(), problems, cjval.errors(), List.of(),
				this.rules.check(copy, quality), cjval.warnings());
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
		if (this.byName != null) {
			Map<String, String> out = new LinkedHashMap<>();
			if (this.byName.folder() == null) {
				doc.path("extensions").properties().forEach((named) -> {
					if (this.byName.holds(named.getKey(), named.getValue())) {
						out.put(named.getKey(), this.byName.jarFile(named.getKey()));
					}
				});
				return out;
			}
			resolve(doc).forEach((name, extension) -> out.put(name, extension.text()));
			return out;
		}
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
	 * The extension files a document is checked with, read before the check runs so that
	 * a missing file stops the run. In a format 0.4.0 folder: every extension the
	 * document declares in {@code extensions}, read by name as {@code <name>.ext.json};
	 * otherwise, with this jar's files too, {@link #extensionsNamed}.
	 * @param doc a CityJSON document
	 * @return extension name to its file text, in the order the document names them
	 * @throws IOException naming the file, when a declared extension has no file in the
	 * folder or its file cannot be read
	 */
	public Map<String, String> declaredExtensions(JsonNode doc) throws IOException {
		if (this.byName == null || this.byName.folder() == null) {
			return extensionsNamed(doc);
		}
		Map<String, String> out = new LinkedHashMap<>();
		for (Map.Entry<String, Extension> declared : read(doc).entrySet()) {
			out.put(declared.getKey(), declared.getValue().text());
		}
		return out;
	}

	/**
	 * Reads every extension a file declares, when this validator reads extensions by
	 * name: what a command calls before its checks run, so that a declared extension the
	 * folder or this jar lacks stops the run. A text that is not JSON is left to the
	 * checks.
	 * @param text a CityJSON file's text
	 * @throws IOException naming the extension
	 */
	public void readDeclared(String text) throws IOException {
		if (this.byName == null) {
			return;
		}
		JsonNode doc;
		try {
			doc = read(text);
		}
		catch (JacksonException ex) {
			return;
		}
		read(doc);
	}

	/**
	 * Whether this validator reads each declared extension by name (format 0.4.0 and
	 * later).
	 * @return true for such a format
	 */
	public boolean readsExtensionsByName() {
		return this.byName != null;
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
	 * The profile rules a run leaves out.
	 */
	List<String> profileNotRun(boolean quality) {
		return this.rules.notRun(quality);
	}

	/**
	 * The stamp this format writes.
	 * @return {@code {name, version}}
	 */
	public JsonNode stamp() {
		return this.stamp.deepCopy();
	}

	private Cjval cjval(JsonNode doc, List<String> texts) {
		CheckResult result = CjChecks.file("model.city.json", texts).check(doc.toString());
		List<String> errors = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		for (Finding finding : result.getFindings()) {
			(finding.isWarning() ? warnings : errors).add(finding.getCode() + ": " + finding.getMessage());
		}
		return new Cjval(errors, warnings);
	}

	/**
	 * The declared extensions of a document. Unchecked: a command reads them first with
	 * {@link #readDeclared}.
	 */
	private Map<String, Extension> resolve(JsonNode doc) {
		try {
			return read(doc);
		}
		catch (IOException ex) {
			throw new IllegalArgumentException(ex.getMessage(), ex);
		}
	}

	private Map<String, Extension> read(JsonNode doc) throws IOException {
		Map<String, Extension> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> declared : doc.path("extensions").properties()) {
			String name = declared.getKey();
			if (this.byName.folder() == null && !this.byName.holds(name, declared.getValue())) {
				throw new IOException("The file declares extension '" + name + "' at "
						+ declared.getValue().path("url").asString("(no url)") + ", which is not in "
						+ this.byName.where() + ". Give the city's own schema folder with --schema-dir.");
			}
			out.put(name, load(name));
		}
		return out;
	}

	private Extension load(String name) throws IOException {
		Extension known = this.loaded.get(name);
		if (known != null) {
			return known;
		}
		if (!EXTENSION_NAME.matcher(name).matches()) {
			throw new IOException("The file declares extension '" + name + "', which is not a name a file in the"
					+ " schema folder " + this.byName.folder() + " can have");
		}
		String text;
		if (this.byName.folder() == null) {
			text = this.byName.jarFile(name);
		}
		else {
			Path file = this.byName.folder().resolve(name + EXTENSION_SUFFIX);
			if (!Files.isRegularFile(file)) {
				throw new IOException("The file declares extension '" + name + "', but the schema folder has no " + name
						+ EXTENSION_SUFFIX + ": " + file);
			}
			text = readFile(file);
		}
		JsonNode extension = read(text);
		ObjectNode ref = Jsons.mapper().createObjectNode();
		ref.put("url", extension.path("url").asString(""));
		ref.put("version", extension.path("version").asString(""));
		Set<String> roots = new LinkedHashSet<>();
		extension.path("extraRootProperties").propertyNames().forEach(roots::add);
		Extension made = new Extension(text, ref, roots, ExtensionVocabulary.read(extension));
		Extension raced = this.loaded.putIfAbsent(name, made);
		return (raced != null) ? raced : made;
	}

	/**
	 * The plan twins for a file: those its declared extensions' vocabularies give, when
	 * one declares a {@code twinOf}; else the {@code format.json} table.
	 */
	private Map<String, FormatRules.Twin> twins(Map<String, Extension> declared) {
		if (declared == null) {
			return this.twins;
		}
		Map<String, FormatRules.Twin> out = new LinkedHashMap<>();
		for (Extension extension : declared.values()) {
			if (extension.vocabulary() != null) {
				extension.vocabulary()
					.twins()
					.forEach((kind, twin) -> out.put(kind, new FormatRules.Twin(twin.field(), twin.kinds())));
			}
		}
		return out.isEmpty() ? this.twins : out;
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
	 * Where extension files are read by name: a schema folder, or else this jar's files
	 * of one format.
	 */
	private record Source(Path folder, String release) {

		String where() {
			return (this.folder != null) ? "the schema folder" : "this jar's files of format " + this.release;
		}

		String jarFile(String name) {
			return TesseraSchema.read(this.release + "/" + name + EXTENSION_SUFFIX);
		}

		/**
		 * Whether this jar has the extension a file declares: its name, at its address.
		 */
		boolean holds(String name, JsonNode declared) {
			return EXTENSION_NAME.matcher(name).matches()
					&& TesseraSchema.class.getResource(this.release + "/" + name + EXTENSION_SUFFIX) != null
					&& read(jarFile(name)).path("url").equals(declared.path("url"));
		}

	}

	/**
	 * One extension file of a format 0.4.0 folder.
	 */
	private record Extension(String text, ObjectNode ref, Set<String> rootNames, ExtensionVocabulary vocabulary) {
	}

	/**
	 * cjval's errors and warnings on one file, each {@code code: message}.
	 */
	private record Cjval(List<String> errors, List<String> warnings) {
	}

}
