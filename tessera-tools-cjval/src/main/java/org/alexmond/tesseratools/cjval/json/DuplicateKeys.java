package org.alexmond.tesseratools.cjval.json;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;

/**
 * Detects duplicate keys in the root {@code CityObjects} object. Jackson keeps the last
 * value, which would hide the clash.
 */
public final class DuplicateKeys {

	private DuplicateKeys() {
	}

	public static boolean inCityObjects(String json) {
		try (JsonParser parser = Jsons.mapper().createParser(json)) {
			if (parser.nextToken() != JsonToken.START_OBJECT) {
				return false;
			}
			while (parser.nextToken() != JsonToken.END_OBJECT) {
				String field = parser.currentName();
				parser.nextToken();
				if ("CityObjects".equals(field) && parser.currentToken() == JsonToken.START_OBJECT) {
					return objectHasDuplicate(parser);
				}
				parser.skipChildren();
			}
			return false;
		}
		catch (JacksonException | IOException ex) {
			return false;
		}
	}

	private static boolean objectHasDuplicate(JsonParser parser) throws IOException {
		Set<String> names = new HashSet<>();
		while (parser.nextToken() != JsonToken.END_OBJECT) {
			if (!names.add(parser.currentName())) {
				return true;
			}
			parser.nextToken();
			parser.skipChildren();
		}
		return false;
	}

}
