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
 * The format rules on small edge cases give the core's verdicts: the inputs the rules'
 * definitions and edge cases name, which the core's synthetic files do not hold.
 * {@code rules-edges.json} is written by {@code parity/rules_edges.py} with the core's
 * {@code rules_check.verdicts} at core commit f2ea5782. A case the core's check refuses
 * is skipped.
 */
class RulesEdgesTest {

	@Test
	void theRulesGiveTheCoresVerdictsOnTheEdgeCases() {
		JsonNode format = json("org/alexmond/tesseratools/tessera/0.3.0/format.json");
		Map<String, Integer> decimals = new LinkedHashMap<>();
		format.path("decimals").properties().forEach((field) -> decimals.put(field.getKey(), field.getValue().asInt()));
		ModelRules rules = new ModelRules(decimals);
		Map<String, String> differ = new LinkedHashMap<>();
		int compared = 0;
		for (Map.Entry<String, JsonNode> entry : json("format030/rules-edges.json").path("cases").properties()) {
			JsonNode verdict = entry.getValue();
			if (verdict.has("stop")) {
				continue;
			}
			Set<String> want = new TreeSet<>();
			verdict.path("pairs").forEach((pair) -> want.add(pair.get(0).asString() + " " + pair.get(1).asString()));
			Set<String> got = rules.check(verdict.path("doc"))
				.stream()
				.map((found) -> found.rule() + " " + found.id())
				.collect(Collectors.toCollection(TreeSet::new));
			if (!got.equals(want)) {
				differ.put(entry.getKey(), "core " + want + ", ours " + got);
			}
			compared++;
		}
		assertThat(compared).isEqualTo(62);
		assertThat(differ).isEmpty();
	}

	private static JsonNode json(String path) {
		try (InputStream in = RulesEdgesTest.class.getResourceAsStream("/" + path)) {
			assertThat(in).as(path).isNotNull();
			return Jsons.mapper().readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
