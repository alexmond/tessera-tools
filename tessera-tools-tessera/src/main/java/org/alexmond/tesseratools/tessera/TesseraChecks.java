package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.Check;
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
	 * Listed as not checked: the format rules that need geometry, not ported yet.
	 */
	static final String NOT_YET = "rests-on-support, within-support: not ported yet";

	/**
	 * Listed as not checked: the optional profile rules.
	 */
	static final String PROFILE = "profile tessera-quality: " + String.join(", ", ModelRules.PROFILE);

	private TesseraChecks() {
	}

	/**
	 * The check of a main CityJSON file, with its GeoJSON file when given.
	 * @param validator the validator
	 * @param geo the GeoJSON document, or null
	 * @return a check named {@code tessera}; its text is the CityJSON file
	 */
	public static Check file(TesseraValidator validator, JsonNode geo) {
		return new Main(validator, geo);
	}

	/**
	 * The check of a publication copy against its main CityJSON file. Like {@link #file},
	 * its text is the main file, so both run in one sequence.
	 * @param validator the validator
	 * @param copy the publication copy
	 * @return a check named {@code tessera-copy}
	 */
	public static Check copy(TesseraValidator validator, JsonNode copy) {
		return new Copy(validator, copy);
	}

	static List<Finding> findings(FormatReport report) {
		List<Finding> out = new ArrayList<>();
		add(out, "schema-geojson", report.geojson());
		add(out, "schema-cityjson", report.cityjson());
		add(out, "copy", report.copy());
		add(out, "twin", report.twins());
		report.stamp().forEach((message) -> out.add(Finding.error("stamp", "", message)));
		report.cjval().forEach((message) -> out.add(Finding.error("cjval", "", message)));
		for (String message : report.tree()) {
			int colon = message.indexOf(": ");
			out.add((colon > 0) ? Finding.error("tree", message.substring(0, colon), message.substring(colon + 2))
					: Finding.error("tree", "", message));
		}
		report.rules().forEach((found) -> out.add(Finding.error(found.rule(), found.id(), found.message())));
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

	private record Main(TesseraValidator validator, JsonNode geo) implements Check {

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
			notChecked.add(NOT_YET);
			notChecked.add(PROFILE);
			return run(name(), text, (city) -> this.validator.validate(city, this.geo), notChecked);
		}

	}

	private record Copy(TesseraValidator validator, JsonNode copy) implements Check {

		@Override
		public String name() {
			return "tessera-copy";
		}

		@Override
		public CheckResult check(String text) {
			return run(name(), text, (main) -> this.validator.validateCopy(this.copy, main), List.of());
		}

	}

}
