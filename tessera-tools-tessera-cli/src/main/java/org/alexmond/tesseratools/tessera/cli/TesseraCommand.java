package org.alexmond.tesseratools.tessera.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.tessera.TesseraChecks;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a Tessera model, format 0.3.0: the main CityJSON file, its GeoJSON file when
 * given, and each publication copy given. {@code --report} prints the shared check
 * report.
 */
public final class TesseraCommand {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	static final String CITYJSON_SCHEMA = "tessera-model.cityjson.schema.json";

	static final String GEOJSON_SCHEMA = "tessera-model.geojson.schema.json";

	static final String EXTENSION = "tessera.ext.json";

	static final String TEMPORAL_EXTENSION = "tessera-temporal.ext.json";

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
			TesseraValidator validator = (options.schemaDir != null) ? fromDirectory(options.schemaDir)
					: new TesseraValidator();
			List<Check> checks = new ArrayList<>();
			checks.add(TesseraChecks.file(validator, (options.geojson != null) ? parse(options.geojson) : null));
			for (Path copy : options.copies) {
				checks.add(TesseraChecks.copy(validator, parse(copy)));
			}
			SequenceResult result = CheckSequence.of(checks.toArray(Check[]::new)).run(city);
			print(options, result, out);
			return result.isValid() ? 0 : 1;
		}
		catch (IOException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	/**
	 * A city's own built files, as the core writes them into a release folder. Only these
	 * files are used; the temporal extension is optional, the others are required.
	 */
	private static TesseraValidator fromDirectory(Path directory) throws IOException {
		if (!Files.isDirectory(directory)) {
			throw new IOException("Cannot read schema folder " + directory);
		}
		Path temporal = directory.resolve(TEMPORAL_EXTENSION);
		return TesseraValidator.of(read(directory.resolve(CITYJSON_SCHEMA)), read(directory.resolve(GEOJSON_SCHEMA)),
				read(directory.resolve(EXTENSION)), Files.isRegularFile(temporal) ? read(temporal) : null);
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

	private static void print(Options options, SequenceResult result, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(options.file.getFileName().toString(), result));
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
				               [-r|--report] [-s|--summary]

				Checks a Tessera model file against format 0.3.0: the JSON Schema, the format
				stamp, and cjval on the + copy with the tessera extensions. With --geojson, the
				GeoJSON file and its plan twins too. Each --copy is a publication copy: it must
				say what the main file says and pass cjval with the extensions it names.

				  --geojson     the model's GeoJSON file
				  --copy        a publication copy (repeat for more)
				  --schema-dir  the city's release folder: use its built schemas and extension
				                (tessera-model.cityjson.schema.json, tessera-model.geojson.schema.json,
				                tessera.ext.json, and tessera-temporal.ext.json when present) in
				                place of the format's own. Needed when the city adds words of its own.
				  --report      print the JSON report
				  --summary     print one status line

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				The parent and type rule (K2, K7) is not checked yet.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private Path file;

		private Path geojson;

		private Path schemaDir;

		private final List<Path> copies = new ArrayList<>();

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int i = 0; i < args.length; i++) {
				String arg = args[i];
				if ("--help".equals(arg) || "-h".equals(arg)) {
					options.help = true;
				}
				else if ("--report".equals(arg) || "-r".equals(arg)) {
					options.report = true;
				}
				else if ("--summary".equals(arg) || "-s".equals(arg)) {
					options.summary = true;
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
			return options;
		}

		private static boolean takesValue(String arg) {
			return switch (arg) {
				case "--geojson", "-g", "--copy", "-c", "--schema-dir", "-d" -> true;
				default -> false;
			};
		}

	}

}
