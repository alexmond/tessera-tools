package org.alexmond.tesseratools.geojson.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.alexmond.tesseratools.geojson.GeoJsonIssue;
import org.alexmond.tesseratools.geojson.GeoJsonReport;
import org.alexmond.tesseratools.geojson.GeoJsonValidator;

/**
 * Checks one GeoJSON file. {@code --report} prints JSON.
 */
public final class GeoJsonCommand {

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
			err.println("A GeoJSON file is required.");
			err.println(usage());
			return 2;
		}
		try {
			String json = read(options.file);
			GeoJsonReport report = GeoJsonValidator.fromString(json).validate();
			print(options, report, out);
			return report.isValid() ? 0 : 1;
		}
		catch (IOException ex) {
			err.println(ex.getMessage());
			return 2;
		}
	}

	private static String read(Path path) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Cannot read GeoJSON file " + path);
		}
		return Files.readString(path);
	}

	private static void print(Options options, GeoJsonReport report, PrintStream out) {
		if (options.report) {
			out.println(GeoJsonReportJson.text(options.file.getFileName().toString(), report));
			return;
		}
		out.println(status(report));
		if (!options.summary) {
			for (GeoJsonIssue issue : report.getIssues()) {
				out.println(issue.getCode() + " " + issue.getPath() + ": " + issue.getMessage());
			}
		}
	}

	private static String status(GeoJsonReport report) {
		if (!report.isValid()) {
			return "File is invalid";
		}
		return report.hasWarnings() ? "File is valid but has warnings" : "File is valid";
	}

	static String usage() {
		return """
				Usage: geojson FILE [-r|--report] [-s|--summary]

				  --report    print the JSON report
				  --summary   print one status line

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				Warnings do not make the file invalid.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private Path file;

		private String error;

		private static Options parse(String[] args) {
			Options options = new Options();
			for (String arg : args) {
				if ("--help".equals(arg) || "-h".equals(arg)) {
					options.help = true;
				}
				else if ("--report".equals(arg) || "-r".equals(arg)) {
					options.report = true;
				}
				else if ("--summary".equals(arg) || "-s".equals(arg)) {
					options.summary = true;
				}
				else if (arg.startsWith("-")) {
					options.error = "Unknown option " + arg;
				}
				else if (options.file != null) {
					options.error = "Only one GeoJSON file is accepted.";
				}
				else {
					options.file = Path.of(arg);
				}
			}
			return options;
		}

	}

}
