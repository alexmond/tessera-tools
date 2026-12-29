package org.alexmond.tesseratools.tessera;

import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import tools.jackson.databind.JsonNode;

/**
 * The format rule {@value #MATERIAL_RULE}: wherever a material is named, its evidence is
 * documented or plausible and its basis is not empty; from format 0.6.0 also in each
 * layer of a {@code facing}.
 */
final class MaterialRules {

	private static final String MATERIAL_RULE = "material-evidence";

	private static final Set<String> MATERIAL_EVIDENCE = Set.of("documented", "plausible");

	private static final String MATERIAL = "material";

	private static final String EVIDENCE = "evidence";

	private static final String BASIS = "basis";

	private MaterialRules() {
	}

	/**
	 * Runs the rule on one object.
	 * @param a its attributes
	 * @param layers whether {@code facing} is a list of layers (format 0.6.0)
	 * @param say takes the rule and the message of a finding
	 */
	static void check(ModelRules.Attributes a, boolean layers, BiConsumer<String, String> say) {
		materials(a, say);
		if (layers) {
			coats(a, say);
		}
	}

	private static void materials(ModelRules.Attributes a, BiConsumer<String, String> say) {
		JsonNode material = a.get(MATERIAL);
		if (material != null && material.isString()) {
			named(MATERIAL, a.facet(MATERIAL), say);
		}
		JsonNode surfaces = a.get("material_surfaces");
		if (surfaces != null) {
			surfaces.properties().forEach((e) -> record("material_surfaces." + e.getKey(), e.getValue(), say));
		}
		JsonNode parts = a.get("material_parts");
		if (parts != null) {
			parts.properties().forEach((e) -> record("material_parts." + e.getKey(), e.getValue(), say));
		}
		JsonNode mix = a.get("material_mix");
		if (mix != null && mix.isArray()) {
			for (int i = 0; i < mix.size(); i++) {
				mixItem("material_mix[" + i + "]", mix.get(i), say);
			}
		}
	}

	/**
	 * The layers of every {@code facing} (format 0.6.0): of the whole object, in
	 * {@code material_surfaces}, and of a part.
	 */
	private static void coats(ModelRules.Attributes a, BiConsumer<String, String> say) {
		JsonNode surfaces = a.get("material_surfaces");
		if (surfaces != null) {
			layers("material_surfaces.facing", surfaces.path("facing"), say);
		}
		JsonNode parts = a.get("material_parts");
		if (parts != null) {
			for (Map.Entry<String, JsonNode> part : parts.properties()) {
				layers("material_parts." + part.getKey() + ".facing", part.getValue().path("facing"), say);
			}
		}
	}

	private static void layers(String where, JsonNode facing, BiConsumer<String, String> say) {
		if (!facing.isArray()) {
			return;
		}
		for (int i = 0; i < facing.size(); i++) {
			String at = where + "[" + i + "]";
			JsonNode layer = facing.get(i);
			JsonNode colour = layer.get("colour");
			record(at, layer, say);
			if (colour != null && colour.isObject()) {
				named(at + ".colour", colour.get("assessment"), say);
			}
			if (layer.path(MATERIAL).isNull()) {
				noCoat(at, layer, facing.size() == 1, say);
			}
		}
	}

	private static void noCoat(String at, JsonNode layer, boolean alone, BiConsumer<String, String> say) {
		String none = at + ": material null says there is no coat, ";
		if (!alone) {
			say.accept(MATERIAL_RULE, none + "so it stands alone in its list");
		}
		if (layer.has("colour")) {
			say.accept(MATERIAL_RULE, none + "so it has no colour");
		}
		if (ModelRules.empty(layer.path("assessment").get(BASIS))) {
			say.accept(MATERIAL_RULE, none + "and its basis, which says why, is missing or empty");
		}
	}

	private static void record(String where, JsonNode entry, BiConsumer<String, String> say) {
		if (entry != null && entry.path(MATERIAL).isString()) {
			named(where, entry.get("assessment"), say);
		}
	}

	private static void mixItem(String where, JsonNode item, BiConsumer<String, String> say) {
		if (item == null || !item.path(MATERIAL).isString()) {
			return;
		}
		JsonNode facet = item.get("assessment");
		JsonNode evidence = (facet != null) ? facet.get(EVIDENCE) : null;
		if (evidence != null && !MATERIAL_EVIDENCE.contains(evidence.asString(""))) {
			say.accept(MATERIAL_RULE,
					where + ": the material's evidence is " + evidence.asString("") + ", not documented or plausible");
		}
		if (facet == null || ModelRules.empty(facet.get(BASIS))) {
			say.accept(MATERIAL_RULE, where + ": the material's basis is missing or empty");
		}
	}

	private static void named(String where, JsonNode facet, BiConsumer<String, String> say) {
		String evidence = (facet != null) ? facet.path(EVIDENCE).asString(null) : null;
		if (evidence == null || !MATERIAL_EVIDENCE.contains(evidence)) {
			say.accept(MATERIAL_RULE, where + ": the material's evidence is "
					+ ((evidence != null) ? evidence : "missing") + ", not documented or plausible");
		}
		if (facet == null || ModelRules.empty(facet.get(BASIS))) {
			say.accept(MATERIAL_RULE, where + ": the material's basis is missing or empty");
		}
	}

}
