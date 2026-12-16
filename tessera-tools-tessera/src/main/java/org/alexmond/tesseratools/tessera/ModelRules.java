package org.alexmond.tesseratools.tessera;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * The format rules of the Tessera model 0.3.0 that read attributes, from the core's
 * published rules ({@code rules.json}, class format). Each finding's rule is the rule's
 * id. A rule reads only what it names and skips a value of the wrong type: the JSON
 * Schema reports that. Attribute names are read with or without {@code +}, so a
 * publication copy reads as its main file does.
 */
public final class ModelRules {

	/**
	 * The ids of the rules {@link #check} runs, in the order of the published rules.
	 */
	public static final List<String> IDS = List.of("ground-setting-basis", "ground-cut-buried", "pillar-section",
			"terrain-ground-evidence", "height-decimals", "material-evidence", "material-mix-shares", "solid-roles",
			"sources-resolve", "dating-window-order", "version-window-order", "version-of-id");

	/**
	 * The profile rules ({@code --profile tessera-quality}), not run.
	 */
	public static final List<String> PROFILE = List.of("no-float", "no-buried-top", "water-below-rim",
			"road-above-ground", "road-ceiling", "ground-depth-limit", "excavated-coverage", "cavea-record-evidence");

	private static final Set<String> SETTING_KINDS = Set.of("temple", "treasury", "stoa", "theatre", "stadium",
			"exedra");

	private static final List<String> CUT_KINDS = List.of("temple", "treasury", "stoa", "theatre", "stadium", "exedra",
			"platform");

	private static final Set<String> BED_KINDS = Set.of("theatre", "stadium");

	private static final Set<String> GROUND_EVIDENCE = Set.of("measured", "documented", "plausible", "hypothesis");

	private static final Set<String> MATERIAL_EVIDENCE = Set.of("documented", "plausible");

	private static final Set<String> WINDOWS = Set.of("dating", "material_dating", "valid_from", "valid_to");

	private static final Pattern S_ID = Pattern.compile("^S\\d+[a-z]?$");

	private static final Pattern HYPOTHESIS = Pattern.compile("^hypothesis\\b");

	private static final double DEPTH = 0.05;

	private static final double SHARE_SUM = 0.01;

	private static final String BASIS = "basis";

	private static final String EVIDENCE = "evidence";

	private static final String GROUND = "ground";

	private static final String MATERIAL = "material";

	private static final String KIND = "kind";

	private static final String EARLIEST = "earliest";

	private static final String LATEST = "latest";

	private final Map<String, Integer> decimals;

	/**
	 * Rules with the decimals table of {@code format.json}.
	 * @param decimals field name to the most decimals of its value; a dotted name is a
	 * field of a kind object
	 */
	public ModelRules(Map<String, Integer> decimals) {
		this.decimals = Map.copyOf(decimals);
	}

