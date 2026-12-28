package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * The format 0.3.0 check as {@link Check}s for a check sequence. Each finding's code
 * names the rule; its path is the object id.
 * <ul>
 * <li>{@code schema-geojson} (F1), {@code schema-cityjson} (F2)</li>
 * <li>{@code copy} (F3), {@code twin} (F5), {@code stamp} (F6), {@code cjval} (F7)</li>
 * </ul>
 */
public final class TesseraChecks {

	/**
	 * Listed as not checked while the format files carry no kinds table.
	 */
	static final String NO_TREE = "tree: the parent and type rule (F4: K2, K7); the format files carry no kinds table";

	/**
	 * Listed as not checked on a format 0.3.0 file: the optional profile rules.
	 */
	static final String PROFILE = profile(ModelRules.PROFILE);

	/**
	 * The rules whose findings leave the file valid.
	 */
	private static final Set<String> WARNINGS = Set.of(ModelRules.PART_CERTAINTY, ModelRules.ROOF_NOT_KNOWN);

	private static final Map<String, String> NAMES = Map.of("schema-cityjson",
			"the CityJSON file against the format's JSON Schema", "schema-geojson",
			"the GeoJSON file against the format's JSON Schema", "copy",
			"a publication copy says what its main file says", "twin", "a plan twin agrees with the feature it names",
			"tree", "the parent and type rule", "stamp", "the format stamp", "cjval",
			"cjval on the + copy with the format's extensions", "cjval-warning",
			"cjval's warnings on the + copy with the format's extensions", "json_syntax", "the file is JSON");

	private TesseraChecks() {
	}

	private static String profile(List<String> rules) {
		return "profile tessera-quality: " + String.join(", ", rules);
	}

	/**
	 * Plain names for this check's own codes, for the {@code tessera} and
	 * {@code tessera-copy} validators, with the format rules' names and fix lines from
	 * the copy of {@code rules.json} in this jar.
	 * @return the labels
	 */
	public static CheckReportLlm.Labels labels() {
		return labels(RulesText.bundled());
	}

	/**
	 * Plain names for this check's own codes, with the format rules' names and fix lines
	 * from the given rules text.
	 * @param rules the rules text; {@link RulesText#NONE} prints each rule under its id
	 * alone
	 * @return the labels
	 */
	public static CheckReportLlm.Labels labels(RulesText rules) {
		return CheckReportLlm.Labels.of("tessera", NAMES)
			.or(CheckReportLlm.Labels.of("tessera-copy", NAMES))
			.or(rules.labels());
	}

	/**
	 * The check of a main CityJSON file, with its GeoJSON file when given.
	 * @param validator the validator
	 * @param geo the GeoJSON document, or null
	 * @return a check named {@code tessera}; its text is the CityJSON file
	 */
	public static Check file(TesseraValidator validator, JsonNode geo) {
		return file(validator, geo, false);
	}

	/**
	 * As {@link #file(TesseraValidator, JsonNode)}, and with {@code quality} the rules
	 * {@code excavated-coverage} and {@code part-certainty} (a warning) of the optional
	 * profile {@code tessera-quality}. The profile's other rules stay listed as not
	 * checked.
	 * @param validator the validator
	 * @param geo the GeoJSON document, or null
	 * @param quality whether to run the profile rules
	 * @return a check named {@code tessera}; its text is the CityJSON file
	 */
	public static Check file(TesseraValidator validator, JsonNode geo, boolean quality) {
		return new Main(validator, geo, quality);
	}

	/**
	 * The check of a publication copy against its main CityJSON file. Like {@link #file},
	 * its text is the main file, so both run in one sequence.
	 * @param validator the validator
	 * @param copy the publication copy
	 * @return a check named {@code tessera-copy}
	 */
	public static Check copy(TesseraValidator validator, JsonNode copy) {
		return copy(validator, copy, false);
	}

	/**
	 * As {@link #copy(TesseraValidator, JsonNode)}, and with {@code quality} the rules
	 * {@code excavated-coverage} and {@code part-certainty} (a warning) of the optional
	 * profile {@code tessera-quality}.
	 * @param validator the validator
	 * @param copy the publication copy
	 * @param quality whether to run the profile rules
	 * @return a check named {@code tessera-copy}
	 */
	public static Check copy(TesseraValidator validator, JsonNode copy, boolean quality) {
		return new Copy(validator, copy, quality);
	}

	static List<Finding> findings(FormatReport report) {
		List<Finding> out = new ArrayList<>();
		add(out, "schema-geojson", report.geojson());
		add(out, "schema-cityjson", report.cityjson());
		add(out, "copy", report.copy());
		add(out, "twin", report.twins());
		report.stamp().forEach((message) -> out.add(Finding.error("stamp", "", message)));
		report.cjval().forEach((message) -> out.add(Finding.error("cjval", "", message)));
		report.cjvalWarnings().forEach((message) -> out.add(Finding.warning("cjval-warning", "", message)));
		for (String message : report.tree()) {
			int colon = message.indexOf(": ");
			out.add((colon > 0) ? Finding.error("tree", message.substring(0, colon), message.substring(colon + 2))
					: Finding.error("tree", "", message));
		}
		report.rules()
			.forEach((found) -> out
				.add(WARNINGS.contains(found.rule()) ? Finding.warning(found.rule(), found.id(), found.message())
						: Finding.error(found.rule(), found.id(), found.message())));
		return out;
	}

	private static void add(List<Finding> out, String code, Map<String, List<String>> found) {
		found.forEach((id, messages) -> messages.forEach((message) -> out.add(Finding.error(code, id, message))));
	}

	private static CheckResult run(String name, String text, Function<JsonNode, FormatReport> rule,
			List<String> notChecked) {
		JsonNode doc;
		try {
			doc = Jsons.mapper().readTree(text);
		}
		catch (JacksonException ex) {
			return CheckResult.of(name, List.of(Finding.error("json_syntax", "", ex.getOriginalMessage())), List.of());
		}
		return CheckResult.of(name, findings(rule.apply(doc)), notChecked);
	}

	private record Main(TesseraValidator validator, JsonNode geo, boolean quality) implements Check {

		@Override
		public String name() {
			return "tessera";
		}

		@Override
		public CheckResult check(String text) {
			List<String> notChecked = new ArrayList<>();
			if (!this.validator.checksTree()) {
				notChecked.add(NO_TREE);
			}
			notChecked.add(profile(this.validator.profileNotRun(this.quality)));
			return run(name(), text, (city) -> this.validator.validate(city, this.geo, this.quality), notChecked);
		}

	}

	private record Copy(TesseraValidator validator, JsonNode copy, boolean quality) implements Check {

		@Override
		public String name() {
			return "tessera-copy";
		}

		@Override
		public CheckResult check(String text) {
			return run(name(), text, (main) -> this.validator.validateCopy(this.copy, main, this.quality), List.of());
		}

	}

}
