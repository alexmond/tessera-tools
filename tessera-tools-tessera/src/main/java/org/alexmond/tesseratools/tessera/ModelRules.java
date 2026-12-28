package org.alexmond.tesseratools.tessera;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * The format rules of the Tessera model 0.3.0, from the core's published rules
 * ({@code rules.json}, class format); the two that read geometry are in
 * {@link SupportRules} and run on a main CityJSON file only. Each finding's rule is the
 * rule's id. A rule reads only what it names and skips a value of the wrong type: the
 * JSON Schema reports that. Attribute names are read with or without {@code +}, so a
 * publication copy reads as its main file does.
 */
public final class ModelRules {

	/**
	 * A profile rule this library runs, only when asked to.
	 */
	public static final String EXCAVATED_COVERAGE = "excavated-coverage";

	/**
	 * A profile rule from format 0.4.0 on, run only when asked to. Its findings are
	 * warnings.
	 */
	public static final String PART_CERTAINTY = "part-certainty";

	/**
	 * A profile rule from format 0.6.0 on, run only when asked to: one warning for a
	 * CityJSON file, with the number of objects whose roof is not known.
	 */
	public static final String ROOF_NOT_KNOWN = "roof-not-known";

	/**
	 * The rules {@link #check} runs too from format 0.6.0 on: {@code form-names} on every
	 * file, the others on a main CityJSON file.
	 */
	public static final List<String> IDS_060 = List.of(FormRules.IDS, FormRules.RING, FormRules.DATES, FormRules.NAMES,
			FormRules.DRAWN_IDS, FormRules.BESIDE, FormRules.EXCLUDE, FormRules.GROUND);

	/**
	 * The ids of the rules {@link #check} runs, in the order of the published rules.
	 */
	public static final List<String> IDS = List.of("rests-on-support", "within-support", "ground-setting-basis",
			"ground-cut-buried", "pillar-section", "terrain-ground-evidence", "height-decimals", "material-evidence",
			"material-mix-shares", "solid-roles", "sources-resolve", "dating-window-order", "version-window-order",
			"version-of-id");

	/**
	 * The profile rules ({@code tessera-quality}) of format 0.3.0.
	 * {@link #check(JsonNode, boolean)} runs {@value #EXCAVATED_COVERAGE} when asked to;
	 * the others are not run. {@value #PART_CERTAINTY} came later.
	 */
	public static final List<String> PROFILE = List.of("no-float", "no-buried-top", "water-below-rim",
			"road-above-ground", "road-ceiling", "ground-depth-limit", EXCAVATED_COVERAGE, "cavea-record-evidence");

	private static final Set<String> SETTING_KINDS = Set.of("temple", "treasury", "stoa", "theatre", "stadium",
			"exedra");

	private static final List<String> CUT_KINDS = List.of("temple", "treasury", "stoa", "theatre", "stadium", "exedra",
			"platform");

	private static final Set<String> GROUND_EVIDENCE = Set.of("measured", "documented", "plausible", "hypothesis");

	private static final Set<String> WINDOWS = Set.of("dating", "material_dating", "valid_from", "valid_to");

	private static final Pattern S_ID = Pattern.compile("^S\\d+[a-z]?$");

	private static final Pattern EVIDENCE_WORD = Pattern.compile("^[a-z_]+");

	private static final String HYPOTHESIS = "hypothesis";

	private static final double DEPTH = 0.05;

	private static final double SHARE_SUM = 0.01;

	private static final double SAME_P = 1e-9;

	private static final String BASIS = "basis";

	private static final String EVIDENCE = "evidence";

	private static final String GROUND = "ground";

	private static final String KIND = "kind";

	private static final String EARLIEST = "earliest";

	private static final String LATEST = "latest";

	private static final String EXCAVATED = "excavated";

	private static final Set<String> EXCAVATED_WORDS = Set.of(EXCAVATED, "partly_excavated", "not_excavated");

	private static final Set<String> EXCAVATED_WORDS_050 = Set.of(EXCAVATED, "partly_excavated", "not_excavated",
			"unknown");

	/**
	 * Objects that have no {@code excavated} by the format's design: the ground, a storey
	 * (a grouping of rooms) and a group.
	 */
	private static final Set<String> NOT_DUG = Set.of("TINRelief", "BuildingStorey", "CityObjectGroup");

	private static final Set<String> WATER = Set.of("open_water", "stream");

	private final Map<String, Integer> decimals;

	private final boolean from040;

	private final boolean from050;

	private final boolean from060;

	/**
	 * Rules with the decimals table of {@code format.json}.
	 * @param decimals field name to the most decimals of its value; a dotted name is a
	 * field of a kind object
	 */
	public ModelRules(Map<String, Integer> decimals) {
		this(decimals, "0.3.0");
	}

