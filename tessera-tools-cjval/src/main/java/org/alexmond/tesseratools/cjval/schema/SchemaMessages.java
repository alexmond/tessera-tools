package org.alexmond.tesseratools.cjval.schema;

import java.util.ArrayList;
import java.util.List;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;

import tools.jackson.databind.JsonNode;

/**
 * Turns a Draft 7 validation into cjval's {@code message [path:...] } lines.
 */
public final class SchemaMessages {

	private SchemaMessages() {
	}

	public static List<String> validate(JsonNode schema, JsonNode node, int versionFile, String prefix) {
		List<String> errors = new ArrayList<>();
		Schema compiled;
		try {
			compiled = CityJsonSchemas.compile(schema, versionFile);
		}
		catch (RuntimeException ex) {
			errors.add(ex.getMessage());
			return errors;
		}
		for (Error message : compiled.validate(node)) {
			String path = (message.getInstanceLocation() != null) ? message.getInstanceLocation().toString() : "";
			String line = message.getMessage() + " [path:" + path + "]";
			errors.add((prefix != null) ? prefix + line : line);
		}
		return errors;
	}

}
