package org.alexmond.tesseratools.tessera;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a format check found. Each map is object id to messages; empty when clean.
 *
 * @param geojson F1: the GeoJSON schema
 * @param cityjson F2: the CityJSON schema
 * @param twins F5: plan twins, checked as their source
 * @param stamp F6: the format stamp
 * @param copy F3: a publication copy against its main file
 * @param cjval F7: cjval's errors on the {@code +} copy, or on the publication copy
 * @param tree F4: the tree rule (K2, K7), one message per break, each starting with the
 * object id
 * @param rules the published format rules ({@link ModelRules}), each finding with its
 * rule id
 * @param cjvalWarnings cjval's warnings on the same file as {@code cjval}; they do not
 * fail the check
 */
public record FormatReport(Map<String, List<String>> geojson, Map<String, List<String>> cityjson,
		Map<String, List<String>> twins, List<String> stamp, Map<String, List<String>> copy, List<String> cjval,
		List<String> tree, List<RuleFinding> rules, List<String> cjvalWarnings) {

	public FormatReport {
		geojson = copyOf(geojson);
		cityjson = copyOf(cityjson);
		twins = copyOf(twins);
		stamp = List.copyOf(stamp);
		copy = copyOf(copy);
		cjval = List.copyOf(cjval);
		tree = List.copyOf(tree);
		rules = List.copyOf(rules);
		cjvalWarnings = List.copyOf(cjvalWarnings);
	}

	/**
	 * A report without cjval warnings.
	 * @param geojson F1
	 * @param cityjson F2
	 * @param twins F5
	 * @param stamp F6
	 * @param copy F3
	 * @param cjval F7
	 * @param tree F4
	 * @param rules the published format rules
	 */
	public FormatReport(Map<String, List<String>> geojson, Map<String, List<String>> cityjson,
			Map<String, List<String>> twins, List<String> stamp, Map<String, List<String>> copy, List<String> cjval,
			List<String> tree, List<RuleFinding> rules) {
		this(geojson, cityjson, twins, stamp, copy, cjval, tree, rules, List.of());
	}

	/**
	 * A report without findings of the published format rules.
	 * @param geojson F1
	 * @param cityjson F2
	 * @param twins F5
	 * @param stamp F6
	 * @param copy F3
	 * @param cjval F7
	 * @param tree F4
	 */
	public FormatReport(Map<String, List<String>> geojson, Map<String, List<String>> cityjson,
			Map<String, List<String>> twins, List<String> stamp, Map<String, List<String>> copy, List<String> cjval,
			List<String> tree) {
		this(geojson, cityjson, twins, stamp, copy, cjval, tree, List.of());
	}

	/**
	 * Whether every rule passed. cjval warnings do not count.
	 * @return true when no error was found
	 */
	public boolean ok() {
		return this.geojson.isEmpty() && this.cityjson.isEmpty() && this.twins.isEmpty() && this.stamp.isEmpty()
				&& this.copy.isEmpty() && this.cjval.isEmpty() && this.tree.isEmpty() && this.rules.isEmpty();
	}

	private static Map<String, List<String>> copyOf(Map<String, List<String>> map) {
		Map<String, List<String>> out = new LinkedHashMap<>();
		map.forEach((key, value) -> out.put(key, List.copyOf(value)));
		return java.util.Collections.unmodifiableMap(out);
	}

}