	/**
	 * Rules for a format version.
	 * @param decimals as in {@link #ModelRules(Map)}
	 * @param version the version the format stamps, for example {@code 0.5.0}
	 */
	public ModelRules(Map<String, Integer> decimals, String version) {
		this.decimals = Map.copyOf(decimals);
		this.from040 = atLeast(version, 4);
		this.from050 = atLeast(version, 5);
		this.from060 = atLeast(version, 6);
	}

	/**
	 * The profile rules a run leaves out, for its list of what is not checked.
	 * @param quality whether the profile was asked for
	 * @return the rule ids
	 */
	List<String> notRun(boolean quality) {
		if (quality) {
			return PROFILE.stream().filter((rule) -> !EXCAVATED_COVERAGE.equals(rule)).toList();
		}
		List<String> out = new ArrayList<>(PROFILE);
		if (this.from040) {
			out.add(PART_CERTAINTY);
		}
		if (this.from060) {
			out.add(ROOF_NOT_KNOWN);
		}
		return out;
	}

	/**
	 * Whether a format version is 0.{@code minor} or later. One that is not numbers is
	 * not.
	 */
	static boolean atLeast(String version, int minor) {
		String[] parts = version.split("\\.");
		if (parts.length < 2) {
			return false;
		}
		try {
			return Integer.parseInt(parts[0]) > 0 || Integer.parseInt(parts[1]) >= minor;
		}
		catch (NumberFormatException ex) {
			return false;
		}
	}

	/**
	 * Runs the rules on a CityJSON file (a main file or a publication copy) or on a
	 * GeoJSON file. In a GeoJSON file an object is a feature, its attributes are its
	 * properties, its id is their {@code id}, and the register is the root
	 * {@code sources}; the rules on the terrain and on solids do not run there.
	 * @param doc the CityJSON or GeoJSON document
	 * @return the findings, in object order
	 */
	public List<RuleFinding> check(JsonNode doc) {
		return check(doc, false);
	}

	/**
	 * As {@link #check(JsonNode)}, and with {@code quality} the rules
	 * {@value #EXCAVATED_COVERAGE} and {@value #PART_CERTAINTY} of the optional profile
	 * {@code tessera-quality} too. The second reads {@code parents}, so it does not run
	 * on a GeoJSON file.
	 * @param doc the CityJSON or GeoJSON document
	 * @param quality whether to run the profile rules
	 * @return the findings, in object order
	 */
	public List<RuleFinding> check(JsonNode doc, boolean quality) {
		List<RuleFinding> out = new ArrayList<>();
		boolean geojson = "FeatureCollection".equals(doc.path("type").asString(""));
		String registerName = geojson ? "sources" : "+sources";
		JsonNode register = doc.get(registerName);
		Map<String, JsonNode> shapes = new LinkedHashMap<>();
		Map<String, Attributes> objects = new LinkedHashMap<>();
		if (geojson) {
			JsonNode features = doc.path("features");
			for (int i = 0; i < features.size(); i++) {
				JsonNode feature = features.get(i);
				objects.put(FormatRules.featureName(feature, i), new Attributes(feature.path("properties")));
			}
		}
		else {
			for (Map.Entry<String, JsonNode> entry : doc.path("CityObjects").properties()) {
				shapes.put(entry.getKey(), entry.getValue());
				objects.put(entry.getKey(), new Attributes(entry.getValue().path("attributes")));
			}
		}
		boolean plus = shapes.values()
			.stream()
			.anyMatch(
					(object) -> object.path("attributes").propertyNames().stream().anyMatch((n) -> n.startsWith("+")));
		if (!geojson && !plus) {
			SupportRules.check(doc, out);
			if (this.from060) {
				FormRules.check(doc, out);
			}
		}
		if (this.from060) {
			Map<String, JsonNode> attributes = new LinkedHashMap<>();
			objects.forEach((id, a) -> attributes.put(id, a.node));
			FormRules.names(attributes, out);
		}
		pillarSection(objects, out);
		for (Map.Entry<String, Attributes> entry : objects.entrySet()) {
			String id = entry.getKey();
			Attributes a = entry.getValue();
			BiConsumer<String, String> say = (rule, message) -> out.add(new RuleFinding(rule, id, message));
			groundSettingBasis(a, say);
			groundCutBuried(a, say);
			JsonNode object = shapes.get(id);
			if (object != null && "TINRelief".equals(object.path("type").asString(""))) {
				terrainGroundEvidence(a, say);
			}
			heightDecimals(a, say);
			MaterialRules.check(a, this.from060, say);
			materialMixShares(a, say);
			if (!geojson) {
				solidRoles(object, a, say);
			}
			sourcesResolve(a, register, registerName, say);
			windows("", a.node, say);
			versionWindowOrder(a, say);
			versionOfId(id, a, say);
		}
		if (quality) {
			excavatedCoverage(objects, shapes, out);
			if (this.from040) {
				partCertainty(objects, shapes, out);
			}
			if (this.from060 && !geojson) {
				roofNotKnown(objects, out);
			}
		}
		return out;
	}

