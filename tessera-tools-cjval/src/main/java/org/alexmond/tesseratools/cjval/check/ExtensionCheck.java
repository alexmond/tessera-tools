package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.networknt.schema.SchemaException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.ExtensionRefException;
import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.cjval.schema.CityJsonSchemas;
import org.alexmond.tesseratools.cjval.schema.ExtensionRefs;
import org.alexmond.tesseratools.cjval.schema.SchemaMessages;

/**
 * Applies CityJSON Extension schemas to {@code +} names. The library does not download an
 * extension; the caller passes its text.
 */
public final class ExtensionCheck {

	private static final Set<String> FIXED = Set.of("type", "name", "url", "version", "versionCityJSON", "description");

	private ExtensionCheck() {
	}

	/**
	 * Applies each extension and reports the {@code +} names no extension describes.
	 * @param city the CityJSON document
	 * @param versionFile the file's CityJSON version code
	 * @param extensions the extension documents
	 * @return the errors, in cjval's order
	 * @throws ExtensionRefException when an extension's schema points at another file
	 */
	public static List<String> check(JsonNode city, int versionFile, List<JsonNode> extensions) {
		for (JsonNode extension : extensions) {
			ExtensionRefs.check(extension, versionFile);
		}
		List<String> errors = new ArrayList<>();
		for (JsonNode extension : extensions) {
			try {
				oneExtension(city, versionFile, extension, errors);
			}
			catch (SchemaException ex) {
				throw new ExtensionRefException(nameOf(extension), "(unknown)",
						"which could not be loaded (" + ex.getMessage() + ")");
			}
		}
		missingCityObjects(city, extensions, errors);
		missingRootProperties(city, extensions, errors);
		missingAttributes(city, extensions, errors);
		if (versionFile >= 20) {
			missingSemanticSurfaces(city, extensions, errors);
		}
		return errors;
	}

	/**
	 * Applies one extension. Each error it gives ends with {@code [extension:NAME]}, the
	 * extension's {@code name}.
	 */
	private static void oneExtension(JsonNode city, int versionFile, JsonNode extension, List<String> errors) {
		List<String> own = new ArrayList<>();
		applyOne(city, versionFile, extension, own);
		String suffix = " [extension:" + nameOf(extension) + "]";
		for (String error : own) {
			errors.add(error + suffix);
		}
	}

	private static void applyOne(JsonNode city, int versionFile, JsonNode extension, List<String> errors) {
		if (!extension.isObject()) {
			errors.add("Extension is old (v1.0) or invalid.");
			return;
		}
		if (!"CityJSONExtension".equals(Jsons.text(extension, "type"))) {
			errors.add("Extension is old (v1.0) or invalid.");
			return;
		}
		if (extension.get("versionCityJSON") == null) {
			errors.add("Extension is too old and not for v1.1+, or doesn't contain the key 'versionCityJSON'");
			return;
		}
		String expected = label(versionFile);
		String declared = extension.get("versionCityJSON").asText();
		if (!expected.equals(declared)) {
			errors
				.add("Extension 'versionCityJSON' != CityJSON version of file [" + declared + " != " + expected + "]");
		}
		if (versionFile != 11 && versionFile != 20) {
			return;
		}
		apply(city, versionFile, (ObjectNode) extension, "extraCityObjects", errors);
		applyRoot(city, versionFile, (ObjectNode) extension, errors);
		applyAttributes(city, versionFile, (ObjectNode) extension, errors);
		if (versionFile >= 20) {
			applySurfaces(city, versionFile, (ObjectNode) extension, errors);
		}
	}

