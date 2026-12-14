package org.alexmond.tesseratools.cjval.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.alexmond.tesseratools.cjval.CjReport;
import org.alexmond.tesseratools.cjval.CjValidator;
import org.alexmond.tesseratools.cjval.ValSummary;

/**
 * Checks one CityJSON file. {@code --report} prints JSON. There is no terminal UI, and
 * CityJSONSeq is not in this version.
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
			CjReport report = validate(options);
			print(options, report, out);
			return report.isValid() ? 0 : 1;
		}
		catch (IOException | IllegalArgumentException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	private static CjReport validate(Options options) throws IOException {
		CjValidator validator = CjValidator.fromString(read(options.file, "CityJSON file"));
		for (Path extension : options.extensions) {
			validator.addExtension(read(extension, "extension"));
		}
		return validator.getReport(options.file.getFileName().toString());
	}

	private static String read(Path path, String label) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Cannot read " + label + " " + path);
		}
		return Files.readString(path);
	}

	private static void print(Options options, CjReport report, PrintStream out) {
		if (options.report) {
			out.println(CjvalReportJson.text(report));
			return;
		}
		out.println(status(report));
		if (!options.summary) {
			lines(report.getChecks().getErrors(), out);
			lines(report.getChecks().getWarnings(), out);
		}
	}

	private static String status(CjReport report) {
		if (!report.isValid()) {
			return "File is invalid";
		}
		return report.hasWarnings() ? "File is valid but has warnings" : "File is valid";
	}

	private static void lines(Map<String, ValSummary> checks, PrintStream out) {
		for (Map.Entry<String, ValSummary> entry : checks.entrySet()) {
			if (entry.getValue().hasErrors()) {
				for (String error : entry.getValue().getErrors()) {
					out.println(entry.getKey() + ": " + error);
				}
			}
		}
	}

	static String usage() {
		return """
				Usage: cjval FILE [-r|--report] [-s|--summary] [-e|--extensionfiles EXT]...

				  --report    print the JSON report
				  --summary   print one status line
				  -e EXT      read a CityJSON extension file; repeat for more than one

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				Warnings do not make the file invalid.
				CityJSONSeq is not in this version.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private final List<Path> extensions = new ArrayList<>();

		private Path file;

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (int index = 0; index < args.length; index++) {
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