	/**
	 * A part's {@code assessment.object.p} is not above that of any object it is part of.
	 */
	private static void partCertainty(Map<String, Attributes> objects, Map<String, JsonNode> shapes,
			List<RuleFinding> out) {
		for (String id : shapes.keySet()) {
			JsonNode own = certainty(objects.get(id));
			if (own == null) {
				continue;
			}
			String host = null;
			JsonNode lowest = null;
			for (String above : above(id, shapes)) {
				JsonNode p = certainty(objects.get(above));
				if (p != null && (lowest == null || p.asDouble() < lowest.asDouble())) {
					host = above;
					lowest = p;
				}
			}
			if (lowest != null && own.asDouble() > lowest.asDouble() + SAME_P) {
				out.add(new RuleFinding(PART_CERTAINTY, id, "assessment.object.p " + own.asString() + " is above "
						+ lowest.asString() + ", the p of " + host));
			}
		}
	}

	private static JsonNode certainty(Attributes a) {
		JsonNode p = a.facetField("object", "p");
		return (p != null && p.isNumber()) ? p : null;
	}

	/**
	 * Every object reached through {@code parents}, nearest first. A group is not one of
	 * them, and the way does not go on through it.
	 */
	private static List<String> above(String id, Map<String, JsonNode> shapes) {
		List<String> out = new ArrayList<>();
		Set<String> seen = new HashSet<>(Set.of(id));
		Deque<String> next = new ArrayDeque<>(seen);
		while (!next.isEmpty()) {
			for (JsonNode parent : shapes.get(next.remove()).path("parents")) {
				String name = parent.asString("");
				JsonNode object = shapes.get(name);
				if (object != null && !"CityObjectGroup".equals(object.path("type").asString("")) && seen.add(name)) {
					out.add(name);
					next.add(name);
				}
			}
		}
		return out;
	}

	private void excavatedCoverage(Map<String, Attributes> objects, Map<String, JsonNode> shapes,
			List<RuleFinding> out) {
		Map<String, Attributes> tested = new LinkedHashMap<>(objects);
		tested.keySet()
			.removeIf((id) -> shapes.containsKey(id) && NOT_DUG.contains(shapes.get(id).path("type").asString("")));
		if (tested.values().stream().allMatch((a) -> a.get(EXCAVATED) == null)) {
			return;
		}
		Set<String> words = this.from050 ? EXCAVATED_WORDS_050 : EXCAVATED_WORDS;
		tested.forEach((id, a) -> {
			JsonNode value = a.get(EXCAVATED);
			String kind = a.text(KIND);
			if (value == null) {
				if (!this.from050 || kind == null || !WATER.contains(kind)) {
					out.add(new RuleFinding(EXCAVATED_COVERAGE, id,
							"excavated is missing, while other objects have it"));
				}
				return;
			}
			if (!words.contains(value.asString(""))) {
				out.add(new RuleFinding(EXCAVATED_COVERAGE, id,
						"excavated is not " + (this.from050 ? "excavated, partly_excavated, not_excavated or unknown"
								: "excavated, partly_excavated or not_excavated")));
			}
			if (empty(a.facetField(EXCAVATED, BASIS))) {
				out.add(new RuleFinding(EXCAVATED_COVERAGE, id, "assessment.excavated.basis is missing or empty"));
			}
		});
	}

	/**
	 * How many objects say that their roof is not known, in one finding for the file.
	 */
	private static void roofNotKnown(Map<String, Attributes> objects, List<RuleFinding> out) {
		int form = 0;
		int any = 0;
		for (Attributes a : objects.values()) {
			String roof = a.text("roof");
			if ("roofed_form_unknown".equals(roof)) {
				form++;
			}
			else if ("unknown_if_roofed".equals(roof)) {
				any++;
			}
		}
		if (form + any > 0) {
			out.add(new RuleFinding(ROOF_NOT_KNOWN, "",
					"the form of the roof is not known for " + form
							+ " object(s) (roofed_form_unknown), and whether there was a roof for " + any
							+ " object(s) (unknown_if_roofed)"));
		}
	}

