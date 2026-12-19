package org.alexmond.tesseratools.cjval;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * The extensions a CityJSON file declares in its {@code extensions} object, and which
 * extension document stands for which of them. A document stands for a declared extension
 * when its {@code name} is the declared name, or else when its {@code url} is the
 * declared {@code url}.
 */
public final class DeclaredExtensions {

	private final Map<String, String> declared;

	private DeclaredExtensions(Map<String, String> declared) {
		this.declared = declared;
	}

	/**
	 * The declarations of one file.
	 * @param city the CityJSON document
	 * @return name to url (an empty string when the entry has no url), in file order
	 */
	public static DeclaredExtensions of(JsonNode city) {
		Map<String, String> declared = new LinkedHashMap<>();
		ObjectNode extensions = Jsons.object(city, "extensions");
		if (extensions != null) {
			extensions.properties().forEach((entry) -> {
				JsonNode url = entry.getValue().get("url");
				declared.put(entry.getKey(), (url != null && url.isString()) ? url.asString() : "");
			});
		}
		return new DeclaredExtensions(Collections.unmodifiableMap(declared));
	}

	/**
	 * The declared names and their urls.
	 * @return name to url, in file order
	 */
	public Map<String, String> names() {
		return this.declared;
	}

	/**
	 * The declared name an extension document stands for.
	 * @param extensionJson the extension file text
	 * @return the declared name, or null when the file does not declare it
	 */
	public String nameOf(String extensionJson) {
		JsonNode extension;
		try {
			extension = Jsons.mapper().readTree(extensionJson);
		}
		catch (JacksonException ex) {
			return null;
		}
		String name = Jsons.text(extension, "name");
		if (name != null && this.declared.containsKey(name)) {
			return name;
		}
		String url = Jsons.text(extension, "url");
		if (url == null || url.isEmpty()) {
			return null;
		}
		for (Map.Entry<String, String> entry : this.declared.entrySet()) {
			if (url.equals(entry.getValue())) {
				return entry.getKey();
			}
		}
		return null;
	}

	/**
	 * The {@code name} an extension document gives itself.
	 * @param extensionJson the extension file text
	 * @return the name, or an empty string
	 */
	public static String ownName(String extensionJson) {
		try {
			String name = Jsons.text(Jsons.mapper().readTree(extensionJson), "name");
			return (name != null) ? name : "";
		}
		catch (JacksonException ex) {
			return "";
		}
	}

}
