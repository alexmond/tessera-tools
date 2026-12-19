package org.alexmond.tesseratools.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * The files of one model.
 */
final class Model {

	/**
	 * The city path as the manifest gives it, for the report's {@code file}.
	 */
	String name;

	Path city;

	Path geojson;

	Path schemaDir;

	Path rules;

	Path waivers;

	final List<Path> copies = new ArrayList<>();

	List<String> only;

	static Model of(JsonNode line) {
		if (!line.isObject()) {
			throw new IllegalArgumentException("A manifest line must be a JSON object");
		}
		Model model = new Model();
		String city = line.path("city").asString("");
		if (city.isEmpty()) {
			throw new IllegalArgumentException("A manifest line needs \"city\"");
		}
		model.name = city;
		model.city = Path.of(city);
		model.geojson = path(line.get("geojson"));
		model.schemaDir = path(line.get("schema_dir"));
		model.rules = path(line.get("rules"));
		model.waivers = path(line.get("waivers"));
		for (JsonNode copy : line.path("copies")) {
			model.copies.add(Path.of(copy.asString()));
		}
		if (line.has("only")) {
			model.only = new ArrayList<>();
			for (JsonNode name : line.get("only")) {
				model.only.add(name.asString());
			}
		}
		return model;
	}

	private static Path path(JsonNode node) {
		return (node != null && node.isString()) ? Path.of(node.asString()) : null;
	}

}
