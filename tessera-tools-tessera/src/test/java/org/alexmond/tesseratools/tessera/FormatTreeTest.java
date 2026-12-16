package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.alexmond.tesseratools.common.CheckResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F4, the tree rule (K2, K7), against the core's {@code tessera.format.tree.problems}:
 * {@code format030/expected-tree.json} holds its messages on every test file and on
 * mutations of five of them (each object moved under every other object or to the top,
 * and given every other type). See {@code parity/expected_tree.py}.
 */
class FormatTreeTest {

	private static final FormatTree TREE = FormatTree
		.of(Jsons.mapper().readTree(TesseraSchema.read(TesseraSchema.FORMAT)).path("tree"));

	@Test
	void everyCaseGivesTheCoresMessages() {
		JsonNode cases = Jsons.mapper().readTree(TesseraValidatorTest.text("format030/expected-tree.json"));
		int checked = 0;
		int failing = 0;
		for (JsonNode c : cases) {
			ObjectNode doc = apply(base(c.path("file").asString()), c.path("ops"));
			List<String> want = new ArrayList<>();
			c.path("problems").forEach((p) -> want.add(p.asString()));
			assertThat(TREE.problems(doc)).as(c.toString()).containsExactlyElementsOf(want);
			checked++;
			failing += want.isEmpty() ? 0 : 1;
		}
		assertThat(checked).isEqualTo(1965);
		assertThat(failing).isGreaterThan(1000);
	}

	@Test
	void validateRunsTheTreeRule() {
		TesseraValidator validator = new TesseraValidator();
		assertThat(validator.checksTree()).isTrue();
		ObjectNode seed = TesseraValidatorTest.pair("seed");
		assertThat(validator.validate(seed, null).tree()).isEmpty();
		ObjectNode moved = apply(seed, ops("[[\"move\", \"demo-house-d01\", \"demo-street-south\"]]"));
		FormatReport report = validator.validate(moved, null);
		assertThat(report.tree()).singleElement().asString().startsWith("demo-house-d01: ").contains("not of Road");
		assertThat(report.ok()).isFalse();
	}

	@Test
	void withoutAKindsTableTheRuleIsListedAsNotChecked() {
		ObjectNode format = (ObjectNode) Jsons.mapper().readTree(TesseraSchema.read(TesseraSchema.FORMAT));
		format.remove("tree");
		TesseraValidator validator = TesseraValidator.withFormat(format.toString());
		assertThat(validator.checksTree()).isFalse();
		ObjectNode moved = apply(TesseraValidatorTest.pair("seed"),
				ops("[[\"move\", \"demo-house-d01\", \"demo-street-south\"]]"));
		assertThat(validator.validate(moved, null).tree()).isEmpty();
		CheckResult result = TesseraChecks.file(validator, null).check(moved.toString());
		assertThat(result.notChecked()).containsExactly(TesseraChecks.NO_TREE, TesseraChecks.NOT_YET,
				TesseraChecks.PROFILE);
	}

	@Test
	void aStoreyCycleEnds() {
		ObjectNode doc = (ObjectNode) Jsons.mapper()
			.readTree("{\"CityObjects\":{\"a\":{\"type\":\"BuildingStorey\",\"parents\":[\"b\"]},"
					+ "\"b\":{\"type\":\"BuildingStorey\",\"parents\":[\"a\"]},"
					+ "\"r\":{\"type\":\"BuildingRoom\",\"parents\":[\"a\"],\"attributes\":{\"kind\":\"room\"}}}}");
		assertThat(FormatTree.hostOf(doc.path("CityObjects"), "r")).isIn("a", "b");
		assertThat(TREE.problems(doc)).isEmpty();
	}

	private static ObjectNode base(String file) {
		ObjectNode doc = file.startsWith("pairs/")
				? (ObjectNode) TesseraValidatorTest.json("format030/" + file).path("doc")
				: TesseraValidatorTest.plain(TesseraValidatorTest.json("format030/" + file));
		return doc;
	}

	private static JsonNode ops(String json) {
		return Jsons.mapper().readTree(json);
	}

	/**
	 * The parity script's operations: {@code ["move", oid, parent or null]} (the core
	 * test's {@code _move}) and {@code ["type", oid, type]}.
	 */
	private static ObjectNode apply(ObjectNode doc, JsonNode ops) {
		ObjectNode d = doc.deepCopy();
		ObjectNode co = (ObjectNode) d.path("CityObjects");
		for (JsonNode op : ops) {
			String oid = op.get(1).asString();
			ObjectNode o = (ObjectNode) co.path(oid);
			if ("type".equals(op.get(0).asString())) {
				o.put("type", op.get(2).asString());
				continue;
			}
			for (JsonNode p : o.path("parents")) {
				JsonNode children = co.path(p.asString()).path("children");
				if (children instanceof ArrayNode list) {
					for (int i = list.size() - 1; i >= 0; i--) {
						if (oid.equals(list.get(i).asString())) {
							list.remove(i);
							break;
						}
					}
				}
			}
			if (op.get(2).isNull()) {
				o.remove("parents");
			}
			else {
				String parent = op.get(2).asString();
				o.putArray("parents").add(parent);
				ObjectNode target = (ObjectNode) co.path(parent);
				(target.has("children") ? (ArrayNode) target.get("children") : target.putArray("children")).add(oid);
			}
		}
		return d;
	}

}
