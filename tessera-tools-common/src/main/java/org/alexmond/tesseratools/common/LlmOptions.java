package org.alexmond.tesseratools.common;

/**
 * The command-line options of {@link CheckReportLlm}: {@code --format text|llm},
 * {@code --max-ids N} and {@code --max-lines N}. A command hands each argument to
 * {@link #take(String[], int)} before its own options. No Spring.
 */
public final class LlmOptions {

	/** The usage lines for the three options, indented as the commands print them. */
	public static final String USAGE = """
			  --format llm   print plain lines a model reads as they are: a verdict, counts
			                 per rule, then each rule's findings, repeated ones grouped;
			                 the same findings as --report
			  --max-ids N    with --format llm: object ids shown per grouped line (10)
			  --max-lines N  with --format llm: lines per file (200); finding lines past
			                 it are cut, every rule's header line is kept
			""";

	private boolean llm;

	private int ids = CheckReportLlm.DEFAULT_IDS;

	private int lines = CheckReportLlm.DEFAULT_LINES;

	private boolean limitsGiven;

	private String error;

	/**
	 * Read one of the three options at {@code index}.
	 * @param args the arguments
	 * @param index the argument to read
	 * @return the index of the last argument read, or -1 when the argument is not one of
	 * these options
	 */
	public int take(String[] args, int index) {
		String arg = args[index];
		if (!"--format".equals(arg) && !"--max-ids".equals(arg) && !"--max-lines".equals(arg)) {
			return -1;
		}
		if (index + 1 >= args.length) {
			this.error = arg + " needs a value";
			return index;
		}
		String value = args[index + 1];
		switch (arg) {
			case "--format" -> {
				if ("llm".equals(value) || "text".equals(value)) {
					this.llm = "llm".equals(value);
				}
				else {
					this.error = "Unknown format " + value + "; known: text, llm";
				}
			}
			case "--max-ids" -> {
				this.ids = count(arg, value);
			}
			default -> {
				this.lines = count(arg, value);
			}
		}
		return index + 1;
	}

	/**
	 * The error, after every argument was read.
	 * @param report whether {@code --report} was given
	 * @param summary whether {@code --summary} was given
	 * @return the message, or null when the options agree
	 */
	public String error(boolean report, boolean summary) {
		if (this.error != null) {
			return this.error;
		}
		if (this.llm && (report || summary)) {
			return "--format llm is its own output; drop --report and --summary.";
		}
		if (this.limitsGiven && !this.llm) {
			return "--max-ids and --max-lines need --format llm.";
		}
		return null;
	}

	/**
	 * Whether {@code --format llm} was given.
	 * @return true for the llm format
	 */
	public boolean llm() {
		return this.llm;
	}

	/**
	 * The size limits given, or the defaults.
	 * @return the limits
	 */
	public CheckReportLlm.Limits limits() {
		return new CheckReportLlm.Limits(this.ids, this.lines);
	}

	private int count(String arg, String value) {
		this.limitsGiven = true;
		try {
			int count = Integer.parseInt(value);
			if (count >= 1) {
				return count;
			}
		}
		catch (NumberFormatException ignored) {
			// stated below
		}
		this.error = arg + " needs a whole number of at least 1";
		return 1;
	}

}