	private static void groundSettingBasis(Attributes a, BiConsumer<String, String> say) {
		String kind = a.text(KIND);
		JsonNode setting = a.facet("ground_setting");
		// A platform has no ground basis: a ground_setting it carries is not tested.
		if (kind == null || !SETTING_KINDS.contains(kind) || empty(a.kindObject(kind).get(GROUND))) {
			return;
		}
		JsonNode basis = (setting != null) ? setting.get(BASIS) : null;
		if (basis == null || !basis.isString()) {
			say.accept("ground-setting-basis", kind + ".ground is set but assessment.ground_setting.basis is missing");
		}
		else if (!basis.asString().startsWith(HYPOTHESIS)) {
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
		String ground = own.path(GROUND).asString("");
		if (!"cut".equals(ground) && !"bed".equals(ground)) {
			// Another setting (level, terrace) is not tested here.
			return;
		}
		// The depth is cut_depth_m or ground_depth_m, whatever the setting; with both,
		// the larger.
		String field = null;
		double deepest = 0;
		for (String name : List.of("cut_depth_m", "ground_depth_m")) {
			JsonNode depth = own.get(name);
			if (depth != null && depth.isNumber() && (field == null || depth.asDouble() > deepest)) {
				field = name;
				deepest = depth.asDouble();
			}
		}
		if (field != null && deepest > DEPTH) {
			say.accept("ground-cut-buried", "a " + ground + " with " + kind + "." + field + " "
					+ own.get(field).asString() + ", deeper than 0.05 m, without buried_by_design true");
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
		String evidence = word(ground.get(EVIDENCE));
		if (empty(ground.get("source_kind"))) {
			say.accept("terrain-ground-evidence", "assessment.ground.source_kind is missing or empty");
		}
		if (evidence == null || !GROUND_EVIDENCE.contains(evidence)) {
			say.accept("terrain-ground-evidence",
					"assessment.ground.evidence is not measured, documented, plausible or hypothesis");
		}
		else if ("modern_surface".equals(sourceKind) && !"plausible".equals(evidence) && !HYPOTHESIS.equals(evidence)) {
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

	private void solidRoles(JsonNode object, Attributes a, BiConsumer<String, String> say) {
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
		if (this.from060) {
			partsWithoutSolid(a.get("material_parts"), roles, say);
		}
		JsonNode geometry = object.path("geometry").path(0);
		if (geometry.isMissingNode()) {
			return;
		}
		String type = geometry.path("type").asString("");
		boolean several = "MultiSolid".equals(type) || (this.from060 && "CompositeSolid".equals(type));
		int solids = several ? geometry.path("boundaries").size() : 1;
		if (roles.size() != solids) {
			say.accept("solid-roles", "solid_roles has " + roles.size() + " entries, the first geometry (" + type
					+ ") has " + solids + ((solids == 1) ? " solid" : " solids"));
		}
	}

	private static void partsWithoutSolid(JsonNode parts, JsonNode roles, BiConsumer<String, String> say) {
		if (parts == null || !parts.isObject()) {
			return;
		}
		Set<String> drawn = new HashSet<>();
		roles.forEach((role) -> drawn.add(role.asString("")));
		parts.propertyNames()
			.stream()
			.filter((part) -> !drawn.contains(part))
			.forEach((part) -> say.accept("solid-roles",
					"material_parts names " + part + ", but no entry of solid_roles does"));
	}

	private static void sourcesResolve(Attributes a, JsonNode register, String registerName,
			BiConsumer<String, String> say) {
		List<String> cited = new ArrayList<>();
		citations(a.node, false, cited);
		for (String id : cited) {
			if (register == null || !register.isObject() || !register.has(id)) {
				say.accept("sources-resolve", id + " is cited but is not in the register " + registerName);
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
		int tilde = id.indexOf('~');
		String own = (tilde < 0) ? id : id.substring(0, tilde);
		if (!own.equals(site)) {
			say.accept("version-of-id", "the site's id " + own + " (the id before its first ~) is not " + site);
		}
	}

	/**
	 * The word an evidence text begins with, or null.
	 */
	private static String word(JsonNode value) {
		if (value == null || !value.isString()) {
			return null;
		}
		java.util.regex.Matcher matcher = EVIDENCE_WORD.matcher(value.asString());
		return matcher.find() ? matcher.group() : null;
	}

	static boolean empty(JsonNode value) {
		return value == null || !value.isString() || value.asString().isBlank();
	}

	private static String bare(String name) {
		return name.startsWith("+") ? name.substring(1) : name;
	}

	/**
	 * One object's attributes, read with or without {@code +}.
	 */
	static final class Attributes {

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
