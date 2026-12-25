package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.CheckReportLlm;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * The words of the format rules: each rule's short name and how to fix a finding, read
 * from the {@code rules.json} the Tessera core publishes beside {@code format.json}. Only
 * {@code id}, {@code name}, {@code fix} and {@code fix_why} are read. The text is shown
 * in the {@code --format llm} output; the checks, their verdicts and {@code --report}
 * never read it. No Spring.
 */
public final class RulesText {

	/**
	 * The file's name in a release folder.
	 */
	public static final String FILE = "rules.json";

	/**
	 * No text: every rule prints under its id alone.
	 */
	public static final RulesText NONE = new RulesText(List.of());

	static final String BUNDLED = "0.3.0/" + FILE;

	private final Map<String, Rule> rules = new LinkedHashMap<>();

	private RulesText(List<Rule> rules) {
		rules.forEach((rule) -> this.rules.put(rule.id(), rule));
	}

	/**
	 * The copy in this jar, which the Tessera core published for format 0.3.0.
	 * @return the rules text
	 */
	public static RulesText bundled() {
		return parse(TesseraSchema.read(BUNDLED));
	}

	/**
	 * The copy in this jar for one format.
	 * @param release one of {@link TesseraSchema#RELEASES}
	 * @return the rules text
	 */
	public static RulesText bundled(String release) {
		return parse(TesseraSchema.read(release + "/" + FILE));
	}

	/**
	 * The rules text of a file.
	 * @param file the file
	 * @return the rules text
	 * @throws IOException when the file cannot be read or is not a rules file
	 */
	public static RulesText read(Path file) throws IOException {
		if (!Files.isRegularFile(file)) {
			throw new IOException("Cannot read file " + file);
		}
		try {
			return parse(Files.readString(file));
		}
		catch (IllegalArgumentException ex) {
			throw new IOException("Cannot use " + file + ": " + ex.getMessage(), ex);
		}
	}

	/**
	 * The rules text of a city's release folder: its {@value #FILE} when there is one,
	 * else {@link #NONE}. Like the other files of the folder, nothing comes from this
	 * jar.
	 * @param folder the release folder
	 * @return the rules text
	 * @throws IOException when the folder's file is there but cannot be used
	 */
	public static RulesText ofFolder(Path folder) throws IOException {
		Path file = folder.resolve(FILE);
		return Files.exists(file) ? read(file) : NONE;
	}

	/**
	 * The rules text a command uses: the given file, else the release folder's own
	 * ({@link #ofFolder}), else the copy in this jar.
	 * @param file the file given with {@code --rules}, or null
	 * @param folder the release folder given with {@code --schema-dir}, or null
	 * @return the rules text
	 * @throws IOException when the file used is there but cannot be used, or the given
	 * file is missing
	 */
	public static RulesText choose(Path file, Path folder) throws IOException {
		if (file != null) {
			return read(file);
		}
		return (folder != null) ? ofFolder(folder) : bundled();
	}

	/**
	 * Reads rules text.
	 * @param text the {@code rules.json} text
	 * @return the rules text
	 * @throws IllegalArgumentException when the text is not JSON, has no {@code rules}
	 * list, or a rule has no {@code id}
	 */
	public static RulesText parse(String text) {
		JsonNode doc;
		try {
			doc = Jsons.mapper().readTree(text);
		}
		catch (JacksonException ex) {
			throw new IllegalArgumentException("it is not JSON: " + ex.getOriginalMessage(), ex);
		}
		if (!doc.path("rules").isArray()) {
			throw new IllegalArgumentException("it has no \"rules\" list");
		}
		List<Rule> rules = new ArrayList<>();
		int index = 0;
		for (JsonNode rule : doc.path("rules")) {
			if (!rule.path("id").isString() || rule.path("id").asString().isBlank()) {
				throw new IllegalArgumentException("rule " + index + " has no \"id\"");
			}
			rules.add(
					new Rule(rule.path("id").asString(), text(rule, "name"), text(rule, "fix"), text(rule, "fix_why")));
			index++;
		}
		return new RulesText(rules);
	}

	private static String text(JsonNode rule, String key) {
		JsonNode value = rule.path(key);
		return (value.isString() && !value.asString().isBlank()) ? value.asString().strip() : null;
	}

	/**
	 * The rule ids, in the file's order.
	 * @return the ids
	 */
	public List<String> ids() {
		return List.copyOf(this.rules.keySet());
	}

	/**
	 * A rule's short name.
	 * @param id the rule id
	 * @return the name, or null when the file gives none
	 */
	public String name(String id) {
		Rule rule = this.rules.get(id);
		return (rule != null) ? rule.name() : null;
	}

	/**
	 * The line printed under a rule's header: {@code fix: ...}, or {@code no fix: ...}
	 * with the reason when the rule has no fix.
	 * @param id the rule id
	 * @return the line, or null when the file gives neither
	 */
	public String fixLine(String id) {
		Rule rule = this.rules.get(id);
		if (rule == null) {
			return null;
		}
		if (rule.fix() != null) {
			return "fix: " + rule.fix();
		}
		return (rule.fixWhy() != null) ? "no fix: " + rule.fixWhy() : null;
	}

	/**
	 * Names and fix lines of the format rules, for the {@code tessera} and
	 * {@code tessera-copy} validators.
	 * @return the labels
	 */
	public CheckReportLlm.Labels labels() {
		Map<String, String> names = new LinkedHashMap<>();
		Map<String, String> fixes = new LinkedHashMap<>();
		for (String id : this.rules.keySet()) {
			if (name(id) != null) {
				names.put(id, name(id));
			}
			if (fixLine(id) != null) {
				fixes.put(id, fixLine(id));
			}
		}
		return CheckReportLlm.Labels.of("tessera", names, fixes)
			.or(CheckReportLlm.Labels.of("tessera-copy", names, fixes));
	}

	private record Rule(String id, String name, String fix, String fixWhy) {
	}

}
