package org.alexmond.tesseratools.common;

/**
 * The command-line options of {@link CheckReportLlm}: {@code --format text|llm},
 * {@code --max-ids N} and {@code --max-lines N}, each also as {@code --name=value}. A
 * command hands each argument to {@link #take(String[], int)} before its own options. No
 * Spring.
 */
public final class LlmOptions {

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
		int equals = arg.indexOf('=');
		String name = (equals > 0) ? arg.substring(0, equals) : arg;
		if (!"--format".equals(name) && !"--max-ids".equals(name) && !"--max-lines".equals(name)) {
			return -1;
		}
		if (equals > 0) {
			read(name, arg.substring(equals + 1));
			return index;
		}
		if (index + 1 >= args.length) {
			this.error = arg + " needs a value";
			return index;
		}
		read(arg, args[index + 1]);
		return index + 1;
	}

	private void read(String arg, String value) {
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