	private static void apply(JsonNode city, int versionFile, ObjectNode extension, String member,
			List<String> errors) {
		ObjectNode declared = Jsons.object(extension, member);
		if (declared == null) {
			return;
		}
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return;
		}
		declared.properties().forEach((schemaEntry) -> {
			ObjectNode schema = schemaOf(extension, schemaEntry.getValue(), versionFile);
			objects.properties().forEach((objectEntry) -> {
				if (schemaEntry.getKey().equals(Jsons.text(objectEntry.getValue(), "type"))) {
					errors.addAll(SchemaMessages.validate(schema, objectEntry.getValue(), versionFile, null));
				}
			});
		});
	}

	private static void applyRoot(JsonNode city, int versionFile, ObjectNode extension, List<String> errors) {
		ObjectNode declared = Jsons.object(extension, "extraRootProperties");
		if (declared == null || !city.isObject()) {
			return;
		}
		declared.properties().forEach((schemaEntry) -> {
			if (city.get(schemaEntry.getKey()) == null) {
				return;
			}
			ObjectNode schema = schemaOf(extension, schemaEntry.getValue(), versionFile);
			errors.addAll(SchemaMessages.validate(schema, city.get(schemaEntry.getKey()), versionFile, null));
		});
	}

	private static void applyAttributes(JsonNode city, int versionFile, ObjectNode extension, List<String> errors) {
		ObjectNode declared = Jsons.object(extension, "extraAttributes");
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (declared == null || objects == null) {
			return;
		}
		declared.properties().forEach((typeEntry) -> {
			if (!typeEntry.getValue().isObject()) {
				return;
			}
			ObjectNode attributes = (ObjectNode) typeEntry.getValue();
			attributes.properties()
				.forEach((attribute) -> objects.properties()
					.forEach((objectEntry) -> matchAttribute(versionFile, extension, typeEntry.getKey(),
							attribute.getKey(), attribute.getValue(), objectEntry.getKey(), objectEntry.getValue(),
							errors)));
		});
	}

	private static void matchAttribute(int versionFile, ObjectNode extension, String type, String name,
			JsonNode definition, String id, JsonNode object, List<String> errors) {
		if (!type.equals(Jsons.text(object, "type"))) {
			return;
		}
		ObjectNode attributes = Jsons.object(object, "attributes");
		if (attributes == null || attributes.get(name) == null) {
			return;
		}
		ObjectNode schema = schemaOf(extension, definition, versionFile);
		String prefix = "/CityObjects/" + id + "/" + name + " -- ";
		errors.addAll(SchemaMessages.validate(schema, attributes.get(name), versionFile, prefix));
	}

	private static void applySurfaces(JsonNode city, int versionFile, ObjectNode extension, List<String> errors) {
		ObjectNode declared = Jsons.object(extension, "extraSemanticSurfaces");
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (declared == null || objects == null) {
			return;
		}
		declared.properties().forEach((schemaEntry) -> {
			ObjectNode schema = schemaOf(extension, schemaEntry.getValue(), versionFile);
			objects.properties()
				.forEach((objectEntry) -> surfaces(versionFile, schema, schemaEntry.getKey(), objectEntry.getKey(),
						objectEntry.getValue(), errors));
		});
	}

	private static void surfaces(int versionFile, ObjectNode schema, String surfaceType, String id, JsonNode object,
			List<String> errors) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries == null) {
			return;
		}
		for (JsonNode geometry : geometries) {
			ArrayNode surfaces = Jsons.array(Jsons.object(geometry, "semantics"), "surfaces");
			if (surfaces == null) {
				continue;
			}
			for (JsonNode surface : surfaces) {
				if (surfaceType.equals(Jsons.text(surface, "type"))) {
					String prefix = "/CityObjects/" + id + " -- ";
					errors.addAll(SchemaMessages.validate(schema, surface, versionFile, prefix));
				}
			}
		}
	}

	private static ObjectNode schemaOf(ObjectNode extension, JsonNode definition, int versionFile) {
		ObjectNode schema = (definition.isObject()) ? ((ObjectNode) definition).deepCopy()
				: Jsons.mapper().createObjectNode();
		schema.put("$schema", "http://json-schema.org/draft-07/schema#");
		schema.put("$id", CityJsonSchemas.extensionId(versionFile));
		extension.properties().forEach((entry) -> {
			if (!FIXED.contains(entry.getKey())) {
				schema.set(entry.getKey(), entry.getValue());
			}
		});
		return schema;
	}

	private static void missingCityObjects(JsonNode city, List<JsonNode> extensions, List<String> errors) {
		Set<String> declared = names(extensions, "extraCityObjects");
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return;
		}
		objects.properties().forEach((entry) -> {
			String type = Jsons.text(entry.getValue(), "type");
			if (Jsons.isPlus(type) && !declared.contains(type)) {
				errors.add("/CityObjects/" + entry.getKey() + " -- CityObject '" + type + "' doesn't have a schema");
			}
		});
	}

	private static void missingRootProperties(JsonNode city, List<JsonNode> extensions, List<String> errors) {
		if (!city.isObject()) {
			return;
		}
		Set<String> declared = names(extensions, "extraRootProperties");
		city.propertyNames().forEach((name) -> {
			if (Jsons.isPlus(name) && !declared.contains(name)) {
				errors.add("Extra root property '" + name + "' doesn't have a schema");
			}
		});
	}

	private static void missingAttributes(JsonNode city, List<JsonNode> extensions, List<String> errors) {
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return;
		}
		Set<String> found = new LinkedHashSet<>();
		objects.properties().forEach((entry) -> {
			ObjectNode attributes = Jsons.object(entry.getValue(), "attributes");
			if (attributes == null) {
				return;
			}
			String type = Jsons.text(entry.getValue(), "type");
			attributes.propertyNames().forEach((name) -> {
				if (Jsons.isPlus(name)) {
					found.add(type + "/" + name);
				}
			});
		});
		for (String attribute : found) {
			if (!declaredAttribute(extensions, attribute)) {
				errors.add("Attribute '" + attribute + "' doesn't have a schema");
			}
		}
	}

	private static boolean declaredAttribute(List<JsonNode> extensions, String attribute) {
		for (JsonNode extension : extensions) {
			if (!extension.at("/extraAttributes/" + attribute).isMissingNode()) {
				return true;
			}
		}
		return false;
	}

	private static void missingSemanticSurfaces(JsonNode city, List<JsonNode> extensions, List<String> errors) {
		Set<String> declared = names(extensions, "extraSemanticSurfaces");
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return;
		}
		objects.properties().forEach((entry) -> {
			ArrayNode geometries = Jsons.array(entry.getValue(), "geometry");
			if (geometries == null) {
				return;
			}
			for (JsonNode geometry : geometries) {
				ArrayNode surfaces = Jsons.array(Jsons.object(geometry, "semantics"), "surfaces");
				if (surfaces == null) {
					continue;
				}
				for (JsonNode surface : surfaces) {
					String type = Jsons.text(surface, "type");
					if (Jsons.isPlus(type) && !declared.contains(type)) {
						errors.add("/CityObjects/" + entry.getKey() + " -- Semantic Surface '" + type
								+ "' doesn't have a schema");
					}
				}
			}
		});
	}

	private static Set<String> names(List<JsonNode> extensions, String member) {
		Set<String> names = new LinkedHashSet<>();
		for (JsonNode extension : extensions) {
			ObjectNode declared = Jsons.object(extension, member);
			if (declared != null) {
				declared.propertyNames().forEach(names::add);
			}
		}
		return names;
	}

	private static String nameOf(JsonNode extension) {
		String name = Jsons.text(extension, "name");
		return (name != null) ? name : "";
	}

	private static String label(int versionFile) {
		String raw = Integer.toString(versionFile);
		return raw.charAt(0) + "." + raw.substring(1);
	}

}
