package org.alexmond.tesseratools.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.cjval.ExtensionRefException;
import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.LlmOptions;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.common.WaiverOptions;
import org.alexmond.tesseratools.common.Waivers;
import org.alexmond.tesseratools.geojson.GeoJsonChecks;
import org.alexmond.tesseratools.geometry.GeometryChecks;
import org.alexmond.tesseratools.tessera.RulesText;
import org.alexmond.tesseratools.tessera.TesseraChecks;
import org.alexmond.tesseratools.tessera.TesseraSchema;
import org.alexmond.tesseratools.tessera.TesseraValidator;
import org.alexmond.tesseratools.tessera.vocabulary.EvidenceChecks;
import org.alexmond.tesseratools.tessera.vocabulary.VocabularyChecks;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Every check on a Tessera model in one report: cjval on the CityJSON file, its surfaces
 * and solids, the GeoJSON file (RFC 7946), and the format 0.3.0 check of the pair and of
 * each publication copy. {@code --batch} checks many models in one JVM, one JSON line in
 * and one report line out per model.
 */
public final class ValidateCommand {

	/**
	 * The validator names {@code --only} accepts.
	 */
	static final List<String> VALIDATORS = List.of("cjval", "geometry", "geojson", "tessera", "tessera-copy",
			"vocabulary");

	/**
	 * The profiles {@code --profile} accepts.
	 */
	static final List<String> PROFILES = List.of("closure", "tessera-quality");

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final InputStream in;

	public ValidateCommand() {
		this(System.in);
	}

	ValidateCommand(InputStream in) {
		this.in = in;
	}

	public int run(String[] args, PrintStream out, PrintStream err) {
		try {
			return execute(args, out, err);
		}
		finally {
			out.flush();
			err.flush();
		}
	}

	private int execute(String[] args, PrintStream out, PrintStream err) {
		Options options = Options.parse(args);
		if (options.help) {
			out.println(usage());
			return 0;
		}
		if (options.version) {
			out.println(version());
			return 0;
		}
		if (options.error != null) {
			err.println(options.error);
			err.println(usage());
			return 2;
		}
		if (options.batch) {
			return batch(options, out, err);
		}
		if (options.model.city == null) {
			err.println("A CityJSON file is required.");
			err.println(usage());
			return 2;
		}
		try {
			CheckReportLlm.Labels labels = options.llm.llm() ? labels(options.model, new HashMap<>()) : null;
			SequenceResult result = options.evidence ? evidence(options.model, options, new HashMap<>())
					: validate(options.model, options, new HashMap<>());
			print(options, result, labels, out);
			return result.isValid() ? 0 : 1;
		}
		catch (IOException ex) {
			err.println(ex.getMessage());
			return 2;
		}
		catch (ExtensionRefException ex) {
			printCannotRun(options, ex, out);
			return 2;
		}
	}

	/**
	 * The report of a run that could not go on: one {@code run} validator with one
	 * {@code cannot_run} finding, in the format asked for.
	 */
	private static void printCannotRun(Options options, ExtensionRefException ex, PrintStream out) {
		String file = name(options.model.city);
		if (options.report) {
			ObjectNode report = cannotRun("{}", ex);
			report.put("file", file);
			out.println(MAPPER.writeValueAsString(report));
		}
		else if (options.llm.llm()) {
			out.println(file + ": CANNOT RUN: " + ex.getMessage());
		}
		else {
			out.println("File could not be checked: CANNOT RUN");
			if (!options.summary) {
				out.println("run: cannot_run: " + ex.getMessage());
			}
		}
	}