	/**
	 * Runs the rules on a CityJSON file.
	 * @param city the CityJSON document
	 * @return the findings, in object order
	 */
	public List<RuleFinding> check(JsonNode city) {
		List<RuleFinding> out = new ArrayList<>();
		JsonNode register = city.get("+sources");
		Map<String, Attributes> objects = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> entry : city.path("CityObjects").properties()) {
			JsonNode object = entry.getValue();
			objects.put(entry.getKey(), new Attributes(object.path("attributes")));
		}
		pillarSection(objects, out);
		for (Map.Entry<String, JsonNode> entry : city.path("CityObjects").properties()) {
			String id = entry.getKey();
			JsonNode object = entry.getValue();
			Attributes a = objects.get(id);
			BiConsumer<String, String> say = (rule, message) -> out.add(new RuleFinding(rule, id, message));
			groundSettingBasis(a, say);
			groundCutBuried(a, say);
			if ("TINRelief".equals(object.path("type").asString(""))) {
				terrainGroundEvidence(a, say);
			}
			heightDecimals(a, say);
			materialEvidence(a, say);
			materialMixShares(a, say);
			solidRoles(object, a, say);
			sourcesResolve(a, register, say);
			windows("", a.node, say);
			versionWindowOrder(a, say);
			versionOfId(id, a, say);
		}
		return out;
	}

	private static void groundSettingBasis(Attributes a, BiConsumer<String, String> say) {
		String kind = a.text(KIND);
		JsonNode setting = a.facet("ground_setting");
		if ("platform".equals(kind)) {
			if (setting != null) {
				say.accept("ground-setting-basis", "a platform carries no assessment.ground_setting");
			}
			return;
		}
		if (kind == null || !SETTING_KINDS.contains(kind) || a.kindObject(kind).get(GROUND) == null) {
			return;
		}
		JsonNode basis = (setting != null) ? setting.get(BASIS) : null;
		if (basis == null || !basis.isString()) {
			say.accept("ground-setting-basis", kind + ".ground is set but assessment.ground_setting.basis is missing");
		}
		else if (!HYPOTHESIS.matcher(basis.asString()).find()) {
			say.accept("ground-setting-basis",
					"assessment.ground_setting.basis does not start with the word hypothesis");
		}
	}

	private static void groundCutBuried(Attributes a, BiConsumer<String, String> say) {
		String kind = a.text(KIND);
		JsonNode buried = a.get("buried_by_design");
		if (kind == null || !CUT_KINDS.contains(kind) || buried != null && buried.isBoolean() && buried.asBoolean()) {
			return;
		}
		JsonNode own = a.kindObject(kind);
		JsonNode cut = own.get("cut_depth_m");
		if (cut != null && cut.isNumber() && cut.asDouble() > DEPTH) {
			say.accept("ground-cut-buried",
					kind + ".cut_depth_m is " + cut.asString() + ", deeper than 0.05 m, without buried_by_design");
		}
		JsonNode depth = own.get("ground_depth_m");
		if (BED_KINDS.contains(kind) && "bed".equals(own.path(GROUND).asString("")) && depth != null && depth.isNumber()
				&& depth.asDouble() > DEPTH) {
			say.accept("ground-cut-buried", kind + ".ground_depth_m of a bed is " + depth.asString()
					+ ", more than 0.05 m, without buried_by_design");
		}
	}

	private static void pillarSection(Map<String, Attributes> objects, List<RuleFinding> out) {
		boolean any = objects.values()
			.stream()
			.anyMatch((a) -> "pillar".equals(a.text(KIND)) && a.get("section") != null);
		for (Map.Entry<String, Attributes> entry : objects.entrySet()) {
			Attributes a = entry.getValue();
			if (!"pillar".equals(a.text(KIND))) {
				continue;
			}
			String section = a.text("section");
			if (section == null) {
				if (any) {
					out.add(new RuleFinding("pillar-section", entry.getKey(),
							"another pillar carries section, this one does not"));
				}
			}
			else if (("square".equals(section) || "octagonal".equals(section))
					&& empty(a.facetField("section", BASIS))) {
				out.add(new RuleFinding("pillar-section", entry.getKey(),
						"a " + section + " pillar has no assessment.section.basis"));
			}
		}
	}

	private static void terrainGroundEvidence(Attributes a, BiConsumer<String, String> say) {
		JsonNode ground = a.facet(GROUND);
		if (ground == null) {
			say.accept("terrain-ground-evidence", "the TINRelief has no assessment.ground");
			return;
		}
		String sourceKind = ground.path("source_kind").asString(null);
		String evidence = ground.path(EVIDENCE).asString(null);
		if (sourceKind == null) {
			say.accept("terrain-ground-evidence", "assessment.ground.source_kind is missing");
		}
		if (evidence == null || !GROUND_EVIDENCE.contains(evidence)) {
			say.accept("terrain-ground-evidence",
					"assessment.ground.evidence is not measured, documented, plausible or hypothesis");
		}
		else if ("modern_surface".equals(sourceKind) && !"plausible".equals(evidence)
				&& !"hypothesis".equals(evidence)) {
			say.accept("terrain-ground-evidence",
					"with source_kind modern_surface the evidence is plausible or hypothesis, not " + evidence);
		}
		if (empty(ground.get(BASIS))) {
			say.accept("terrain-ground-evidence", "assessment.ground.basis is missing or empty");
		}
	}

	private void heightDecimals(Attributes a, BiConsumer<String, String> say) {
		for (Map.Entry<String, Integer> entry : this.decimals.entrySet()) {
			String field = entry.getKey();
			int dot = field.indexOf('.');
			JsonNode value = (dot < 0) ? a.get(field)
					: a.kindObject(field.substring(0, dot)).get(field.substring(dot + 1));
			if (value == null || !value.isNumber()) {
				continue;
			}
			int scale = Math.max(0, new BigDecimal(value.asString()).stripTrailingZeros().scale());
			if (scale > entry.getValue()) {
				say.accept("height-decimals", field + " is " + value.asString() + ": " + scale
						+ " decimals, format.json allows " + entry.getValue());
			}
		}
	}

	private static void materialEvidence(Attributes a, BiConsumer<String, String> say) {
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
				record("material_mix[" + i + "]", mix.get(i), say);
			}
		}
	}

	private static void record(String where, JsonNode entry, BiConsumer<String, String> say) {
		if (entry != null && entry.path(MATERIAL).isString()) {
			named(where, entry.get("assessment"), say);
		}
	}

	private static void named(String where, JsonNode facet, BiConsumer<String, String> say) {
		String evidence = (facet != null) ? facet.path(EVIDENCE).asString(null) : null;
		if (evidence == null || !MATERIAL_EVIDENCE.contains(evidence)) {
			say.accept("material-evidence", where + ": the material's evidence is "
					+ ((evidence != null) ? evidence : "missing") + ", not documented or plausible");
		}
		if (facet == null || empty(facet.get(BASIS))) {
			say.accept("material-evidence", where + ": the material's basis is missing or empty");
		}
	}

	private static void materialMixShares(Attributes a, BiConsumer<String, String> say) {
		JsonNode mix = a.get("material_mix");
		if (mix == null || !mix.isArray() || mix.isEmpty()) {
			return;
		}
		int given = 0;
		double sum = 0;
		for (JsonNode item : mix) {
			JsonNode share = item.get("share");
			if (share != null && !share.isNull()) {
				given++;
				if (!share.isNumber()) {
					say.accept("material-mix-shares", "material_mix: a share is not a number");
					return;
				}
				sum += share.asDouble();
			}
		}
		if (given != 0 && given != mix.size()) {
			say.accept("material-mix-shares",
					"material_mix: " + given + " of " + mix.size() + " shares are given; give all or none");
		}
		else if (given != 0 && Math.abs(sum - 1) > SHARE_SUM) {
			say.accept("material-mix-shares", "material_mix: the shares add up to " + sum + ", not 1");
		}
	}

	private static void solidRoles(JsonNode object, Attributes a, BiConsumer<String, String> say) {
		JsonNode roles = a.get("solid_roles");
		if (roles == null) {
			if (a.get("material_parts") != null) {
				say.accept("solid-roles", "material_parts without solid_roles");
			}
			return;
		}
		if (!roles.isArray()) {
			return;
		}
		for (JsonNode geometry : object.path("geometry")) {
			String type = geometry.path("type").asString("");
			int solids;
			if ("Solid".equals(type)) {
				solids = 1;
			}
			else if ("MultiSolid".equals(type) || "CompositeSolid".equals(type)) {
				solids = geometry.path("boundaries").size();
			}
			else {
				continue;
			}
			if (roles.size() != solids) {
				say.accept("solid-roles", "solid_roles has " + roles.size() + " entries, the " + type + " has " + solids
						+ ((solids == 1) ? " solid" : " solids"));
			}
		}
	}

	private static void sourcesResolve(Attributes a, JsonNode register, BiConsumer<String, String> say) {
		List<String> cited = new ArrayList<>();
		citations(a.node, false, cited);
		for (String id : cited) {
			if (register == null || !register.isObject() || !register.has(id)) {
				say.accept("sources-resolve", id + " is cited but is not in the register +sources");
			}
		}
	}

	/**
	 * The S ids under every member named {@code sources}, at any depth.
	 */
	private static void citations(JsonNode node, boolean inSources, List<String> out) {
		if (node == null) {
			return;
		}
		if (node.isObject()) {
			if (inSources) {
				String id = node.path("id").asString(null);
				if (id != null && S_ID.matcher(id).matches() && !out.contains(id)) {
					out.add(id);
				}
				return;
			}
			for (Map.Entry<String, JsonNode> member : node.properties()) {
				String name = bare(member.getKey());
				citations(member.getValue(), "sources".equals(name), out);
			}
		}
		else if (node.isArray()) {
			for (JsonNode item : node) {
				if (inSources && item.isString()) {
					String id = item.asString();
					if (S_ID.matcher(id).matches() && !out.contains(id)) {
						out.add(id);
					}
				}
				else {
					citations(item, inSources, out);
				}
			}
		}
	}

	/**
	 * Every window of years (dating, material_dating, valid_from, valid_to) at any depth.
	 */
	private static void windows(String path, JsonNode node, BiConsumer<String, String> say) {
		if (node.isObject()) {
			for (Map.Entry<String, JsonNode> member : node.properties()) {
				String name = bare(member.getKey());
				String at = path.isEmpty() ? name : path + "." + name;
				JsonNode value = member.getValue();
				if (WINDOWS.contains(name) && value.isObject()) {
					JsonNode earliest = value.get(EARLIEST);
					JsonNode latest = value.get(LATEST);
					if (earliest != null && latest != null && earliest.isIntegralNumber() && latest.isIntegralNumber()
							&& earliest.asLong() > latest.asLong()) {
						say.accept("dating-window-order",
								at + ": earliest " + earliest.asLong() + " is after latest " + latest.asLong());
					}
				}
				windows(at, value, say);
			}
		}
		else if (node.isArray()) {
			for (int i = 0; i < node.size(); i++) {
				windows(path + "[" + i + "]", node.get(i), say);
			}
		}
	}

	private static void versionWindowOrder(Attributes a, BiConsumer<String, String> say) {
		JsonNode from = a.get("valid_from");
		JsonNode to = a.get("valid_to");
		if (from == null || to == null) {
			return;
		}
		JsonNode begins = from.get(EARLIEST);
		JsonNode ends = to.get(LATEST);
		if (begins != null && ends != null && begins.isIntegralNumber() && ends.isIntegralNumber()
				&& begins.asLong() > ends.asLong()) {
			say.accept("version-window-order",
					"valid_from.earliest " + begins.asLong() + " is after valid_to.latest " + ends.asLong());
		}
	}

	private static void versionOfId(String id, Attributes a, BiConsumer<String, String> say) {
		String site = a.text("version_of");
		if (site == null) {
			return;
		}
		boolean ok = id.equals(site) || id.startsWith(site + "~") && id.length() > site.length() + 1;
		if (!ok) {
			say.accept("version-of-id", "the id is neither " + site + " nor " + site + "~<version>");
		}
	}

	private static boolean empty(JsonNode value) {
		return value == null || !value.isString() || value.asString().isBlank();
	}

	private static String bare(String name) {
		return name.startsWith("+") ? name.substring(1) : name;
	}

	/**
	 * One object's attributes, read with or without {@code +}.
	 */
	private static final class Attributes {

		private final JsonNode node;

		private Attributes(JsonNode node) {
			this.node = node.isObject() ? node : tools.jackson.databind.node.MissingNode.getInstance();
		}

		JsonNode get(String name) {
			JsonNode value = this.node.get(name);
			return (value != null) ? value : this.node.get("+" + name);
		}

		String text(String name) {
			JsonNode value = get(name);
			return (value != null && value.isString()) ? value.asString() : null;
		}

		JsonNode kindObject(String kind) {
			JsonNode value = get(kind);
			return (value != null && value.isObject()) ? value : tools.jackson.databind.node.MissingNode.getInstance();
		}

		JsonNode facet(String name) {
			JsonNode assessment = get("assessment");
			JsonNode facet = (assessment != null) ? assessment.get(name) : null;
			return (facet != null && facet.isObject()) ? facet : null;
		}

		JsonNode facetField(String facet, String field) {
			JsonNode value = facet(facet);
			return (value != null) ? value.get(field) : null;
		}

	}

}
