package org.alexmond.tesseratools.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * The owner's accepted findings and skipped rules, read from a JSON or YAML file, like a
 * PMD or checkstyle suppressions file. A file named {@code .yaml} or {@code .yml} is read
 * as YAML, any other as JSON; the content is the same. No Spring.
 *
 * <pre>
 * {"waive": [{"check": "tessera", "code": "within-support", "path": "w-half",
 *             "who": "alex", "date": "2026-12-16", "reason": "..."}],
 *  "skip":  [{"check": "geometry", "code": "203",
 *             "who": "alex", "date": "2026-12-16", "reason": "..."}]}
 * </pre>
 *
 * <ul>
 * <li>A {@code waive} entry accepts the findings of one validator and code whose path
 * (the object id) matches {@code path}: exact, or a glob with {@code *} and {@code ?}.
 * Without {@code path} it accepts every finding of that code. The check still runs; an
 * accepted finding is still reported, marked waived with its reason, and does not make
 * the file invalid. An entry whose validator ran and that accepts nothing is reported as
 * a warning; an entry for a validator that did not run is not.</li>
 * <li>A {@code skip} entry drops every finding of one validator and code, like a disabled
 * rule. Each validator that ran lists its skipped codes as not checked, with the
 * reason.</li>
 * </ul>
 * {@code check} is the validator name without its file ({@code geojson}, not
 * {@code geojson model.geojson}). {@code who}, {@code date} and {@code reason} are
 * required. A top-level {@code ship} key holds the Tessera core's own whole-check
 * waivers; it is skipped here. Any other unknown key is an error, and so is an entry for
 * a code in {@link #NOT_JSON}: a file that is not JSON was not checked, so nothing can be
 * accepted.
 */
public final class Waivers {

	/** No waivers: results pass through unchanged. */
	public static final Waivers NONE = new Waivers(List.of(), List.of());

	/** The name of the result that reports unused waivers. */
	public static final String CHECK = "waivers";

	/** The code of an unused waiver. */
	public static final String UNUSED = "unused_waiver";

	/**
	 * The codes of a file that is not JSON ({@code json_syntax} from cjval and the format
	 * check, {@code json-syntax} from the GeoJSON check). They cannot be waived or
	 * skipped: the checks did not run on such a file, so there is nothing to accept.
	 */
	public static final Set<String> NOT_JSON = Set.of("json_syntax", "json-syntax");

	/**
	 * Codes of one validator that mean its check did not run, as {@code check code}:
	 * geometry 901, input that is not CityJSON or a geometry that is not an object or a
	 * list, so that object's geometry was never checked. They cannot be waived or skipped
	 * either; the fix is in the file.
	 */
	public static final Set<String> NOT_RUN = Set.of("geometry 901");

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final YAMLMapper YAML = YAMLMapper.builder().build();

	/**
	 * The Tessera core's own whole-check waivers, kept in the same file. They are the
	 * core's to read and check; this reader skips them.
	 */
	private static final String SHIP = "ship";

	private static final Set<String> TOP = Set.of("waive", "skip", SHIP);

	private static final Set<String> WAIVE_KEYS = Set.of("check", "code", "path", "who", "date", "reason");

	private static final Set<String> SKIP_KEYS = Set.of("check", "code", "who", "date", "reason");

	private final List<Entry> waive;

	private final List<Entry> skip;

	private Waivers(List<Entry> waive, List<Entry> skip) {
		this.waive = List.copyOf(waive);
		this.skip = List.copyOf(skip);
	}

	/**
	 * Reads a waiver file.
	 * @param file the file
	 * @return the waivers
	 * @throws IOException when the file cannot be read or is not a waiver file; the
	 * message names the file
	 */
	public static Waivers read(Path file) throws IOException {
		if (!Files.isRegularFile(file)) {
			throw new IOException("Cannot read file " + file);
		}
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		boolean yaml = name.endsWith(".yaml") || name.endsWith(".yml");
		try {
			String text = Files.readString(file);
			return yaml ? parseYaml(text) : parse(text);
		}
		catch (IllegalArgumentException ex) {
			throw new IOException("Cannot use " + file + ": " + ex.getMessage(), ex);
		}
	}

	/**
	 * Reads waiver text.
	 * @param text the JSON text
	 * @return the waivers
	 * @throws IllegalArgumentException when the text is not a waiver file
	 */
	public static Waivers parse(String text) {
		return parse(MAPPER, "JSON", text);
	}

	/**
	 * Reads waiver text written as YAML, with the same content as the JSON form.
	 * @param text the YAML text
	 * @return the waivers
	 * @throws IllegalArgumentException when the text is not a waiver file
	 */
	public static Waivers parseYaml(String text) {
		return parse(YAML, "YAML", text);
	}

	private static Waivers parse(ObjectMapper mapper, String format, String text) {
		JsonNode doc;
		try {
			doc = mapper.readTree(text);
		}
		catch (JacksonException ex) {
			throw new IllegalArgumentException("it is not " + format + ": " + ex.getOriginalMessage(), ex);
		}
		if (doc == null || !doc.isObject()) {
			throw new IllegalArgumentException("it is not an object (a JSON object or a YAML mapping)");
		}
		for (String key : doc.propertyNames()) {
			if (!TOP.contains(key)) {
				throw new IllegalArgumentException("unknown key \"" + key + "\"; known: ship, skip, waive");
			}
		}
		return new Waivers(entries(doc, "waive", WAIVE_KEYS), entries(doc, "skip", SKIP_KEYS));
	}

	private static List<Entry> entries(JsonNode doc, String list, Set<String> keys) {
		List<Entry> entries = new ArrayList<>();
		if (!doc.has(list)) {
			return entries;
		}
		if (!doc.get(list).isArray()) {
			throw new IllegalArgumentException("\"" + list + "\" is not a list");
		}
		int index = 0;
		for (JsonNode node : doc.get(list)) {
			String where = list + " " + index;
			if (!node.isObject()) {
				throw new IllegalArgumentException(where + " is not an object");
			}
			for (String key : node.propertyNames()) {
				if (!keys.contains(key)) {
					throw new IllegalArgumentException(where + ": unknown key \"" + key + "\"");
				}
			}
			String date = text(node, "date", where);
			try {
				LocalDate.parse(date);
			}
			catch (DateTimeParseException ex) {
				throw new IllegalArgumentException(where + ": date " + date + " is not YYYY-MM-DD", ex);
			}
			String path = node.has("path") ? text(node, "path", where) : null;
			String code = text(node, "code", where);
			if (NOT_JSON.contains(code)) {
				throw new IllegalArgumentException(
						where + ": " + code + " cannot be waived or skipped; a file that is not JSON was not checked");
			}
			String check = text(node, "check", where);
			if (NOT_RUN.contains(check + " " + code)) {
				throw new IllegalArgumentException(where + ": " + check + " " + code
						+ " cannot be waived or skipped; the check did not run on that input, so fix the file");
			}
			entries.add(new Entry(text(node, "check", where), text(node, "code", where), path,
					(path != null) ? glob(path) : null,
					new Waiver(text(node, "who", where), date, text(node, "reason", where))));
			index++;
		}
		return entries;
	}

	private static String text(JsonNode node, String key, String where) {
		JsonNode value = node.get(key);
		if (value != null && value.isIntegralNumber()) {
			// A geometry code or a numeric object id, written without quotes (YAML
			// reads `code: 302` as a number).
			return value.asString();
		}
		if (value == null || !value.isString() || value.asString().isBlank()) {
			throw new IllegalArgumentException(where + ": \"" + key + "\" is required");
		}
		return value.asString().strip();
	}

	private static Pattern glob(String glob) {
		StringBuilder regex = new StringBuilder();
		for (char c : glob.toCharArray()) {
			if (c == '*') {
				regex.append(".*");
			}
			else if (c == '?') {
				regex.append('.');
			}
			else {
				regex.append(Pattern.quote(String.valueOf(c)));
			}
		}
		return Pattern.compile(regex.toString());
	}

	/**
	 * Whether there is nothing to apply.
	 * @return true when there are no entries
	 */
	public boolean isEmpty() {
		return this.waive.isEmpty() && this.skip.isEmpty();
	}

	/**
	 * The validator names the entries name, so a command can refuse one it does not know.
	 * @return the names, in file order
	 */
	public Set<String> checks() {
		Set<String> checks = new LinkedHashSet<>();
		this.waive.forEach((entry) -> checks.add(entry.check()));
		this.skip.forEach((entry) -> checks.add(entry.check()));
		return checks;
	}

	/**
	 * A fresh use of these waivers for one sequence run, which remembers the entries that
	 * accepted a finding and the validators that ran.
	 * @return the run
	 */
	Run start() {
		return new Run();
	}

	/**
	 * One sequence run: applies the waivers to each result and reports unused ones.
	 */
	final class Run {

		private final Set<Entry> used = new LinkedHashSet<>();

		private final Set<String> ran = new LinkedHashSet<>();

		private Run() {
		}

		/**
		 * The result with skipped rules dropped and listed as not checked, and accepted
		 * findings marked waived. A check that did not run is returned as it is.
		 * @param result one check's result
		 * @return the result after the waivers
		 */
		CheckResult apply(CheckResult result) {
			if (!result.ran() || isEmpty()) {
				return result;
			}
			String check = CheckReportLlm.base(result.getName());
			this.ran.add(check);
			Map<String, Entry> skipped = new LinkedHashMap<>();
			for (Entry entry : Waivers.this.skip) {
				if (entry.check().equals(check)) {
					skipped.putIfAbsent(entry.code(), entry);
				}
			}
			List<Finding> findings = new ArrayList<>();
			for (Finding finding : result.getFindings()) {
				if (!skipped.containsKey(finding.getCode())) {
					findings.add(waive(check, finding));
				}
			}
			List<String> notChecked = new ArrayList<>(result.notChecked());
			skipped.forEach((code, entry) -> notChecked.add(code + ": skipped, " + entry.waiver().text()));
			return CheckResult.of(result.getName(), findings, notChecked);
		}

		private Finding waive(String check, Finding finding) {
			Entry first = null;
			for (Entry entry : Waivers.this.waive) {
				if (entry.matches(check, finding)) {
					// Every matching entry counts as used, so an overlapping one is not
					// reported unused; the first gives the reason.
					this.used.add(entry);
					first = (first != null) ? first : entry;
				}
			}
			return (first != null && !finding.isWaived()) ? finding.waived(first.waiver()) : finding;
		}

		/**
		 * One warning per waive entry whose validator ran and that accepted no finding in
		 * this run.
		 * @return the {@value Waivers#CHECK} result, or null when there is none to report
		 */
		CheckResult unused() {
			List<Finding> findings = new ArrayList<>();
			for (Entry entry : Waivers.this.waive) {
				if (this.ran.contains(entry.check()) && !this.used.contains(entry)) {
					findings.add(Finding.warning(UNUSED, "",
							"no finding matched waive " + entry.check() + " " + entry.code()
									+ ((entry.path() != null) ? " " + entry.path() : "") + ": "
									+ entry.waiver().text()));
				}
			}
			return findings.isEmpty() ? null : CheckResult.of(CHECK, findings, List.of());
		}

	}

	private record Entry(String check, String code, String path, Pattern pattern, Waiver waiver) {

		boolean matches(String name, Finding finding) {
			return this.check.equals(name) && this.code.equals(finding.getCode())
					&& (this.pattern == null || this.pattern.matcher(finding.getPath()).matches());
		}

	}

}
