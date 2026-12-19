package org.alexmond.tesseratools.tessera.vocabulary;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import org.alexmond.tesseratools.cjval.CjChecks;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The open-list rules on the hand-made format 0.4.0 cases, with the proposed
 * {@code tesseraVocabulary} member added to the case extensions.
 */
class VocabularyChecksTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Test
	void aHeightFacetNeedsTheBase() throws IOException {
		List<Finding> findings = run("b1-two-ext.city.json", evidence(), theatre()).getFindings();
		assertThat(findings).extracting(Finding::getCode, Finding::getPath)
			.containsExactly(tuple(VocabularyChecks.FACET, "b1"));
		assertThat(findings.get(0).getMessage()).startsWith("Facet 'height'");
	}

	@Test
	void aDeclaredKindAndFacetsPass() throws IOException {
		CheckResult result = run("b1-two-ext.city.json", evidence(), base(), theatre());
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).isEmpty();
	}

	@Test
	void aKindNoExtensionDeclaresIsAFinding() throws IOException {
		CheckResult result = run("b3-kinds.city.json", evidence(), base(), theatre());
		assertThat(result.getFindings()).extracting(Finding::getCode, Finding::getPath)
			.containsExactlyInAnyOrder(tuple(VocabularyChecks.KIND, "b_temple"),
					tuple(VocabularyChecks.KIND, "b_stoa"));
		assertThat(result.getFindings().get(0).getMessage()).contains("declared: odeion, theatre");
	}

	@Test
	void aFacetNoExtensionDeclaresIsAFinding() throws IOException {
		CheckResult evidenceOnly = run("c1-roof-facet.city.json", evidence());
		assertThat(evidenceOnly.getFindings()).extracting(Finding::getMessage)
			.anySatisfy((message) -> assertThat(message).startsWith("Facet 'roof'"))
			.anySatisfy((message) -> assertThat(message).startsWith("Facet 'height'"));
		CheckResult withBase = run("c1-roof-facet.city.json", evidence(), base());
		assertThat(withBase.getFindings()).as("the base declares height and roof").isEmpty();
	}

	@Test
	void aKindObjectOnlyOnItsOwnKind() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).put("+kind", "odeion");
		assertThat(run(city, evidence(), base(), theatre()).getFindings()).as("odeion owns +theatre too").isEmpty();
		((ObjectNode) city.at("/CityObjects/b1/attributes")).put("+kind", "building");
		List<Finding> findings = run(city, evidence(), base(), theatre()).getFindings();
		assertThat(findings).extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.KIND, VocabularyChecks.OWN_KIND);
		assertThat(findings.get(1).getMessage()).contains("+theatre").contains("'building'");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).remove("+kind");
		assertThat(run(city, evidence(), base(), theatre()).getFindings()).extracting(Finding::getCode)
			.containsExactly(VocabularyChecks.OWN_KIND);
	}

	@Test
	void atMostOneKindObject() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		((ObjectNode) city.at("/CityObjects/b1/attributes")).putObject("+temple").put("columns", 6);
		ObjectNode temples = MAPPER.createObjectNode().put("type", "CityJSONExtension").put("name", "tessera-temples");
		temples.putObject(ExtensionVocabulary.MEMBER)
			.putObject("kinds")
			.putObject("temple")
			.put("kindObject", "+temple");
		List<Finding> findings = run(city, evidence(), base(), theatre(), temples.toString()).getFindings();
		assertThat(findings).extracting(Finding::getCode)
			.containsExactlyInAnyOrder(VocabularyChecks.SEVERAL, VocabularyChecks.OWN_KIND);
	}

	@Test
	void aPlanTwinCarriesOneKindObjectOfAKindItCopies() throws IOException {
		ObjectNode city = city("b1-two-ext.city.json");
		ObjectNode attributes = (ObjectNode) city.at("/CityObjects/b1/attributes");
		attributes.remove("+theatre");
		attributes.put("+kind", "corridor").put("+corridor_of", "s1");
		attributes.putObject("+street").put("width_m", 6);
		String streets = streets();
		assertThat(run(city, evidence(), base(), theatre(), streets).getFindings()).as("a corridor with +street")
			.isEmpty();
		attributes.remove("+street");
		assertThat(run(city, evidence(), base(), theatre(), streets).getFindings()).as("no kind object").isEmpty();
		attributes.putObject("+square").put("paved", true);
		attributes.putObject("+street").put("width_m", 6);
		List<Finding> two = run(city, evidence(), base(), theatre(), streets).getFindings();
		assertThat(two).extracting(Finding::getCode).containsExactly(VocabularyChecks.SEVERAL);
		attributes.remove("+square");
		attributes.remove("+street");
		attributes.putObject("+theatre").put("rows", 3);
		List<Finding> foreign = run(city, evidence(), base(), theatre(), streets).getFindings();
		assertThat(foreign).extracting(Finding::getCode).containsExactly(VocabularyChecks.OWN_KIND);
		assertThat(foreign.get(0).getMessage()).contains("+theatre").contains("plan twin of street, square");
	}

	@Test
	void aMalformedTwinOfIsAFinding() {
		ObjectNode bad = MAPPER.createObjectNode().put("type", "CityJSONExtension").put("name", "tessera-bad");
		ObjectNode kinds = bad.putObject(ExtensionVocabulary.MEMBER).putObject("kinds");
		kinds.putObject("corridor").putObject("twinOf").put("field", "corridor_of");
		kinds.putObject("outline")
			.put("kindObject", "+outline")
			.putObject("twinOf")
			.put("field", "outline_of")
			.putArray("kinds")
			.add("building");
		ExtensionVocabulary vocabulary = ExtensionVocabulary.read(bad);
		assertThat(vocabulary.twins()).isEmpty();
		assertThat(vocabulary.problems()).hasSize(2)
			.anySatisfy((problem) -> assertThat(problem).contains("corridor.twinOf is not"))
			.anySatisfy((problem) -> assertThat(problem).contains("outline has both twinOf and kindObject"));
	}

	/**
	 * An extension declaring two kinds with kind objects and a plan twin of both, as the
	 * format 0.4.0 base does.
	 */
	private static String streets() {
		ObjectNode extension = MAPPER.createObjectNode()
			.put("type", "CityJSONExtension")
			.put("name", "tessera-streets");
		ObjectNode kinds = extension.putObject(ExtensionVocabulary.MEMBER).putObject("kinds");
		kinds.putObject("street").put("kindObject", "+street");
		kinds.putObject("square").put("kindObject", "+square");
		kinds.putObject("corridor")
			.putObject("twinOf")
			.put("field", "corridor_of")
			.putArray("kinds")
			.add("street")
			.add("square");
		return extension.toString();
	}

	@Test
	void withoutAnyDeclarationTheRulesAreNotChecked() throws IOException {
		CheckResult result = run("b3-kinds.city.json", text("f040/tessera-evidence.ext.json"),
				text("f040/tessera-theatre.ext.json"));
		assertThat(result.getFindings()).isEmpty();
		assertThat(result.notChecked()).containsExactly(VocabularyChecks.KIND, VocabularyChecks.OWN_KIND,
				VocabularyChecks.SEVERAL, VocabularyChecks.FACET);
	}

	@Test
	void aMalformedDeclarationIsAFinding() throws IOException {
		ObjectNode bad = (ObjectNode) MAPPER.readTree(text("f040/tessera-theatre.ext.json"));
		bad.putObject(ExtensionVocabulary.MEMBER).put("facets", "object");
		CheckResult result = run("b1-two-ext.city.json", evidence(), bad.toString());
		assertThat(result.getFindings()).extracting(Finding::getCode).contains(VocabularyChecks.DECLARATION);
	}

	@Test
	void theDeclarationDoesNotChangeTheSchemaCheck() throws IOException {
		for (String file : List.of("b1-two-ext.city.json", "b3-kinds.city.json", "c1-roof-facet.city.json")) {
			String city = text("f040/" + file);
			CheckResult plain = CjChecks.file(file, List.of(text("f040/tessera-evidence.ext.json"),
					text("f040/tessera-theatre.ext.json"), text("f040/tessera-base-roof.ext.json")))
				.check(city);
			CheckResult declared = CjChecks.file(file, List.of(evidence(), theatre(), base())).check(city);
			assertThat(declared.getFindings()).extracting(Finding::getMessage)
				.as(file)
				.containsExactlyElementsOf(plain.getFindings().stream().map(Finding::getMessage).toList());
		}
	}

	private static CheckResult run(String file, String... extensions) throws IOException {
		return VocabularyChecks.of(List.of(extensions)).cityJson().check(text("f040/" + file));
	}

	private static CheckResult run(ObjectNode city, String... extensions) {
		return VocabularyChecks.of(List.of(extensions)).cityJson().check(city.toString());
	}

	/**
	 * The evidence case extension, declaring the facets design 2.1 gives the evidence
	 * layer.
	 */
	static String evidence() throws IOException {
		return declare("f040/tessera-evidence.ext.json", Map.of(), List.of("object", "position", "shape"));
	}

	static String theatre() throws IOException {
		return declare("f040/tessera-theatre.ext.json", Map.of("theatre", "+theatre", "odeion", "+theatre"), null);
	}

	static String base() throws IOException {
		return declare("f040/tessera-base-roof.ext.json", Map.of(), List.of("footprint", "height", "width", "excavated",
				"material", "material_origin", "spolia", "ground", "roof"));
	}

	private static String declare(String path, Map<String, String> kinds, List<String> facets) throws IOException {
		ObjectNode extension = (ObjectNode) MAPPER.readTree(text(path));
		ObjectNode member = extension.putObject(ExtensionVocabulary.MEMBER);
		if (!kinds.isEmpty()) {
			ObjectNode kindNode = member.putObject("kinds");
			kinds.keySet()
				.stream()
				.sorted()
				.forEach((word) -> kindNode.putObject(word).put("kindObject", kinds.get(word)));
		}
		if (facets != null) {
			facets.forEach(member.putArray("facets")::add);
		}
		return extension.toString();
	}

	private static ObjectNode city(String file) throws IOException {
		return (ObjectNode) MAPPER.readTree(text("f040/" + file));
	}

	static String text(String path) throws IOException {
		try (InputStream in = VocabularyChecksTest.class.getResourceAsStream("/" + path)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

}