	/**
	 * One manifest line in, one report line out, in order. A line that cannot run gets a
	 * report with a {@code run} validator that did not run. Exit 2 when any line could
	 * not run, else 1 when any is invalid, else 0.
	 */
	private int batch(Options options, PrintStream out, PrintStream err) {
		Map<Path, TesseraValidator> validators = new HashMap<>();
		Map<String, RulesText> rules = new HashMap<>();
		boolean invalid = false;
		boolean failed = false;
		int number = 0;
		int blocks = 0;
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(this.in, StandardCharsets.UTF_8))) {
			String line = reader.readLine();
			while (line != null) {
				number++;
				if (!line.isBlank()) {
					ObjectNode report;
					List<String> llm;
					try {
						Model model = Model.of(MAPPER.readTree(line));
						CheckReportLlm.Labels labels = options.llm.llm() ? labels(model, rules) : null;
						SequenceResult result = options.evidence ? evidence(model, options, validators)
								: validate(model, options, validators);
						report = CheckReportJson.node(model.name, result);
						llm = (labels != null) ? llm(model.name, result, labels, options) : null;
						invalid |= !result.isValid();
					}
					catch (IOException | RuntimeException ex) {
						report = cannotRun(line, ex);
						llm = List.of(cityOf(line) + ": CANNOT RUN: "
								+ cannotRunMessage(ex).replaceAll("\\s*[\\r\\n]+\\s*", " / "));
						failed = true;
					}
					report.put("line", number);
					if (options.llm.llm()) {
						if (blocks > 0) {
							out.println();
						}
						blocks++;
						out.println("line " + number + ": " + llm.get(0));
						llm.subList(1, llm.size()).forEach(out::println);
					}
					else {
						out.println(MAPPER.writeValueAsString(report));
					}
				}
				line = reader.readLine();
			}
		}
		catch (IOException ex) {
			err.println("Cannot read the manifest: " + ex.getMessage());
			return 2;
		}
		if (failed) {
			return 2;
		}
		return invalid ? 1 : 0;
	}

	private static ObjectNode cannotRun(String line, Exception ex) {
		ObjectNode report = MAPPER.createObjectNode();
		report.put("type", "check_report");
		report.put("file", cityOf(line));
		report.put("valid", false);
		report.put("has_warnings", false);
		ObjectNode run = report.putArray("validators").addObject();
		run.put("name", "run");
		run.put("ran", false);
		run.put("valid", false);
		run.put("has_warnings", false);
		run.putArray("not_checked");
		ObjectNode finding = run.putArray("findings").addObject();
		finding.put("code", "cannot_run");
		finding.put("path", "");
		finding.put("message", cannotRunMessage(ex));
		finding.put("warning", false);
		return report;
	}

	private static String cityOf(String line) {
		try {
			return MAPPER.readTree(line).path("city").asString("");
		}
		catch (JacksonException ignored) {
			// the line is not JSON: the message says so
			return "";
		}
	}

	private static String cannotRunMessage(Exception ex) {
		if (ex instanceof JacksonException json) {
			return "Cannot parse the line: " + json.getOriginalMessage();
		}
		if (ex instanceof IOException || ex instanceof IllegalArgumentException) {
			return ex.getMessage();
		}
		return "Cannot check this line: " + ex;
	}

	private static List<String> llm(String file, SequenceResult result, CheckReportLlm.Labels labels, Options options) {
		return CheckReportLlm.lines(file, result, labels, options.llm.limits());
	}

	/**
	 * The names and fix lines for one model: the format rules' words come from its
	 * {@code rules} file, else its schema folder's {@code rules.json} (none there: rule
	 * ids only), else the copy in the jar. Read once per file or folder.
	 */
	private static CheckReportLlm.Labels labels(Model model, Map<String, RulesText> rules) throws IOException {
		String key = (model.rules != null) ? "file:" + model.rules.toAbsolutePath().normalize()
				: (model.schemaDir != null) ? "dir:" + model.schemaDir.toAbsolutePath().normalize()
						: "jar:" + releaseOrOldest(read(model.city));
		RulesText text = rules.get(key);
		if (text == null) {
			text = key.startsWith("jar:") ? RulesText.bundled(key.substring("jar:".length()))
					: RulesText.choose(model.rules, model.schemaDir);
			rules.put(key, text);
		}
		return GeometryChecks.labels().or(TesseraChecks.labels(text));
	}

	private static SequenceResult validate(Model model, Options options, Map<Path, TesseraValidator> validators)
			throws IOException {
		String city = read(model.city);
		Set<String> run = selected(model, options);
		readDeclared(city, model, run, validators);
		List<Check> checks = new ArrayList<>();
		CjvalOnce once = new CjvalOnce();
		CjvalExtensions extensions = (run.contains("cjval") || run.contains("vocabulary"))
				? cjvalExtensions(city, model, options, validators) : null;
		if (run.contains("cjval")) {
			checks.add(once.remember(extensions.report(CjChecks.file(name(model.city), extensions.applied()))));
		}
		if (run.contains("geometry")) {
			checks.add(options.profiles.contains(PROFILES.get(0)) ? GeometryChecks.closure() : GeometryChecks.file());
		}
		String geoText = (model.geojson != null) ? read(model.geojson) : null;
		if (geoText != null && run.contains("geojson")) {
			checks.add(new Bound("geojson " + name(model.geojson), GeoJsonChecks.file(), geoText));
		}
		if (run.contains("tessera") || (run.contains("tessera-copy") && !model.copies.isEmpty())) {
			TesseraValidator validator = validator(model.schemaDir, city, validators);
			boolean quality = options.profiles.contains(PROFILES.get(1));
			JsonNode geo = (geoText != null) ? parse(model.geojson, geoText) : null;
			if (run.contains("tessera")) {
				checks.add(once.drop(TesseraChecks.file(validator, geo, quality)));
			}
			if (run.contains("tessera-copy")) {
				for (Path copy : model.copies) {
					checks.add(new Bound("tessera-copy " + name(copy),
							TesseraChecks.copy(validator, parse(copy, read(copy)), quality), null));
				}
			}
		}
		if (run.contains("vocabulary")) {
			VocabularyChecks vocabulary = VocabularyChecks.of(extensions.applied()).readingPlainNames();
			if (run.contains("tessera")) {
				vocabulary = vocabulary.leavingPairsToTheSchemas();
			}
			if (vocabulary.declared() || model.only != null || options.only != null) {
				checks.add(vocabulary.cityJson());
				if (geoText != null) {
					checks.add(new Bound("vocabulary " + name(model.geojson), vocabulary.geoJson(), geoText));
				}
			}
		}
		if (checks.isEmpty()) {
			throw new IOException("Nothing to run: the selection " + run + " has no check for these files");
		}
		return CheckSequence.of(checks.toArray(Check[]::new)).withWaivers(waivers(model, options)).run(city);
	}

	/**
	 * From format 0.4.0, reads every extension the city (and each copy) declares before
	 * any check runs: one the schema folder lacks stops the run (exit 2). With the jar's
	 * own files this is for the format check only, as is a stamp the jar does not hold.
	 */
	private static void readDeclared(String city, Model model, Set<String> run, Map<Path, TesseraValidator> validators)
			throws IOException {
		boolean format = run.contains("tessera") || (run.contains("tessera-copy") && !model.copies.isEmpty());
		boolean usesFolder = model.schemaDir != null && (run.contains("cjval") || run.contains("vocabulary"));
		if (!format && !usesFolder) {
			return;
		}
		TesseraValidator validator = validator(model.schemaDir, city, validators);
		validator.readDeclared(city);
		if (run.contains("tessera-copy") && validator.readsExtensionsByName()) {
			for (Path copy : model.copies) {
				validator.readDeclared(read(copy));
			}
		}
	}

	/**
	 * The evidence-only mode: a foreign CityJSON file (cjval with the extensions it
	 * declares, the vocabulary rules, and no {@code +} name beyond the evidence layer) or
	 * a foreign GeoJSON file (RFC 7946 and the evidence layer's GeoJSON schema). With
	 * {@code --batch} each manifest line is one such file, in {@code city}.
	 */
	private static SequenceResult evidence(Model model, Options options, Map<Path, TesseraValidator> validators)
			throws IOException {
		if (model.geojson != null || !model.copies.isEmpty() || model.schemaDir != null || model.only != null) {
			throw new IllegalArgumentException("--evidence checks one file per line, named in \"city\" (with"
					+ " \"waivers\" and \"rules\"); drop \"geojson\", \"copies\", \"schema_dir\" and \"only\"");
		}
		String text = read(model.city);
		String type = typeOf(text);
		List<Check> checks = new ArrayList<>();
		if ("FeatureCollection".equals(type) || "Feature".equals(type)) {
			if (options.evidenceSchema == null) {
				throw new IOException("A GeoJSON file in --evidence mode needs --evidence-schema FILE"
						+ " (the evidence layer's GeoJSON schema)");
			}
			checks.add(GeoJsonChecks.file());
			try {
				checks.add(EvidenceChecks.geoJson(read(options.evidenceSchema)));
			}
			catch (ExtensionRefException ex) {
				throw ex;
			}
			catch (IllegalArgumentException ex) {
				throw new IOException("Cannot use " + options.evidenceSchema + ": " + ex.getMessage(), ex);
			}
		}
		else {
			if (options.evidenceSchema != null && !options.batch) {
				// in --batch the schema is shared: the GeoJSON lines use it
				throw new IOException("--evidence-schema is for a GeoJSON file; for a CityJSON file give the"
						+ " evidence extension with -e");
			}
			CjvalExtensions extensions = cjvalExtensions(text, model, options, validators);
			checks.add(extensions.report(CjChecks.file(name(model.city), extensions.applied())));
			checks.add(VocabularyChecks.of(extensions.applied()).cityJson());
			checks.add(EvidenceChecks.cityJson());
		}
		return CheckSequence.of(checks.toArray(Check[]::new)).withWaivers(waivers(model, options)).run(text);
	}

	private static String typeOf(String text) {
		try {
			return MAPPER.readTree(text).path("type").asString("");
		}
		catch (JacksonException ex) {
			return "";
		}
	}

	/**
	 * The model's waivers: its own file, else the one given with {@code --waivers}. Each
	 * file is read once, and an entry naming a validator this command does not have is
	 * refused, so a mistyped name is not silently ignored.
	 */
	private static Waivers waivers(Model model, Options options) throws IOException {
		Path file = (model.waivers != null) ? model.waivers : options.waivers.file();
		if (file == null) {
			return Waivers.NONE;
		}
		Path key = file.toAbsolutePath().normalize();
		Waivers waivers = options.waiverFiles.get(key);
		if (waivers == null) {
			waivers = Waivers.read(file);
			for (String check : waivers.checks()) {
				if (!VALIDATORS.contains(check)) {
					throw new IOException("Cannot use " + file + ": unknown validator " + check + "; known: "
							+ String.join(", ", VALIDATORS));
				}
			}
			options.waiverFiles.put(key, waivers);
		}
		return waivers;
	}

	/**
	 * The validators to run: {@code --only} (or the line's {@code only}), less each
	 * {@code --no-} option.
	 */
	private static Set<String> selected(Model model, Options options) {
		Set<String> run = new LinkedHashSet<>(
				(model.only != null) ? model.only : (options.only != null) ? options.only : VALIDATORS);
		for (String name : run) {
			if (!VALIDATORS.contains(name)) {
				throw new IllegalArgumentException("Unknown validator " + name + "; known: " + VALIDATORS);
			}
		}
		if (options.noCjval) {
			run.remove("cjval");
		}
		if (options.noGeometry) {
			run.remove("geometry");
		}
		if (options.noFormat) {
			run.remove("tessera");
			run.remove("tessera-copy");
		}
		return run;
	}

	/**
	 * The extensions raw cjval reads: each -e file the city declares, and the format's
	 * file of each other Extension the city names in {@code extensions}, as cjval fetches
	 * it by its address.
	 */
	private static CjvalExtensions cjvalExtensions(String city, Model model, Options options,
			Map<Path, TesseraValidator> validators) throws IOException {
		Map<Path, String> given = new LinkedHashMap<>();
		for (Path extension : options.extensions) {
			given.put(extension, read(extension));
		}
		JsonNode doc;
		try {
			doc = MAPPER.readTree(city);
		}
		catch (JacksonException ex) {
			return new CjvalExtensions(null, given, Map.of());
		}
		Map<String, String> format = Map.of();
		if (doc.path("extensions").isObject() && !doc.path("extensions").isEmpty()) {
			Path folder = model.schemaDir;
			format = (folder != null || held(city)) ? validator(folder, city, validators).declaredExtensions(doc)
					: Map.of();
		}
		return new CjvalExtensions(doc, given, format);
	}

	/**
	 * The validator of a schema folder, or of the format in this jar the city's stamp
	 * names. A folder's key is absolute, a format's is not.
	 */
	private static TesseraValidator validator(Path schemaDir, String city, Map<Path, TesseraValidator> validators)
			throws IOException {
		String release = (schemaDir != null) ? null : release(city);
		Path key = (schemaDir != null) ? schemaDir.toAbsolutePath().normalize() : Path.of(release);
		TesseraValidator validator = validators.get(key);
		if (validator == null) {
			validator = (schemaDir != null) ? TesseraValidator.fromReleaseFolder(schemaDir)
					: TesseraValidator.bundled(release);
			validators.put(key, validator);
		}
		return validator;
	}

	/**
	 * The format the city's stamp names. A text that is not JSON is left to the checks.
	 */
	private static String release(String city) throws IOException {
		try {
			return TesseraSchema.releaseOf(MAPPER.readTree(city));
		}
		catch (JacksonException ex) {
			return TesseraSchema.RELEASES.get(0);
		}
	}

	/**
	 * Whether this jar holds the format the city's stamp names. Without the format check
	 * a file with another stamp is still checked, with no extension from the jar.
	 */
	private static boolean held(String city) {
		try {
			release(city);
			return true;
		}
		catch (IOException ex) {
			return false;
		}
	}

	private static String releaseOrOldest(String city) throws IOException {
		return held(city) ? release(city) : TesseraSchema.RELEASES.get(0);
	}

	private static JsonNode parse(Path path, String text) throws IOException {
		try {
			return MAPPER.readTree(text);
		}
		catch (JacksonException ex) {
			throw new IOException("Cannot parse " + path + ": " + ex.getOriginalMessage(), ex);
		}
	}

	private static String read(Path path) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Cannot read file " + path);
		}
		return Files.readString(path);
	}

	private static String name(Path path) {
		return path.getFileName().toString();
	}

	private static void print(Options options, SequenceResult result, CheckReportLlm.Labels labels, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(name(options.model.city), result));
			return;
		}
		if (options.llm.llm()) {
			llm(name(options.model.city), result, labels, options).forEach(out::println);
			return;
		}
		out.println(CheckReportText.status(result));
		if (!options.summary) {
			for (String line : CheckReportText.lines(result)) {
				out.println(line);
			}
		}
	}

	/**
	 * The tools version and the formats this jar holds.
	 * @return for example
	 * {@code tessera-tools 0.5.0 (format tessera 0.3.0, 0.4.0, 0.5.0, 0.6.0)}
	 */
	static String version() {
		return "tessera-tools " + toolsVersion() + " (format " + new TesseraSchema().extensionName() + " "
				+ String.join(", ", TesseraSchema.RELEASES) + ")";
	}

	/**
	 * The version in {@code META-INF/build-info.properties}, or {@code unknown} when the
	 * jar has none (a run from the IDE).
	 */
	private static String toolsVersion() {
		try (InputStream stream = ValidateCommand.class.getResourceAsStream("/META-INF/build-info.properties")) {
			if (stream == null) {
				return "unknown";
			}
			Properties info = new Properties();
			info.load(stream);
			return info.getProperty("build.version", "unknown");
		}
		catch (IOException ex) {
			return "unknown";
		}
	}

	/**
	 * The help text, from {@code usage.txt} beside this class.
	 * @return the text
	 */
	static String usage() {
		try (InputStream stream = ValidateCommand.class.getResourceAsStream("usage.txt")) {
			if (stream == null) {
				throw new IllegalStateException("usage.txt is missing from the jar");
			}
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException("Cannot read usage.txt", ex);
		}
	}

	private static final class Options {

		private boolean help;

		private boolean version;

		private boolean report;

		private boolean summary;

		private boolean batch;

		private final LlmOptions llm = new LlmOptions();

		private final WaiverOptions waivers = new WaiverOptions();

		private final Map<Path, Waivers> waiverFiles = new HashMap<>();

		private boolean noCjval;

		private boolean noGeometry;

		private boolean noFormat;

		private boolean evidence;

		private Path evidenceSchema;

		private List<String> only;

		private final Set<String> profiles = new LinkedHashSet<>();

		private final List<Path> extensions = new ArrayList<>();

		private final Model model = new Model();

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int i = 0; i < args.length && options.error == null; i++) {
				int waiver = options.waivers.take(args, i);
				if (waiver >= 0) {
					i = waiver;
					continue;
				}
				int taken = options.llm.take(args, i);
				if (taken >= 0) {
					i = taken;
					continue;
				}
				String arg = args[i];
				if (arg.startsWith("--rules=")) {
					options.value("--rules", arg.substring("--rules=".length()));
					continue;
				}
				switch (arg) {
					case "--help", "-h" -> {
						options.help = true;
					}
					case "--version" -> {
						options.version = true;
					}
					case "--report", "-r" -> {
						options.report = true;
					}
					case "--summary", "-s" -> {
						options.summary = true;
					}
					case "--batch" -> {
						options.batch = true;
					}
					case "--no-cjval" -> {
						options.noCjval = true;
					}
					case "--no-geometry" -> {
						options.noGeometry = true;
					}
					case "--no-format" -> {
						options.noFormat = true;
					}
					case "--evidence" -> {
						options.evidence = true;
					}
					case "--geojson", "-g", "--copy", "-c", "--schema-dir", "-d", "-e", "--extensionfiles", "--only",
							"--profile", "--rules", "--evidence-schema" -> {
						if (i + 1 >= args.length) {
							options.error = arg + " needs a value";
							return options;
						}
						options.value(arg, args[++i]);
					}
					default -> options.positional(arg);
				}
			}
			options.check();
			return options;
		}

		private void check() {
			if (this.error != null) {
				return;
			}
			if (this.noFormat
					&& (!this.model.copies.isEmpty() || this.model.schemaDir != null || this.model.rules != null)) {
				this.error = "--copy, --schema-dir and --rules are part of the format check; drop --no-format.";
			}
			else if (this.noFormat && this.profiles.contains(PROFILES.get(1))) {
				this.error = "--profile tessera-quality is part of the format check; drop --no-format.";
			}
			else if (this.batch && (this.model.city != null || this.model.geojson != null
					|| !this.model.copies.isEmpty() || this.model.schemaDir != null || this.model.rules != null)) {
				this.error = "--batch takes its files from the manifest on stdin, not from the command line.";
			}
			else if (this.batch && (this.report || this.summary)) {
				this.error = "--batch prints one JSON report per line, or --format llm; drop --report and --summary.";
			}
			else if (this.evidence && (this.model.geojson != null || !this.model.copies.isEmpty()
					|| this.model.schemaDir != null || this.only != null || !this.profiles.isEmpty() || this.noCjval
					|| this.noGeometry || this.noFormat)) {
				this.error = "--evidence chooses its own checks; it takes one file (or --batch), -e,"
						+ " --evidence-schema, --waivers and the output options.";
			}
			else if (this.evidenceSchema != null && !this.evidence) {
				this.error = "--evidence-schema needs --evidence.";
			}
			else if (this.waivers.error() != null) {
				this.error = this.waivers.error();
			}
			else {
				this.error = this.llm.error(this.report, this.summary);
			}
			if (this.error == null && this.model.rules != null && !this.llm.llm()) {
				this.error = "--rules needs --format llm.";
			}
		}

		private void value(String arg, String value) {
			switch (arg) {
				case "--geojson", "-g" -> {
					this.model.geojson = Path.of(value);
				}
				case "--schema-dir", "-d" -> {
					this.model.schemaDir = Path.of(value);
				}
				case "--rules" -> {
					this.model.rules = Path.of(value);
				}
				case "--evidence-schema" -> {
					this.evidenceSchema = Path.of(value);
				}
				case "-e", "--extensionfiles" -> {
					this.extensions.add(Path.of(value));
				}
				case "--only" -> {
					this.only = names(value, VALIDATORS, "validator");
				}
				case "--profile" -> {
					List<String> names = names(value, PROFILES, "profile");
					if (names != null) {
						this.profiles.addAll(names);
					}
				}
				default -> this.model.copies.add(Path.of(value));
			}
		}

		private List<String> names(String value, List<String> known, String what) {
			List<String> names = new ArrayList<>();
			for (String name : value.split(",")) {
				String trimmed = name.trim();
				if (!known.contains(trimmed)) {
					this.error = "Unknown " + what + " " + trimmed + "; known: " + String.join(", ", known);
					return null;
				}
				names.add(trimmed);
			}
			return names;
		}

		private void positional(String arg) {
			if (arg.startsWith("-")) {
				this.error = "Unknown option " + arg;
			}
			else if (this.model.city != null) {
				this.error = "Only one CityJSON file is accepted.";
			}
			else {
				this.model.city = Path.of(arg);
			}
		}

	}

}
