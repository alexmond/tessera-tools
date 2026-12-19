package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.alexmond.tesseratools.cjval.json.Jsons;

import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * How a schema folder's extensions are found: in a 0.3.0 folder the fixed file names, in
 * a folder whose {@code format.json} stamps 0.4.0 one {@code <name>.ext.json} per
 * extension the checked file declares. The folders are made here from this jar's 0.3.0
 * files; only the stamp differs.
 */
class SchemaFolderTest {

	@TempDir
	Path directory;

	@Test
	void aFolderStampedZeroFourReadsEachDeclaredExtensionByName() throws IOException {
		Path folder = folder("0.4.0");
		Files.writeString(folder.resolve(TesseraValidator.TEMPORAL_EXTENSION), "{");
		Files.writeString(folder.resolve("tessera-other.ext.json"), "{");
		TesseraValidator validator = TesseraValidator.fromReleaseFolder(folder);
		assertThat(validator.readsExtensionsByName()).isTrue();
		ObjectNode city = city();
		assertThat(validator.declaredExtensions(city)).containsOnlyKeys("tessera");
		assertThat(validator.extensionsNamed(city)).containsOnlyKeys("tessera");
		assertThat(validator.validate(city, null).cjval()).as("the + copy with tessera.ext.json").isEmpty();
	}

	@Test
	void aDeclaredExtensionWithNoFileIsNamed() throws IOException {
		TesseraValidator validator = TesseraValidator.fromReleaseFolder(folder("0.4.0"));
		ObjectNode city = city();
		((ObjectNode) city.get("extensions")).putObject("tessera-theatre").put("url", "x").put("version", "0.4.0");
		assertThatThrownBy(() -> validator.declaredExtensions(city)).isInstanceOf(IOException.class)
			.hasMessageContaining("declares extension 'tessera-theatre'")
			.hasMessageContaining("tessera-theatre.ext.json");
		assertThatThrownBy(() -> validator.validate(city, null)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("tessera-theatre.ext.json");
		assertThatThrownBy(() -> validator.readDeclared(city.toString())).isInstanceOf(IOException.class)
			.hasMessageContaining("tessera-theatre.ext.json");
		validator.readDeclared("{");
		((ObjectNode) city.get("extensions")).remove("tessera-theatre");
		((ObjectNode) city.get("extensions")).putObject("../tessera").put("url", "x").put("version", "0.4.0");
		assertThatThrownBy(() -> validator.declaredExtensions(city)).isInstanceOf(IOException.class)
			.hasMessageContaining("not a name a file");
	}

	@Test
	void aZeroThreeFolderKeepsItsFixedFiles() throws IOException {
		Path folder = folder("0.3.0");
		TesseraValidator validator = TesseraValidator.fromReleaseFolder(folder);
		assertThat(validator.readsExtensionsByName()).isFalse();
		ObjectNode city = city();
		((ObjectNode) city.get("extensions")).putObject("tessera-theatre").put("url", "x").put("version", "0.4.0");
		assertThat(validator.declaredExtensions(city)).as("an extension 0.3.0 does not carry is left out")
			.doesNotContainKey("tessera-theatre");
		validator.readDeclared(city.toString());
		Files.delete(folder.resolve(TesseraValidator.EXTENSION));
		assertThatThrownBy(() -> TesseraValidator.fromReleaseFolder(folder)).isInstanceOf(IOException.class)
			.hasMessageContaining(TesseraValidator.EXTENSION);
	}

	/**
	 * This jar's 0.3.0 schemas, {@code tessera.ext.json} and {@code format.json} with the
	 * given stamp version.
	 */
	private Path folder(String version) throws IOException {
		Path folder = Files.createDirectories(this.directory.resolve(version));
		TesseraSchema schema = new TesseraSchema();
		Files.writeString(folder.resolve(TesseraValidator.CITYJSON_SCHEMA), schema.cityJsonSchema());
		Files.writeString(folder.resolve(TesseraValidator.GEOJSON_SCHEMA), schema.geoJsonSchema());
		Files.writeString(folder.resolve(TesseraValidator.EXTENSION), schema.extension());
		ObjectNode format = (ObjectNode) Jsons.mapper().readTree(TesseraSchema.read(TesseraSchema.FORMAT));
		format.putObject("stamp").put("name", "tessera").put("version", version);
		Files.writeString(folder.resolve(TesseraValidator.FORMAT), format.toString());
		return folder;
	}

	/**
	 * The seed pair's CityJSON file, declaring the jar's {@code tessera} extension only.
	 */
	private static ObjectNode city() {
		ObjectNode city = TesseraValidatorTest.pair("seed").deepCopy();
		ObjectNode tessera = (ObjectNode) Jsons.mapper().readTree(new TesseraSchema().extension());
		ObjectNode extensions = city.putObject("extensions");
		extensions.putObject("tessera")
			.put("url", tessera.path("url").asString())
			.put("version", tessera.path("version").asString());
		return city;
	}

}
