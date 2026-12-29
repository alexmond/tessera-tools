package org.alexmond.tesseratools.tessera.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.LlmOptions;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.common.WaiverOptions;
import org.alexmond.tesseratools.tessera.RulesText;
import org.alexmond.tesseratools.tessera.TesseraChecks;
import org.alexmond.tesseratools.tessera.TesseraSchema;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a Tessera model in the format its stamp names: the main CityJSON file, its
 * GeoJSON file when given, and each publication copy given. {@code --report} prints the
 * shared check report.
 */
public final class TesseraCommand {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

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
		if (options.error != null) {
			err.println(options.error);
			err.println(usage());
			return 2;
		}
		if (options.file == null) {
			err.println("A CityJSON file is required.");
			err.println(usage());
			return 2;
		}
		try {
			String city = read(options.file);
			TesseraValidator validator = (options.schemaDir != null)
					? TesseraValidator.fromReleaseFolder(options.schemaDir) : TesseraValidator.bundled(release(city));
			List<Check> checks = new ArrayList<>();
			checks.add(TesseraChecks.file(validator, (options.geojson != null) ? parse(options.geojson) : null,
					options.quality));
			List<JsonNode> copies = new ArrayList<>();
			for (Path copy : options.copies) {
				JsonNode doc = parse(copy);
				copies.add(doc);
				checks.add(TesseraChecks.copy(validator, doc, options.quality));
			}
			// from 0.4.0: a declared extension with no file stops the run
			validator.readDeclared(city);
			if (validator.readsExtensionsByName()) {
				for (JsonNode copy : copies) {
					validator.readDeclared(copy.toString());
				}
			}
			RulesText rules = !options.llm.llm() ? RulesText.NONE : (options.rules != null || options.schemaDir != null)
					? RulesText.choose(options.rules, options.schemaDir) : RulesText.bundled(release(city));
			SequenceResult result = CheckSequence.of(checks.toArray(Check[]::new))
				.withWaivers(options.waivers.waivers())
				.run(city);
			print(options, result, rules, out);
			return result.isValid() ? 0 : 1;
		}
		catch (IOException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	/**
	 * The format the file's stamp names. A text that is not JSON is left to the checks.
	 */
	private static String release(String city) throws IOException {
		try {
			return TesseraSchema.releaseOf(MAPPER.readTree(city));
		}
		catch (JacksonException ex) {
			return TesseraSchema.RELEASES.get(0);
		}
	}

	private static JsonNode parse(Path path) throws IOException {
		try {
			return MAPPER.readTree(read(path));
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

	private static void print(Options options, SequenceResult result, RulesText rules, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(options.file.getFileName().toString(), result));
			return;
		}
		if (options.llm.llm()) {
			CheckReportLlm
				.lines(options.file.getFileName().toString(), result, TesseraChecks.labels(rules), options.llm.limits())
				.forEach(out::println);
			return;
		}
		out.println(CheckReportText.status(result));
		if (!options.summary) {
			for (String line : CheckReportText.lines(result)) {
				out.println(line);
			}
		}
	}

	static String usage() {
		return """
				Usage: tessera CITY.city.json [-g|--geojson FILE] [-c|--copy FILE]... [-d|--schema-dir DIR]
				               [-r|--report] [-s|--summary] [--format text|llm] [--max-ids N] [--max-lines N]
				               [--rules FILE] [--waivers FILE] [--profile tessera-quality]

				Checks a Tessera model file against the format its stamp names (0.3.0, 0.4.0,
				0.5.0 or 0.6.0; another needs --schema-dir): the JSON Schema, the format
				stamp, and cjval on the + copy with the tessera extensions. With --geojson, the
				GeoJSON file and its plan twins too. Each --copy is a publication copy: it must
				say what the main file says and pass cjval with the extensions it names.

				  --geojson     the model's GeoJSON file
				  --copy        a publication copy (repeat for more)
				  --schema-dir  the city's release folder: use its built schemas and extension
				                (tessera-model.cityjson.schema.json, tessera-model.geojson.schema.json,
				                tessera.ext.json, format.json, and tessera-temporal.ext.json when
				                present) in place of the format's own; nothing comes from this jar.
				                Needed when the city adds words of its own. When its format.json
				                stamps 0.4.0 or later, each extension the file declares is read as
				                NAME.ext.json, and no other; a declared one with no file stops (exit 2).
				  --profile tessera-quality
				                also run the optional rules excavated-coverage (once an object
				                has `excavated`, every object has it, with a basis) and, from
				                format 0.4.0, part-certainty (a warning: a part's
				                assessment.object.p is above that of an object it is part of). The
				                profile's other rules are not run and are listed as such
				  --report      print the JSON report
				  --summary     print one status line
				  --format llm  print plain lines a model reads as they are: a verdict, counts
				                per rule, then each rule's findings, repeated ones grouped;
				                the same findings as --report
				  --max-ids N   with --format llm: object ids shown per grouped line (10)
				  --max-lines N with --format llm: lines per file (200); finding lines past it
				                are cut, every rule's header and fix line are kept
				  --waivers FILE
				                the owner's accepted findings and skipped rules, as JSON or YAML
				                (.yaml/.yml):
				                {"waive": [{check, code, path, who, date, reason}], "skip":
				                [{check, code, who, date, reason}]}. A waived finding is still
				                reported with its reason and does not make the file invalid; a
				                waiver that matches nothing is a warning
				  --rules FILE  with --format llm: the rules.json that names each format rule
				                and says how to fix a finding. Default: the schema folder's
				                rules.json when --schema-dir is given (none there: rule ids
				                only), else the copy in this jar. The checks never read it.

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private boolean quality;

		private final LlmOptions llm = new LlmOptions();

		private final WaiverOptions waivers = new WaiverOptions();

		private Path file;

		private Path geojson;

		private Path schemaDir;

		private Path rules;

		private final List<Path> copies = new ArrayList<>();

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int i = 0; i < args.length; i++) {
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
					options.rules = Path.of(arg.substring("--rules=".length()));
				}
				else if ("--help".equals(arg) || "-h".equals(arg)) {
					options.help = true;
				}
				else if ("--report".equals(arg) || "-r".equals(arg)) {
					options.report = true;
				}
				else if ("--summary".equals(arg) || "-s".equals(arg)) {
					options.summary = true;
				}
				else if ("--profile".equals(arg)) {
					if (i + 1 >= args.length || !"tessera-quality".equals(args[i + 1])) {
						options.error = "--profile needs a profile; known: tessera-quality";
						break;
					}
					options.quality = true;
					i++;
				}
				else if (takesValue(arg)) {
					if (i + 1 >= args.length) {
						options.error = arg + " needs a file";
						break;
					}
					Path value = Path.of(args[++i]);
					if ("--geojson".equals(arg) || "-g".equals(arg)) {
						options.geojson = value;
					}
					else if ("--schema-dir".equals(arg) || "-d".equals(arg)) {
						options.schemaDir = value;
					}
					else if ("--rules".equals(arg)) {
						options.rules = value;
					}
					else {
						options.copies.add(value);
					}
				}
				else if (arg.startsWith("-")) {
					options.error = "Unknown option " + arg;
				}
				else if (options.file != null) {
					options.error = "Only one CityJSON file is accepted.";
				}
				else {
					options.file = Path.of(arg);
				}
			}
			if (options.error == null) {
				options.error = options.waivers.error();
			}
			if (options.error == null) {
				options.error = options.llm.error(options.report, options.summary);
			}
			if (options.error == null && options.rules != null && !options.llm.llm()) {
				options.error = "--rules needs --format llm.";
			}
			return options;
		}

		private static boolean takesValue(String arg) {
			return switch (arg) {
				case "--geojson", "-g", "--copy", "-c", "--schema-dir", "-d", "--rules" -> true;
				default -> false;
			};
		}

	}

}
