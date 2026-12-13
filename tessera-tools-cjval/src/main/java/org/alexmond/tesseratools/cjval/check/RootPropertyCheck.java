package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Root members that are neither CityJSON's own nor an extension ({@code +}) name.
 */
public final class RootPropertyCheck {

	private static final Set<String> KNOWN = Set.of("type", "version", "extensions", "transform", "metadata",
			"CityObjects", "vertices", "appearance", "geometry-templates");

	private RootPropertyCheck() {
	}

	public static List<String> check(JsonNode city, boolean feature) {
		List<String> warnings = new ArrayList<>();
		if (feature || !city.isObject()) {
			return warnings;
		}
		ObjectNode root = (ObjectNode) city;
		root.propertyNames().forEach((name) -> {
			if (!Jsons.isPlus(name) && !KNOWN.contains(name)) {
				warnings
					.add("Root property '" + name + "' is not in CityJSON schema, might be ignored by some parsers");
			}
		});
		return warnings;
	}

}
