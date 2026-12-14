package org.alexmond.tesseratools.cjseq;

import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Geometry templates stay on the CityJSONSeq header. Their boundaries index
 * {@code vertices-templates}, so only material and texture indexes are compacted.
 */
final class Templates {

	private static final Set<String> KNOWN = Set.of(Names.TYPE, Names.VERSION, Names.TRANSFORM, Names.METADATA,
			Names.EXTENSIONS, Names.GEOMETRY_TEMPLATES, Names.APPEARANCE, Names.CITY_OBJECTS, Names.VERTICES);

	private Templates() {
	}

	static void copy(ObjectNode city, ObjectNode header) {
		JsonNode templates = city.get(Names.GEOMETRY_TEMPLATES);
		if (templates == null || !templates.isObject()) {
			return;
		}
		ObjectNode copy = (ObjectNode) templates.deepCopy();
		header.set(Names.GEOMETRY_TEMPLATES, copy);
		sliceTemplateAppearance(city, header, copy);
	}

	static void copyUnknown(ObjectNode city, ObjectNode header) {
		city.properties().forEach((entry) -> {
			if (!KNOWN.contains(entry.getKey())) {
				header.set(entry.getKey(), entry.getValue().deepCopy());
			}
		});
	}

	private static void sliceTemplateAppearance(ObjectNode city, ObjectNode header, ObjectNode templates) {
		JsonNode appearance = city.get(Names.APPEARANCE);
		if (appearance == null || !appearance.isObject()) {
			return;
		}
		JsonNode list = templates.get(Names.TEMPLATES);
		if (list == null || !list.isArray()) {
			return;
		}
		AppearanceMaps maps = new AppearanceMaps();
		for (JsonNode template : list) {
			if (template.isObject()) {
				maps.remapTemplate((ObjectNode) template);
			}
		}
		ObjectNode sliced = maps.slice(appearance);
		if (sliced != null) {
			header.set(Names.APPEARANCE, sliced);
		}
	}

}
