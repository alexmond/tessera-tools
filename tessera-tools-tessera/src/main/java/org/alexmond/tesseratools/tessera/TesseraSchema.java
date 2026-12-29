package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * The files of the Tessera model format. The methods here give format 0.3.0: the
 * {@code tessera} CityJSON extension and the two JSON Schemas (Draft 2020-12), one for
 * the CityJSON file and one for the GeoJSON file. The Tessera core generates them
 * ({@code tessera format build}); they are kept here byte for byte. Geometry checks that
 * apply to any CityJSON file live in {@code tessera-tools-geometry}. The jar holds the
 * files of every format in {@link #RELEASES}; {@link #releaseOf} says which one a file
 * names. No Spring.
 */
public final class TesseraSchema {

	/**
	 * The formats whose files are in this jar, oldest first.
	 */
	public static final List<String> RELEASES = List.of("0.3.0", "0.4.0", "0.5.0", "0.6.0");

	static final String EXTENSION = "0.3.0/tessera.ext.json";

	static final String CITYJSON_SCHEMA = "0.3.0/tessera-model.cityjson.schema.json";

	static final String GEOJSON_SCHEMA = "0.3.0/tessera-model.geojson.schema.json";

	static final String FORMAT = "0.3.0/format.json";

	/**
	 * The format a CityJSON file says it is, from its stamp. A file with no stamp is read
	 * as 0.3.0, where the check reports the missing stamp.
	 * @param city the CityJSON document
	 * @return one of {@link #RELEASES}
	 * @throws IOException naming the formats in this jar, when the stamp is not one of
	 * them
	 */
	public static String releaseOf(JsonNode city) throws IOException {
		JsonNode stamp = city.path("metadata").path("tessera_format");
		if (stamp.isMissingNode() || stamp.isNull()) {
			stamp = city.path("+tessera_format");
		}
		if (stamp.isMissingNode() || stamp.isNull()) {
			return RELEASES.get(0);
		}
		String version = stamp.path("version").asString("");
		if ("tessera".equals(stamp.path("name").asString("")) && RELEASES.contains(version)) {
			return version;
		}
		throw new IOException("The file's format stamp is " + stamp + "; this jar holds the tessera formats "
				+ String.join(", ", RELEASES) + ". Give the schema folder of its format with --schema-dir.");
	}

	/**
	 * Format release the methods of this class give.
	 * @return {@code 0.3.0}
	 */
	public String release() {
		return "0.3.0";
	}

	/**
	 * CityJSON extension name.
	 * @return {@code tessera}
	 */
	public String extensionName() {
		return "tessera";
	}

	/**
	 * Whether the 0.3.0 files are in this jar.
	 * @return true
	 */
	public boolean published() {
		return true;
	}

	/**
	 * The {@code tessera} extension, as the core generated it.
	 * @return the {@code tessera.ext.json} text
	 */
	public String extension() {
		return read(EXTENSION);
	}

	/**
	 * The JSON Schema of a Tessera CityJSON file.
	 * @return the {@code tessera-model.cityjson.schema.json} text
	 */
	public String cityJsonSchema() {
		return read(CITYJSON_SCHEMA);
	}

	/**
	 * The JSON Schema of a Tessera GeoJSON file.
	 * @return the {@code tessera-model.geojson.schema.json} text
	 */
	public String geoJsonSchema() {
		return read(GEOJSON_SCHEMA);
	}

	static String read(String path) {
		try (InputStream in = TesseraSchema.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
