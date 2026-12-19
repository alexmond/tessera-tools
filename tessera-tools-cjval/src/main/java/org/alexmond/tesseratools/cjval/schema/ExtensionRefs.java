package org.alexmond.tesseratools.cjval.schema;

import java.net.URI;
import java.net.URISyntaxException;

import tools.jackson.databind.JsonNode;

import org.alexmond.tesseratools.cjval.ExtensionRefException;
import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Checks the {@code $ref} values of one extension before its schema is used. A reference
 * may point into the extension itself ({@code #/...}) or, as the CityJSON specification
 * allows, at a CityJSON schema of the file's version, which this library bundles. Any
 * other reference (another extension, an absolute address, a {@code file:} path) stops
 * the run; it is never fetched or read.
 */
public final class ExtensionRefs {

	private ExtensionRefs() {
	}

	/**
	 * Checks every {@code $ref} in the extension.
	 * @param extension the extension document
	 * @param versionFile the file's CityJSON version code
	 * @throws ExtensionRefException at the first reference that cannot be followed
	 */
	public static void check(JsonNode extension, int versionFile) {
		String name = Jsons.text(extension, "name");
		walk(extension, (name != null) ? name : "", versionFile);
	}

	/**
	 * Checks that a stand-alone JSON Schema refers only to its own parts.
	 * @param schema the schema document
	 * @param label how the schema is named in the message, such as its {@code $id}
	 * @throws ExtensionRefException at the first {@code $ref} that does not start with
	 * {@code #}
	 */
	public static void checkSelfContained(JsonNode schema, String label) {
		walk(schema, label, 0);
	}

	private static void walk(JsonNode node, String name, int versionFile) {
		if (node.isObject()) {
			node.properties().forEach((entry) -> {
				if ("$ref".equals(entry.getKey()) && entry.getValue().isString()) {
					one(entry.getValue().asString(), name, versionFile);
				}
				else {
					walk(entry.getValue(), name, versionFile);
				}
			});
		}
		else if (node.isArray()) {
			for (JsonNode item : node) {
				walk(item, name, versionFile);
			}
		}
	}

	private static void one(String ref, String name, int versionFile) {
		if (ref.startsWith("#")) {
			return;
		}
		if (versionFile == 0) {
			throw new ExtensionRefException(name, ref, "which points outside the schema");
		}
		String base = CityJsonSchemas.extensionId(versionFile);
		URI target;
		try {
			target = new URI(base).resolve(new URI(ref));
		}
		catch (URISyntaxException ex) {
			throw new ExtensionRefException(name, ref, "which is not a valid address");
		}
		String address = target.getScheme() + ":" + target.getRawSchemeSpecificPart();
		if (!CityJsonSchemas.bundled(versionFile, address)) {
			throw new ExtensionRefException(name, ref,
					"which points outside the extension (it is not one of the CityJSON schemas)");
		}
	}

}
