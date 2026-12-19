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
	static final List<String> PROFILES = List.of("closure");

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
			SequenceResult result = validate(options.model, options, new HashMap<>());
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
						SequenceResult result = validate(model, options, validators);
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
				: (model.schemaDir != null) ? "dir:" + model.schemaDir.toAbsolutePath().normalize() : "jar";
		RulesText text = rules.get(key);
		if (text == null) {
			text = RulesText.choose(model.rules, model.schemaDir);
			rules.put(key, text);
		}
		return GeometryChecks.labels().or(TesseraChecks.labels(text));
	}

	private static SequenceResult validate(Model model, Options options, Map<Path, TesseraValidator> validators)
			throws IOException {
		String city = read(model.city);
		Set<String> run = selected(model, options);
		List<Check> checks = new ArrayList<>();
		CjvalOnce once = new CjvalOnce();
		CjvalExtensions extensions = (run.contains("cjval") || run.contains("vocabulary"))
				? cjvalExtensions(city, model, options, validators) : null;
		if (run.contains("cjval")) {
			checks.add(once.remember(extensions.report(CjChecks.file(name(model.city), extensions.applied()))));
		}
		if (run.contains("geometry")) {
			checks.add(options.profiles.contains("closure") ? GeometryChecks.closure() : GeometryChecks.file());
		}
		String geoText = (model.geojson != null) ? read(model.geojson) : null;
		if (geoText != null && run.contains("geojson")) {
			checks.add(new Bound("geojson " + name(model.geojson), GeoJsonChecks.file(), geoText));
		}
		if (run.contains("tessera") || (run.contains("tessera-copy") && !model.copies.isEmpty())) {
			TesseraValidator validator = validator(model.schemaDir, validators);
			JsonNode geo = (geoText != null) ? parse(model.geojson, geoText) : null;
			if (run.contains("tessera")) {
				checks.add(once.drop(TesseraChecks.file(validator, geo)));
			}
			if (run.contains("tessera-copy")) {
				for (Path copy : model.copies) {
					checks.add(new Bound("tessera-copy " + name(copy),
							TesseraChecks.copy(validator, parse(copy, read(copy))), null));
				}
			}
		}
		if (run.contains("vocabulary")) {
			VocabularyChecks vocabulary = VocabularyChecks.of(extensions.applied());
			if (vocabulary.declared() || model.only != null || options.only != null) {
				checks.add(vocabulary.cityJson());
			}
		}
		if (checks.isEmpty()) {
			throw new IOException("Nothing to run: the selection " + run + " has no check for these files");
		}
		return CheckSequence.of(checks.toArray(Check[]::new)).withWaivers(waivers(model, options)).run(city);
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
			format = validator(model.schemaDir, validators).extensionsNamed(doc);
		}
		return new CjvalExtensions(doc, given, format);
	}

	private static TesseraValidator validator(Path schemaDir, Map<Path, TesseraValidator> validators)
			throws IOException {
		Path key = (schemaDir != null) ? schemaDir.toAbsolutePath().normalize() : Path.of("");
		TesseraValidator validator = validators.get(key);
		if (validator == null) {
			validator = (schemaDir != null) ? TesseraValidator.fromReleaseFolder(schemaDir) : new TesseraValidator();
			validators.put(key, validator);
		}
		return validator;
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
	 * The tools version and the format this jar pins.
	 * @return for example {@code tessera-tools 0.1.0 (format tessera 0.3.0)}
	 */
	static String version() {
		TesseraSchema format = new TesseraSchema();
		return "tessera-tools " + toolsVersion() + " (format " + format.extensionName() + " " + format.release() + ")";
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

	static String usage() {
		return """
				Usage: tessera-tools CITY.city.json [-g|--geojson FILE] [-c|--copy FILE]... [-d|--schema-dir DIR]
				                     [--only NAMES] [--no-cjval] [--no-geometry] [--no-format]
				                     [-e|--extensionfiles EXT]... [--profile NAMES] [-r|--report] [-s|--summary]
				                     [--format text|llm] [--max-ids N] [--max-lines N] [--rules FILE]
				                     [--waivers FILE]
				       tessera-tools --batch [options] < manifest.jsonl
				       tessera-tools --version

				Runs every check on a Tessera model, format 0.3.0, and prints one report:
				  cjval              the CityJSON file: schema and structure (cjval 0.10.0), with
				                     the Extensions it names in `extensions` (the format's files)
				                     and any -e files
				  geometry           its surfaces and solids
				  geojson FILE       the GeoJSON file: RFC 7946
				  tessera            the format 0.3.0 check: both JSON Schemas, plan twins, the
				                     parent and type rule, the format stamp, cjval on the + copy
				                     with the tessera extensions
				  tessera-copy FILE  a publication copy: it says what the main file says, and
				                     passes cjval with the extensions it names
				  vocabulary         the open lists of format 0.4.0: each +kind word and each
				                     +assessment facet name is declared by one of the applied
				                     extensions (their "tesseraVocabulary"), a kind object sits
				                     only on its own kind, and at most one per object (K4).
				                     Runs when an applied extension declares words, or when
				                     named in --only

				  --geojson      the model's GeoJSON file
				  --copy         a publication copy (repeat for more)
				  --schema-dir   the city's release folder: its built schemas, extensions and
				                 format.json, in place of the format's own; a missing file is an error
				  --only NAMES   run only these validators, comma-separated:
				                 cjval, geometry, geojson, tessera, tessera-copy, vocabulary
				  --no-cjval     skip raw cjval (the tessera check still runs cjval on the + copy)
				  --no-geometry  skip the surface and solid check
				  --no-format    skip the format check (tessera and tessera-copy), for a CityJSON
				                 file that is not a Tessera model
				  -e EXT         an extension file for raw cjval (repeat for more). It is applied
				                 only when the file declares it in `extensions` (by name, else
				                 by url); one the file does not declare is a warning, and a
				                 declared extension with no schema is an error. A schema with
				                 a $ref to another file cannot be checked (exit 2); nothing
				                 is downloaded
				  --profile NAMES  closure: the geometry check runs on solids only, and reports
				                 only 301, 302, 303, 305, 307 and 405 (is each shell closed)
				  --batch        read a manifest on stdin, one JSON object per line:
				                 {"city": F, "geojson": F, "copies": [F], "schema_dir": D, "only": [N],
				                  "rules": F, "waivers": F}
				                 (only "city" is required); print one check_report per line, in
				                 order, with "line": N. The options above apply to every line;
				                 a line's "only" replaces --only.
				  --report       print the JSON report
				  --summary      print one status line
				  --format llm   print plain lines a model reads as they are: a verdict, counts
				                 per rule, then each rule's findings, repeated ones grouped;
				                 the same findings as --report; with --batch, one block per
				                 line in place of the JSON lines (text, the default, keeps them)
				  --max-ids N    with --format llm: object ids shown per grouped line (10)
				  --max-lines N  with --format llm: lines per file (200); finding lines past
				                 it are cut, every rule's header and fix line are kept
				  --waivers FILE the owner's accepted findings and skipped rules, as JSON or YAML
				                 (.yaml/.yml):
				                 {"waive": [{check, code, path, who, date, reason}], "skip":
				                 [{check, code, who, date, reason}]}. A waived finding is still
				                 reported with its reason and does not make the file invalid; a
				                 waiver that matches nothing is a warning
				  --rules FILE   with --format llm: the rules.json that names each format rule
				                 and says how to fix a finding. Default: the schema folder's
				                 rules.json when --schema-dir is given (none there: rule ids
				                 only), else the copy in the jar. The checks never read it.
				  --version      print the tools version and the format it pins

				Exit status: 0 valid, 1 invalid, 2 the command could not be run. In batch mode:
				2 when any line could not run (its report has a "run" validator with a
				cannot_run finding), else 1 when any line is invalid, else 0.
				Warnings do not make the file invalid.
				""";
	}

	/**
	 * The files of one model.
	 */
	private static final class Model {

		/**
		 * The city path as the manifest gives it, for the report's {@code file}.
		 */
		private String name;

		private Path city;

		private Path geojson;

		private Path schemaDir;

		private Path rules;

		private Path waivers;

		private final List<Path> copies = new ArrayList<>();

		private List<String> only;

		static Model of(JsonNode line) {
			if (!line.isObject()) {
				throw new IllegalArgumentException("A manifest line must be a JSON object");
			}
			Model model = new Model();
			String city = line.path("city").asString("");
			if (city.isEmpty()) {
				throw new IllegalArgumentException("A manifest line needs \"city\"");
			}
			model.name = city;
			model.city = Path.of(city);
			model.geojson = path(line.get("geojson"));
			model.schemaDir = path(line.get("schema_dir"));
			model.rules = path(line.get("rules"));
			model.waivers = path(line.get("waivers"));
			for (JsonNode copy : line.path("copies")) {
				model.copies.add(Path.of(copy.asString()));
			}
			if (line.has("only")) {
				model.only = new ArrayList<>();
				for (JsonNode name : line.get("only")) {
					model.only.add(name.asString());
				}
			}
			return model;
		}

		private static Path path(JsonNode node) {
			return (node != null && node.isString()) ? Path.of(node.asString()) : null;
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
					case "--geojson", "-g", "--copy", "-c", "--schema-dir", "-d", "-e", "--extensionfiles", "--only",
							"--profile", "--rules" -> {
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
			else if (this.batch && (this.model.city != null || this.model.geojson != null
					|| !this.model.copies.isEmpty() || this.model.schemaDir != null || this.model.rules != null)) {
				this.error = "--batch takes its files from the manifest on stdin, not from the command line.";
			}
			else if (this.batch && (this.report || this.summary)) {
				this.error = "--batch prints one JSON report per line, or --format llm; drop --report and --summary.";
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
