package org.alexmond.tesseratools.common;

import java.io.IOException;
import java.nio.file.Path;

/**
 * The {@code --waivers FILE} option, shared by the executables: the owner's accepted
 * findings and skipped rules ({@link Waivers}). It takes a space or an equals sign. No
 * Spring.
 */
public final class WaiverOptions {

	private static final String NAME = "--waivers";

	private Path file;

	private String error;

	/**
	 * Takes {@code --waivers} at this index, with its value.
	 * @param args the arguments
	 * @param index the index of the argument to look at
	 * @return the index of the last argument taken, or -1 when the argument is not this
	 * option
	 */
	public int take(String[] args, int index) {
		String arg = args[index];
		if (arg.startsWith(NAME + "=")) {
			this.file = Path.of(arg.substring(NAME.length() + 1));
			return index;
		}
		if (!NAME.equals(arg)) {
			return -1;
		}
		if (index + 1 >= args.length) {
			this.error = NAME + " needs a file";
			return index;
		}
		this.file = Path.of(args[index + 1]);
		return index + 1;
	}

	/**
	 * The file given.
	 * @return the file, or null when the option was not given
	 */
	public Path file() {
		return this.file;
	}

	/**
	 * The parse error.
	 * @return the message, or null when the option parsed
	 */
	public String error() {
		return this.error;
	}

	/**
	 * The waivers of the file given.
	 * @return the waivers, or {@link Waivers#NONE} when no file was given
	 * @throws IOException when the file cannot be read or is not a waiver file
	 */
	public Waivers waivers() throws IOException {
		return (this.file != null) ? Waivers.read(this.file) : Waivers.NONE;
	}

}
