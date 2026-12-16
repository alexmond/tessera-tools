package org.alexmond.tesseratools.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A sequence result as plain lines that a model or a person reads as they are: no JSON,
 * no nesting, no code that needs a lookup. It renders the same findings as
 * {@link CheckReportJson}; it never judges again. No Spring.
 *
 * <p>
 * The layout:
 * <ol>
 * <li>A verdict line: {@code FILE: VALID|INVALID, N errors, M warnings}.</li>
 * <li>A counts line, one entry per validator and code.</li>
 * <li>{@code not run:} and {@code not checked:} lines, when there are any.</li>
 * <li>One section per validator and code: errors first, then warnings, then findings the
 * owner waived. A section is a header line, the code's fix line when the labels give one
 * (a waived section gives each waiver's reason instead), then one line per finding.
 * Findings with the same message are one line that lists their objects. The line limit
 * cuts finding lines only.</li>
 * </ol>
 *
 * <p>
 * Order: validators in the order the sequence ran them; codes within a validator in
 * natural order (numbers by value, then words alphabetically); findings within a code by
 * object id, the order found kept for the same id. Two runs on the same files print the
 * same lines.
 *
 * <p>
 * Numbers with a long float tail (ten or more decimals) are shown to three decimals,
 * unless the rounded value, sign aside, would equal another number in the same message:
 * then the full value is kept, because the finding may exist only in that tail.
 */
public final class CheckReportLlm {

	/** Object ids shown per grouped line, by default. */
	public static final int DEFAULT_IDS = 10;

	/** Lines printed per file, by default. Header lines are never cut. */
	public static final int DEFAULT_LINES = 200;

	/** Characters kept of one message. */
	static final int MESSAGE_CHARS = 400;

	private static final Pattern LONG_FLOAT = Pattern.compile("(?<![\\w.])-?\\d+\\.\\d{10,}(?![\\w.])");

	private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])-?\\d+(?:\\.\\d+)?(?![\\w.])");

	private static final Pattern LINE_BREAKS = Pattern.compile("\\s*[\\r\\n]+\\s*");

	private CheckReportLlm() {
	}

	/**
	 * The lines for one file.
	 * @param file the file name
	 * @param result the sequence result
	 * @param labels plain names for codes
	 * @param limits the size limits
	 * @return the lines, in order
	 */
	public static List<String> lines(String file, SequenceResult result, Labels labels, Limits limits) {
		if (result == null) {
			throw new IllegalArgumentException("A result is required");
		}
		List<Section> sections = sections(result, labels, limits);
		List<String> head = head(file, result, sections);
		int room = limits.lines() - head.size();
		for (Section section : sections) {
			room -= 1 + section.notes.size();
		}
		int cut = 0;
		List<String> out = new ArrayList<>(head);
		for (Section section : sections) {
			int shown = Math.max(0, Math.min(room, section.items.size()));
			room -= shown;
			cut += section.items.size() - shown;
			out.add(section.header + ((shown < section.items.size()) ? " [lines cut]" : ""));
			section.notes.forEach((note) -> out.add("  " + note));
			out.addAll(section.items.subList(0, shown));
		}
		if (cut > 0) {
			out.add("cut: " + cut + " finding lines over the limit of " + limits.lines()
					+ " lines; every rule's header and fix line are kept; --report lists every finding");
		}
		return List.copyOf(out);
	}

	/**
	 * The validator name without its file: {@code geojson model.geojson} is
	 * {@code geojson}.
	 * @param name the validator name
	 * @return the first word
	 */
	public static String base(String name) {
		int space = name.indexOf(' ');
		return (space < 0) ? name : name.substring(0, space);
	}

	/**
	 * A message on one line, long float tails trimmed, cut at {@value #MESSAGE_CHARS}
	 * characters with the cut stated.
	 * @param message the message
	 * @return the display text
	 */
	static String display(String message) {
		String flat = LINE_BREAKS.matcher(message.strip()).replaceAll(" / ");
		String trimmed = trimFloats(flat);
		if (trimmed.length() <= MESSAGE_CHARS) {
			return trimmed;
		}
		return trimmed.substring(0, MESSAGE_CHARS) + " ... (+" + (trimmed.length() - MESSAGE_CHARS)
				+ " characters; --report has the whole message)";
	}

	private static String trimFloats(String text) {
		Matcher matcher = LONG_FLOAT.matcher(text);
		if (!matcher.find()) {
			return text;
		}
		Set<BigDecimal> others = new LinkedHashSet<>();
		Matcher numbers = NUMBER.matcher(text);
		while (numbers.find()) {
			if (!LONG_FLOAT.matcher(numbers.group()).matches()) {
				others.add(new BigDecimal(numbers.group()).abs().stripTrailingZeros());
			}
		}
		matcher.reset();
		StringBuilder out = new StringBuilder();
		while (matcher.find()) {
			BigDecimal value = new BigDecimal(matcher.group());
			BigDecimal rounded = value.setScale(3, RoundingMode.HALF_UP);
			boolean collides = others.contains(rounded.abs().stripTrailingZeros()) && value.compareTo(rounded) != 0;
			matcher.appendReplacement(out,
					Matcher.quoteReplacement(collides ? matcher.group() : rounded.toPlainString()));
		}
		matcher.appendTail(out);
		return out.toString();
	}

	private static List<String> head(String file, SequenceResult result, List<Section> sections) {
		int errors = 0;
		int warnings = 0;
		int waived = 0;
		List<String> counts = new ArrayList<>();
		for (Section section : sections) {
			switch (section.kind) {
				case WARNING -> warnings += section.count;
				case WAIVED -> waived += section.count;
				default -> errors += section.count;
			}
			String tag = switch (section.kind) {
				case WARNING -> " (warning)";
				case WAIVED -> " (waived)";
				default -> "";
			};
			counts.add(section.check + " " + section.code + tag + " " + section.count);
		}
		List<String> head = new ArrayList<>();
		String name = (file == null || file.isEmpty()) ? "file" : file;
		head.add(name + ": " + (result.isValid() ? "VALID" : "INVALID") + ", " + plural(errors, "error") + ", "
				+ plural(warnings, "warning") + ((waived > 0) ? ", " + waived + " waived" : ""));
		if (!counts.isEmpty()) {
			head.add("counts: " + String.join(", ", counts));
		}
		List<String> notRun = new ArrayList<>();
		List<String> notChecked = new ArrayList<>();
		for (CheckResult check : result.getResults()) {
			if (!check.ran()) {
				notRun.add(check.getName());
			}
			else if (!check.notChecked().isEmpty()) {
				notChecked.add(check.getName() + " (" + String.join(", ", check.notChecked()) + ")");
			}
		}
		if (!notRun.isEmpty()) {
			head.add("not run, because an earlier check failed: " + String.join(", ", notRun));
		}
		if (!notChecked.isEmpty()) {
			head.add("not checked: " + String.join("; ", notChecked));
		}
		return head;
	}

	private static List<Section> sections(SequenceResult result, Labels labels, Limits limits) {
		Map<Kind, List<Section>> byKind = new LinkedHashMap<>();
		for (Kind kind : Kind.values()) {
			byKind.put(kind, new ArrayList<>());
		}
		for (CheckResult check : result.getResults()) {
			Map<Kind, Map<String, List<Finding>>> codes = new LinkedHashMap<>();
			for (Finding finding : check.getFindings()) {
				Kind kind = finding.isWaived() ? Kind.WAIVED : finding.isWarning() ? Kind.WARNING : Kind.ERROR;
				codes.computeIfAbsent(kind, (k) -> new LinkedHashMap<>())
					.computeIfAbsent(finding.getCode(), (k) -> new ArrayList<>())
					.add(finding);
			}
			String base = base(check.getName());
			codes.forEach((kind, found) -> {
				for (String code : sorted(found.keySet())) {
					byKind.get(kind)
						.add(new Section(check.getName(), code, label(labels, base, code), fix(labels, base, code),
								kind, found.get(code), limits));
				}
			});
		}
		List<Section> all = new ArrayList<>();
		byKind.values().forEach(all::addAll);
		return all;
	}

	private static String label(Labels labels, String check, String code) {
		String label = (labels != null) ? labels.label(check, code) : null;
		return (label == null || label.isBlank() || label.equals(code)) ? null : label;
	}

	private static String fix(Labels labels, String check, String code) {
		String fix = (labels != null) ? labels.fix(check, code) : null;
		// One line, never cut: the fix comes from the labels, not from a finding, so
		// --report does not carry it.
		return (fix == null || fix.isBlank()) ? null : LINE_BREAKS.matcher(fix.strip()).replaceAll(" / ");
	}

	private static List<String> sorted(Set<String> codes) {
		List<String> list = new ArrayList<>(codes);
		list.sort(Comparator.comparing((String code) -> !code.matches("\\d+"))
			.thenComparing((String code) -> code.matches("\\d+") ? Long.parseLong(code) : 0L)
			.thenComparing(Comparator.naturalOrder()));
		return list;
	}

	private static String plural(int count, String word) {
		return count + " " + word + ((count == 1) ? "" : "s");
	}

	/**
	 * Labels for codes: a plain name shown beside the code, and a line under its header
	 * that says how to fix a finding.
	 */
	@FunctionalInterface
	public interface Labels {

		/** No labels: every code prints bare. */
		Labels NONE = (check, code) -> null;

		/**
		 * The plain name of a code.
		 * @param check the validator name, without its file (for example
		 * {@code geometry})
		 * @param code the finding code
		 * @return the name, or null when there is none
		 */
		String label(String check, String code);

		/**
		 * The line printed under a code's header, which says how to fix a finding: for
		 * example {@code fix: ...} or {@code no fix: ...}.
		 * @param check the validator name, without its file
		 * @param code the finding code
		 * @return the line, or null when there is none
		 */
		default String fix(String check, String code) {
			return null;
		}

		/**
		 * These labels, then the other's for a code these do not name. Names and fix
		 * lines are asked for separately.
		 * @param other the labels to ask next
		 * @return the combined labels
		 */
		default Labels or(Labels other) {
			Labels first = this;
			return new Labels() {

				@Override
				public String label(String check, String code) {
					String label = first.label(check, code);
					return (label != null) ? label : other.label(check, code);
				}

				@Override
				public String fix(String check, String code) {
					String fix = first.fix(check, code);
					return (fix != null) ? fix : other.fix(check, code);
				}

			};
		}

		/**
		 * Labels from a table, for one validator name.
		 * @param check the validator name
		 * @param names code to name
		 * @return the labels
		 */
		static Labels of(String check, Map<String, String> names) {
			return of(check, names, Map.of());
		}

		/**
		 * Labels and fix lines from tables, for one validator name.
		 * @param check the validator name
		 * @param names code to name
		 * @param fixes code to the line printed under its header
		 * @return the labels
		 */
		static Labels of(String check, Map<String, String> names, Map<String, String> fixes) {
			Map<String, String> nameCopy = Map.copyOf(names);
			Map<String, String> fixCopy = Map.copyOf(fixes);
			return new Labels() {

				@Override
				public String label(String name, String code) {
					return check.equals(name) ? nameCopy.get(code) : null;
				}

				@Override
				public String fix(String name, String code) {
					return check.equals(name) ? fixCopy.get(code) : null;
				}

			};
		}

	}

	/**
	 * The size limits.
	 *
	 * @param ids object ids shown on one grouped line; the rest are counted
	 * @param lines lines for one file; finding lines past it are cut, header lines are
	 * kept
	 */
	public record Limits(int ids, int lines) {

		/** The default limits. */
		public static final Limits DEFAULT = new Limits(DEFAULT_IDS, DEFAULT_LINES);

		public Limits {
			if (ids < 1 || lines < 1) {
				throw new IllegalArgumentException("Limits must be at least 1");
			}
		}

	}

	private enum Kind {

		ERROR, WARNING, WAIVED

	}

	private static final class Section {

		private final String check;

		private final String code;

		private final Kind kind;

		private final int count;

		private final String header;

		private final List<String> notes = new ArrayList<>();

		private final List<String> items = new ArrayList<>();

		Section(String check, String code, String label, String fix, Kind kind, List<Finding> findings, Limits limits) {
			this.check = check;
			this.code = code;
			this.kind = kind;
			this.count = findings.size();
			if (kind == Kind.WAIVED) {
				Set<String> reasons = new LinkedHashSet<>();
				findings.forEach((finding) -> reasons.add("waived: " + display(finding.getWaiver().text())));
				this.notes.addAll(reasons);
			}
			else if (fix != null) {
				this.notes.add(fix);
			}
			List<Finding> byPath = new ArrayList<>(findings);
			byPath.sort(Comparator.comparing(Finding::getPath));
			Map<String, List<String>> groups = new LinkedHashMap<>();
			for (Finding finding : byPath) {
				groups.computeIfAbsent(finding.getMessage(), (k) -> new ArrayList<>()).add(finding.getPath());
			}
			for (Map.Entry<String, List<String>> group : groups.entrySet()) {
				this.items.add("  " + item(display(group.getKey()), group.getValue(), limits));
			}
			this.header = kind.name().toLowerCase(Locale.ROOT) + " " + check + " " + code
					+ ((label != null) ? " (" + label + ")" : "") + ": " + this.count;
		}

		private static String item(String message, List<String> paths, Limits limits) {
			List<String> named = new ArrayList<>();
			for (String path : paths) {
				if (!path.isEmpty() && !named.contains(path)) {
					named.add(path);
				}
			}
			if (paths.size() == 1) {
				return named.isEmpty() ? message : named.get(0) + ": " + message;
			}
			if (named.isEmpty()) {
				return message + " (" + paths.size() + " times)";
			}
			if (named.size() == 1) {
				return named.get(0) + ": " + message + " (" + paths.size() + " times)";
			}
			int shown = Math.min(limits.ids(), named.size());
			String more = (named.size() > shown) ? ", ... +" + (named.size() - shown) + " more" : "";
			int unnamed = paths.size() - countNamed(paths);
			String files = (unnamed > 0) ? " and " + unnamed + " for the whole file" : "";
			String times = (paths.size() > named.size() + unnamed) ? " (" + paths.size() + " findings)" : "";
			return message + ": " + named.size() + " objects" + files + times + ": "
					+ String.join(", ", named.subList(0, shown)) + more;
		}

		private static int countNamed(List<String> paths) {
			int named = 0;
			for (String path : paths) {
				if (!path.isEmpty()) {
					named++;
				}
			}
			return named;
		}

	}

}
