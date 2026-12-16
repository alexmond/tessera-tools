package org.alexmond.tesseratools.cjval.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.LlmOptions;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.common.WaiverOptions;
import org.alexmond.tesseratools.common.Waivers;
import org.alexmond.tesseratools.geometry.GeometryChecks;

/**
 * Checks one CityJSON file. The schema check runs first, then the surface and solid
 * check. {@code --no-geometry} runs the schema check only, as cjval 0.10.0 does.
 * {@code --report} prints one shared report. There is no terminal UI, and CityJSONSeq is
 * not in this version.
 */
public final class CjvalCommand {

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
			SequenceResult result = validate(options);
			print(options, result, out);
			return result.isValid() ? 0 : 1;
		}
		catch (IOException | IllegalArgumentException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	private static SequenceResult validate(Options options) throws IOException {
		String json = read(options.file, "CityJSON file");
		List<String> extensions = new ArrayList<>();
		for (Path extension : options.extensions) {
			extensions.add(read(extension, "extension"));
		}
		String name = options.file.getFileName().toString();
		Waivers waivers = options.waivers.waivers();
		if (options.noGeometry) {
			return CheckSequence.of(CjChecks.file(name, extensions)).withWaivers(waivers).run(json);
		}
		return CheckSequence.of(CjChecks.file(name, extensions), GeometryChecks.file()).withWaivers(waivers).run(json);
	}

	private static String read(Path path, String label) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Cannot read " + label + " " + path);
		}
		return Files.readString(path);
	}

	private static void print(Options options, SequenceResult result, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(options.file.getFileName().toString(), result));
			return;
		}
		if (options.llm.llm()) {
			CheckReportLlm
				.lines(options.file.getFileName().toString(), result, GeometryChecks.labels(), options.llm.limits())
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
				Usage: cjval FILE [-r|--report] [-s|--summary] [--no-geometry] [-e|--extensionfiles EXT]...
				             [--format text|llm] [--max-ids N] [--max-lines N] [--waivers FILE]

				  --report       print the JSON report
				  --summary      print one status line
				  --format llm   print plain lines a model reads as they are: a verdict, counts
				                 per rule, then each rule's findings, repeated ones grouped;
				                 the same findings as --report
				  --max-ids N    with --format llm: object ids shown per grouped line (10)
				  --max-lines N  with --format llm: lines per file (200); finding lines past
				                 it are cut, every rule's header line is kept
				  --waivers FILE the owner's accepted findings and skipped rules, as JSON or YAML
				                 (.yaml/.yml):
				                 {"waive": [{check, code, path, who, date, reason}], "skip":
				                 [{check, code, who, date, reason}]}. A waived finding is still
				                 reported with its reason and does not make the file invalid; a
				                 waiver that matches nothing is a warning
				  --no-geometry  skip the surface and solid check; the result is the cjval 0.10.0 verdict
				  -e EXT         read a CityJSON extension file; repeat for more than one

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				The file is invalid when the schema check fails or a surface or solid check fails.
				--report prints one check_report. Each validator is one entry.
				Warnings do not make the file invalid.
				Extensions are not downloaded: pass each one with -e.
				A + name with no extension given is an error, even when the file names a url.
				CityJSONSeq is not in this version.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private final LlmOptions llm = new LlmOptions();

		private final WaiverOptions waivers = new WaiverOptions();

		private boolean noGeometry;

		private final List<Path> extensions = new ArrayList<>();

		private Path file;

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int index = 0; index < args.length; index++) {
				int waiver = options.waivers.take(args, index);
				if (waiver >= 0) {
					index = waiver;
					continue;
				}
				int taken = options.llm.take(args, index);
				if (taken >= 0) {
					index = taken;
					continue;
				}
				String arg = args[index];
				if ("--help".equals(arg) || "-h".equals(arg)) {
					options.help = true;
				}
				else if ("--report".equals(arg) || "-r".equals(arg)) {
					options.report = true;
				}
				else if ("--summary".equals(arg) || "-s".equals(arg)) {
					options.summary = true;
				}
				else if ("--no-geometry".equals(arg)) {
					options.noGeometry = true;
				}
				else if ("-e".equals(arg) || "--extensionfiles".equals(arg)) {
					index = extension(options, args, index);
				}
				else if (arg.startsWith("--extensionfiles=")) {
					options.extensions.add(Path.of(arg.substring("--extensionfiles=".length())));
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
			return options;
		}

		private static int extension(Options options, String[] args, int index) {
			if (index + 1 >= args.length) {
				options.error = "An extension path is required after -e.";
				return index;
			}
			options.extensions.add(Path.of(args[index + 1]));
			return index + 1;
		}

	}

}
