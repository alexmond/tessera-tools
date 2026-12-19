package org.alexmond.tesseratools.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;

import org.alexmond.tesseratools.cjval.DeclaredExtensions;
import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The extensions raw cjval applies to one file. An {@code -e} file is applied only when
 * it stands for an extension the file declares in {@code extensions} (by name, or else by
 * url); the format's own file is applied for a declared extension no {@code -e} file
 * stands for. Two findings go with the cjval result:
 * <ul>
 * <li>{@code extension_not_declared} (warning): an {@code -e} file the file does not
 * declare; it was not applied;</li>
 * <li>{@code extension_not_given} (error): a declared extension with no schema, so its
 * attributes could not be checked.</li>
 * </ul>
 */
final class CjvalExtensions {

	static final String NOT_DECLARED = "extension_not_declared";

	static final String NOT_GIVEN = "extension_not_given";

	private final List<String> applied = new ArrayList<>();

	private final List<Finding> findings = new ArrayList<>();

	/**
	 * Picks the extensions for one file.
	 * @param city the CityJSON document, or null when it is not JSON (every file is then
	 * passed on, and cjval reports the syntax error)
	 * @param given each {@code -e} file and its text, in command order
	 * @param format the format's file for each declared extension it knows
	 */
	CjvalExtensions(JsonNode city, Map<Path, String> given, Map<String, String> format) {
		if (city == null) {
			this.applied.addAll(given.values());
			return;
		}
		DeclaredExtensions declared = DeclaredExtensions.of(city);
		Set<String> covered = new LinkedHashSet<>();
		given.forEach((path, text) -> {
			String name = declared.nameOf(text);
			if (name != null) {
				this.applied.add(text);
				covered.add(name);
			}
			else {
				this.findings.add(Finding.warning(NOT_DECLARED, "",
						"Extension file " + path + " ('" + DeclaredExtensions.ownName(text)
								+ "') is not declared in the file's \"extensions\" (by name or url);"
								+ " it was not applied"));
			}
		});
		format.forEach((name, text) -> {
			if (declared.names().containsKey(name) && covered.add(name)) {
				this.applied.add(text);
			}
		});
		declared.names().forEach((name, url) -> {
			if (!covered.contains(name)) {
				this.findings.add(Finding.error(NOT_GIVEN, "",
						"The file declares extension '" + name + "'" + (url.isEmpty() ? "" : " (" + url + ")")
								+ " but no schema was given for it (-e); its attributes were not checked"));
			}
		});
	}

	/**
	 * The extension texts cjval applies, in order.
	 * @return the texts
	 */
	List<String> applied() {
		return List.copyOf(this.applied);
	}

	/**
	 * The cjval check with this selection's findings added to its result.
	 * @param cjval the raw cjval check
	 * @return the same check, with the findings
	 */
	Check report(Check cjval) {
		if (this.findings.isEmpty()) {
			return cjval;
		}
		List<Finding> extra = List.copyOf(this.findings);
		return new Check() {

			@Override
			public String name() {
				return cjval.name();
			}

			@Override
			public CheckResult check(String text) {
				CheckResult result = cjval.check(text);
				List<Finding> all = new ArrayList<>(extra);
				all.addAll(result.getFindings());
				return CheckResult.of(result.getName(), all, result.notChecked());
			}

		};
	}

}
