package org.alexmond.tesseratools.geojson.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.alexmond.tesseratools.common.CheckReportJson;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckReportText;
import org.alexmond.tesseratools.common.LlmOptions;
import org.alexmond.tesseratools.common.CheckSequence;
import org.alexmond.tesseratools.common.SequenceResult;
import org.alexmond.tesseratools.common.WaiverOptions;
import org.alexmond.tesseratools.geojson.GeoJsonChecks;

/**
 * Checks one GeoJSON file. {@code --report} prints the shared check report.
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
			SequenceResult result = CheckSequence.of(GeoJsonChecks.file())
				.withWaivers(options.waivers.waivers())
				.run(json);
			print(options, result, out);
			return result.isValid() ? 0 : 1;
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

	private static void print(Options options, SequenceResult result, PrintStream out) {
		if (options.report) {
			out.println(CheckReportJson.text(options.file.getFileName().toString(), result));
			return;
		}
		if (options.llm.llm()) {
			CheckReportLlm
				.lines(options.file.getFileName().toString(), result, CheckReportLlm.Labels.NONE, options.llm.limits())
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
				Usage: geojson FILE [-r|--report] [-s|--summary] [--format text|llm] [--max-ids N] [--max-lines N]
				                    [--waivers FILE]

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

				Exit status: 0 valid, 1 invalid, 2 the command could not be run.
				Warnings do not make the file invalid.
				""";
	}

	private static final class Options {

		private boolean help;

		private boolean report;

		private boolean summary;

		private final LlmOptions llm = new LlmOptions();

		private final WaiverOptions waivers = new WaiverOptions();

		private Path file;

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
			if (options.error == null) {
				options.error = options.waivers.error();
			}
			if (options.error == null) {
				options.error = options.llm.error(options.report, options.summary);
			}
			return options;
		}

	}

}
