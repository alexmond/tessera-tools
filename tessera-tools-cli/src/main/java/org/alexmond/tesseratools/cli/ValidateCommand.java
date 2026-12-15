package org.alexmond.tesseratools.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.geojson.GeoJsonChecks;
import org.alexmond.tesseratools.geometry.GeometryChecks;
import org.alexmond.tesseratools.tessera.TesseraChecks;
import org.alexmond.tesseratools.tessera.TesseraValidator;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every check on a Tessera model in one report: cjval on the CityJSON file, its surfaces
 * and solids, the GeoJSON file (RFC 7946), and the format 0.3.0 check of the pair and of
 * each publication copy.
 */
public final class ValidateCommand {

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
			SequenceResult result = CheckSequence.of(checks(options).toArray(Check[]::new)).run(city);
			print(options, result, out);
			return result.isValid() ? 0 : 1;
		}
		catch (IOException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	private static List<Check> checks(Options options) throws IOException {
		List<Check> checks = new ArrayList<>();
		checks.add(CjChecks.file(options.file.getFileName().toString(), List.of()));
		if (!options.noGeometry) {
			checks.add(GeometryChecks.file());
		}
		String geoText = (options.geojson != null) ? read(options.geojson) : null;
		if (geoText != null) {
			checks.add(new Bound("geojson " + name(options.geojson), GeoJsonChecks.file(), geoText));
		}
		if (options.noFormat) {
			return checks;
		}
		TesseraValidator validator = (options.schemaDir != null) ? TesseraValidator.fromReleaseFolder(options.schemaDir)
				: new TesseraValidator();
		JsonNode geo = (geoText != null) ? parse(options.geojson, geoText) : null;
		checks.add(TesseraChecks.file(validator, geo));
		for (Path copy : options.copies) {
			checks.add(new Bound("tessera-copy " + name(copy), TesseraChecks.copy(validator, parse(copy, read(copy))),
					null));
		}
		return checks;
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

	private static void print(Options options, SequenceResult result, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(name(options.file), result));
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
				Usage: tessera-tools CITY.city.json [-g|--geojson FILE] [-c|--copy FILE]... [-d|--schema-dir DIR]
				                     [--no-geometry] [--no-format] [-r|--report] [-s|--summary]

				Runs every check on a Tessera model, format 0.3.0, and prints one report:
				  cjval              the CityJSON file: schema and structure (cjval 0.10.0)
				  geometry           its surfaces and solids
				  geojson FILE       the GeoJSON file: RFC 7946
				  tessera            the format 0.3.0 check: both JSON Schemas, plan twins, the
				                     format stamp, cjval on the + copy with the tessera extensions
				  tessera-copy FILE  a publication copy: it says what the main file says, and
				                     passes cjval with the extensions it names

				  --geojson      the model's GeoJSON file
				  --copy         a publication copy (repeat for more)
				  --schema-dir   the city's release folder: use its built schemas and extension
				                 in place of the format's own (for a city with words of its own)
				  --no-geometry  skip the surface and solid check
				  --no-format    skip the format 0.3.0 check (for a CityJSON file that is not a
				                 Tessera model: it has no format stamp)
				  --report       print the JSON report
				  --summary      print one status line

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				Warnings do not make the file invalid. The parent and type rule (K2, K7) is not
				checked yet.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private boolean noGeometry;

		private boolean noFormat;

		private Path file;

		private Path geojson;

		private Path schemaDir;

		private final List<Path> copies = new ArrayList<>();

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int i = 0; i < args.length; i++) {
				String arg = args[i];
				switch (arg) {
					case "--help", "-h" -> {
						options.help = true;
					}
					case "--report", "-r" -> {
						options.report = true;
					}
					case "--summary", "-s" -> {
						options.summary = true;
					}
					case "--no-geometry" -> {
						options.noGeometry = true;
					}
					case "--no-format" -> {
						options.noFormat = true;
					}
					case "--geojson", "-g", "--copy", "-c", "--schema-dir", "-d" -> {
						if (i + 1 >= args.length) {
							options.error = arg + " needs a file";
							return options;
						}
						options.value(arg, Path.of(args[++i]));
					}
					default -> options.positional(arg);
				}
			}
			if (options.noFormat && (!options.copies.isEmpty() || options.schemaDir != null)) {
				options.error = "--copy and --schema-dir are part of the format check; drop --no-format.";
			}
			return options;
		}

		private void value(String arg, Path value) {
			switch (arg) {
				case "--geojson", "-g" -> {
					this.geojson = value;
				}
				case "--schema-dir", "-d" -> {
					this.schemaDir = value;
				}
				default -> this.copies.add(value);
			}
		}

		private void positional(String arg) {
			if (arg.startsWith("-")) {
				this.error = "Unknown option " + arg;
			}
			else if (this.file != null) {
				this.error = "Only one CityJSON file is accepted.";
			}
			else {
				this.file = Path.of(arg);
			}
		}

	}

}
