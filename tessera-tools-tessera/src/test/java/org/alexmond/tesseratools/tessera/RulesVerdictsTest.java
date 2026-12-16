package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The format rules on the core's synthetic 0.3.0 files give the core's verdicts: the same
 * (rule id, object id) pairs per file, as {@code rules-verdicts.json} (written by the
 * core's {@code tessera format rules-check}, core commit 9bb86a11) records them. The
 * schema codes are compared elsewhere ({@link TesseraValidatorTest}).
 */
class RulesVerdictsTest {

	@Test
	void theRulesGiveTheCoresVerdictsOnEveryFile() {
		JsonNode format = json("org/alexmond/tesseratools/tessera/0.3.0/format.json");
		Map<String, Integer> decimals = new LinkedHashMap<>();
		format.path("decimals").properties().forEach((field) -> decimals.put(field.getKey(), field.getValue().asInt()));
		ModelRules rules = new ModelRules(decimals);
		JsonNode files = json("format030/rules-verdicts.json").path("files");
		Map<String, Set<String>> expected = new LinkedHashMap<>();
		Map<String, Set<String>> actual = new LinkedHashMap<>();
		int compared = 0;
		for (Map.Entry<String, JsonNode> file : files.properties()) {
			JsonNode verdict = file.getValue();
			if (verdict.has("stop")) {
				// The core's check refuses the file (a 0.2.0 key); the schema refuses it
				// too.
				continue;
			}
			JsonNode doc = json("format030/" + file.getKey());
			if (file.getKey().startsWith("pairs/")) {
				doc = doc.path("doc");
			}
			Set<String> want = new TreeSet<>();
			verdict.path("pairs").forEach((pair) -> want.add(pair.get(0).asString() + " " + pair.get(1).asString()));
			Set<String> got = rules.check(doc)
				.stream()
				.map((found) -> found.rule() + " " + found.id())
				.collect(Collectors.toCollection(TreeSet::new));
			expected.put(file.getKey(), want);
			actual.put(file.getKey(), got);
			compared++;
		}
		Map<String, String> differ = new LinkedHashMap<>();
		expected.forEach((file, want) -> {
			Set<String> got = actual.get(file);
			if (!got.equals(want)) {
				Set<String> missing = new TreeSet<>(want);
				missing.removeAll(got);
				Set<String> extra = new TreeSet<>(got);
				extra.removeAll(want);
				differ.put(file, "missing " + missing + ", extra " + extra);
			}
		});
		assertThat(compared).isEqualTo(70);
		assertThat(differ).isEmpty();
	}

	private static JsonNode json(String path) {
		try (InputStream in = RulesVerdictsTest.class.getResourceAsStream("/" + path)) {
			assertThat(in).as(path).isNotNull();
			return Jsons.mapper().readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
