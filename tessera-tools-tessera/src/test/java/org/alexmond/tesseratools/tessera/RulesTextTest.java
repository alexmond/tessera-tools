package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.CheckReportLlm;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RulesTextTest {

	/**
	 * The sha256 of the {@code rules.json} the Tessera core published for format 0.3.0.
	 */
	private static final String BUNDLED_SHA256 = "30a8263292ab5505a8a6f476672bbd0eed600f09cbf6f7bbc43944fc2d0c1f74";

	@TempDir
	Path directory;

	@Test
	void theBundledFileIsTheCoresByteForByte() throws NoSuchAlgorithmException {
		byte[] bytes = TesseraSchema.read(RulesText.BUNDLED).getBytes(StandardCharsets.UTF_8);
		assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)))
			.isEqualTo(BUNDLED_SHA256);
	}

	@Test
	void theLaterFilesNameTheSameRulesAndPartCertaintyFrom050() {
		List<String> known = new ArrayList<>(ModelRules.IDS);
		known.addAll(ModelRules.PROFILE);
		assertThat(RulesText.bundled("0.4.0").ids()).containsExactlyInAnyOrderElementsOf(known);
		known.add(ModelRules.PART_CERTAINTY);
		assertThat(RulesText.bundled("0.5.0").ids()).containsExactlyInAnyOrderElementsOf(known);
		known.addAll(ModelRules.IDS_060);
		assertThat(RulesText.bundled("0.6.0").ids()).containsExactlyInAnyOrderElementsOf(known);
		assertThat(RulesText.bundled("0.5.0").fixLine(ModelRules.PART_CERTAINTY)).startsWith("fix: Lower");
	}

	@Test
	void theBundledFileNamesExactlyTheRulesThisLibraryKnows() {
		JsonNode doc = Jsons.mapper().readTree(TesseraSchema.read(RulesText.BUNDLED));
		List<String> format = new ArrayList<>();
		List<String> profile = new ArrayList<>();
		for (JsonNode rule : doc.path("rules")) {
			("format".equals(rule.path("class").asString()) ? format : profile).add(rule.path("id").asString());
		}
		assertThat(format).containsExactlyInAnyOrderElementsOf(ModelRules.IDS);
		assertThat(profile).containsExactlyInAnyOrderElementsOf(ModelRules.PROFILE);
		RulesText bundled = RulesText.bundled();
		for (String id : bundled.ids()) {
			assertThat(bundled.name(id)).as(id).isNotBlank();
			assertThat(bundled.fixLine(id)).as(id).matches("(no )?fix: .+");
		}
		assertThat(bundled.fixLine("rests-on-support")).startsWith("fix: Move the object");
		assertThat(bundled.fixLine("road-ceiling")).startsWith("no fix: ");
	}

	@Test
	void aRuleWithoutAFixGivesItsReasonAndAbsentKeysAreFine() {
		RulesText text = RulesText.parse("""
				{"rules": [
				  {"id": "a", "name": "rule a", "fix": "do a"},
				  {"id": "b", "name": "rule b", "fix": null, "fix_why": "a note, not a failure"},
				  {"id": "c"}
				]}""");
		assertThat(text.ids()).containsExactly("a", "b", "c");
		assertThat(text.fixLine("a")).isEqualTo("fix: do a");
		assertThat(text.fixLine("b")).isEqualTo("no fix: a note, not a failure");
		assertThat(text.name("c")).isNull();
		assertThat(text.fixLine("c")).isNull();
		assertThat(text.fixLine("missing")).isNull();
		CheckReportLlm.Labels labels = text.labels();
		assertThat(labels.label("tessera", "a")).isEqualTo("rule a");
		assertThat(labels.fix("tessera-copy", "b")).isEqualTo("no fix: a note, not a failure");
		assertThat(labels.fix("geometry", "a")).isNull();
	}

	@Test
	void aBrokenFileIsRefusedWithItsName() throws IOException {
		assertThatThrownBy(() -> RulesText.parse("{")).hasMessageContaining("not JSON");
		assertThatThrownBy(() -> RulesText.parse("{}")).hasMessageContaining("no \"rules\" list");
		assertThatThrownBy(() -> RulesText.parse("{\"rules\": [{\"name\": \"x\"}]}"))
			.hasMessageContaining("rule 0 has no \"id\"");
		Path broken = Files.writeString(this.directory.resolve("rules.json"), "[]");
		assertThatThrownBy(() -> RulesText.read(broken)).isInstanceOf(IOException.class)
			.hasMessageContaining(broken.toString());
		assertThatThrownBy(() -> RulesText.read(this.directory.resolve("none.json")))
			.hasMessageContaining("Cannot read file");
	}

	@Test
	void theFileComesFromTheOptionThenTheFolderThenTheJar() throws IOException {
		Path file = Files.writeString(this.directory.resolve("mine.json"),
				"{\"rules\": [{\"id\": \"a\", \"fix\": \"from the option\"}]}");
		Path folder = Files.createDirectories(this.directory.resolve("release"));
		assertThat(RulesText.choose(file, folder).fixLine("a")).isEqualTo("fix: from the option");
		assertThat(RulesText.choose(null, folder).ids()).isEmpty();
		Files.writeString(folder.resolve(RulesText.FILE),
				"{\"rules\": [{\"id\": \"a\", \"fix\": \"from the folder\"}]}");
		assertThat(RulesText.choose(null, folder).fixLine("a")).isEqualTo("fix: from the folder");
		assertThat(RulesText.choose(null, null).ids()).hasSize(22);
		Files.writeString(folder.resolve(RulesText.FILE), "{");
		assertThatThrownBy(() -> RulesText.choose(null, folder)).isInstanceOf(IOException.class)
			.hasMessageContaining(RulesText.FILE);
	}

}
