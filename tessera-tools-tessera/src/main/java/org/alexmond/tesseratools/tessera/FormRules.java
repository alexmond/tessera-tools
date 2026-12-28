package org.alexmond.tesseratools.tessera;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * The rules of format 0.6.0 on the forms of a building and what links them:
 * {@code replaces}, {@code built_after}, {@code drawn_with}, {@code name} and the ground
 * in pieces, from the core's published rules ({@code rules.json}, class format). All but
 * {@value #NAMES} run on a main CityJSON file only: a publication copy may hold a part of
 * the objects, so an id can rightly be missing there. A value of the wrong type is
 * skipped: the JSON Schema reports it.
 *
 * <p>
 * Words: a <em>form</em> has an id {@code <building>~<word>}; a <em>shape</em> is an
 * object with {@code drawn_with}, made by the program that built the model to go with
 * other objects, and has no dates. Which thing is drawn in which year is the core's rule
 * and is not tested here; two shapes of one piece must exclude each other by their lists.
 */
final class FormRules {

	/**
	 * An id in {@code replaces} or {@code built_after} that cannot stand there.
	 */
	static final String IDS = "order-ids";

	/**
	 * An order that goes round in a ring.
	 */
	static final String RING = "order-ring";

	/**
	 * An order that the windows of years cannot hold.
	 */
	static final String DATES = "order-dates";

	/**
	 * Forms of one building with different names.
	 */
	static final String NAMES = "form-names";

	/**
	 * An id in {@code drawn_with} that cannot stand there.
	 */
	static final String DRAWN_IDS = "drawn-with-ids";

	/**
	 * An object that stands in the file beside its own shapes.
	 */
	static final String BESIDE = "shape-beside-plain";

	/**
	 * Two shapes of one object that do not exclude each other.
	 */
	static final String EXCLUDE = "shapes-exclude";

	/**
	 * The ground: one object, or one object and its pieces.
	 */
	static final String GROUND = "one-ground";

	private static final String REPLACES = "replaces";

	private static final String BUILT_AFTER = "built_after";

	private static final List<String> LINKS = List.of(REPLACES, BUILT_AFTER);

	private static final String DRAWN_WITH = "drawn_with";

	private static final String WITH = "with";

	private static final String WITHOUT = "without";

	private static final String VERSION_OF = "version_of";

	private static final String VALID_FROM = "valid_from";

	private static final String VALID_TO = "valid_to";

	private static final String TERRAIN = "TINRelief";

	private static final String EARLIEST = "earliest";

	private static final String LATEST = "latest";

	private static final String GROUP = "CityObjectGroup";

	private static final char SEPARATOR = '~';

	private static final Pattern PIECE = Pattern.compile("terrain-[^~]+~[^~]+");

	private final JsonNode objects;

	private final List<RuleFinding> out;

	/**
	 * Per object, the ids its links name that can stand there.
	 */
	private final Map<String, Map<String, List<String>>> links = new LinkedHashMap<>();

	private FormRules(JsonNode objects, List<RuleFinding> out) {
		this.objects = objects;
		this.out = out;
	}

	/**
	 * Runs the rules on a main CityJSON file.
	 * @param city the CityJSON document
	 * @param out where the findings go
	 */
	static void check(JsonNode city, List<RuleFinding> out) {
		FormRules rules = new FormRules(city.path("CityObjects"), out);
		Map<String, List<String>> forms = new LinkedHashMap<>();
		Map<String, List<String>> shapes = new LinkedHashMap<>();
		for (String id : rules.objects.propertyNames()) {
			String building = rules.text(id, VERSION_OF);
			if (building != null) {
				(rules.isShape(id) ? shapes : forms).computeIfAbsent(building, (key) -> new ArrayList<>()).add(id);
			}
			rules.links(id);
			rules.shape(id);
		}
		rules.rings(forms);

		shapes.forEach(rules::shapesOfOnePiece);
		rules.terrain();
	}

	private void say(String rule, String id, String message) {
		this.out.add(new RuleFinding(rule, id, message));
	}

	private void links(String id) {
		Set<String> seen = new LinkedHashSet<>();
		for (String link : LINKS) {
			for (String other : new LinkedHashSet<>(ids(attribute(id, link)))) {
				String problem = seen.add(other) ? linkProblem(id, link, other) : "which is in replaces too";
				if (problem != null) {
					say(IDS, id, link + " names " + other + ", " + problem);
				}
				else {
					this.links.computeIfAbsent(id, (key) -> new LinkedHashMap<>())
						.computeIfAbsent(link, (key) -> new ArrayList<>())
						.add(other);
					dates(id, link, other);
				}
			}
		}
	}

	/**
	 * Why an id cannot stand in a link of this object, or null when it can.
	 */
	private String linkProblem(String id, String link, String other) {
		if (other.equals(id)) {
			return "which is the object itself";
		}
		String problem = notWhole(other);
		if (problem == null && isShape(other)) {
			return "a shape made to go with other objects: it has no years of its own";
		}
		if (problem == null && BUILT_AFTER.equals(link) && building(other).equals(building(id))) {
			return "another form of the same building: two forms never stand together";
		}
		if (problem == null && REPLACES.equals(link) && undated(other)) {
			return "which has no dates and so stands in every year";
		}
		return problem;
	}

	/**
	 * Why an id names no whole object of the file, or null when it does.
	 */
	private String notWhole(String id) {
		if (!this.objects.has(id)) {
			List<String> forms = new ArrayList<>();
			for (String name : this.objects.propertyNames()) {
				if (name.startsWith(id + SEPARATOR)) {
					forms.add(name);
				}
			}
			return forms.isEmpty() ? "which is not in the file"
					: "which has several forms: name the one it means (" + String.join(", ", forms) + ")";
		}
		String type = type(id);
		boolean ground = TERRAIN.equals(type) && !isShape(id) && undated(id);
		return (!isTopLevel(id) || GROUP.equals(type) || ground)
				? "which is a part, the ground or a group: name a whole object" : null;
	}

	/**
	 * An error only when the windows cannot fit at all; a year that is not written is not
	 * compared.
	 */
	private void dates(String id, String link, String other) {
		Long began = year(id, VALID_FROM, LATEST);
		boolean replaced = REPLACES.equals(link);
		Long first = year(other, replaced ? VALID_TO : VALID_FROM, EARLIEST);
		if (began != null && first != null && began < first) {
			say(DATES, id,
					link + " names " + other + ", but this began in " + began + " at the latest and " + other
							+ (replaced ? " ended in " + first + " at the earliest"
									: " began in " + first + " at the earliest"));
		}
	}

	/**
	 * The two links and the order of the forms of one building, together, have no ring.
	 * Each ring is reported once.
	 */
	private void rings(Map<String, List<String>> forms) {
		Map<String, Set<String>> after = new LinkedHashMap<>();
		Map<String, Set<String>> replaced = new LinkedHashMap<>();
		this.links.forEach((id, named) -> named.forEach((link, others) -> {
			after.computeIfAbsent(id, (key) -> new LinkedHashSet<>()).addAll(others);
			if (REPLACES.equals(link)) {
				replaced.computeIfAbsent(id, (key) -> new LinkedHashSet<>()).addAll(others);
			}
		}));
		if (after.isEmpty()) {
			return;
		}
		for (List<String> ids : forms.values()) {
			List<String> ordered = inOrder(ids, replaced);
			for (int i = 1; i < ordered.size(); i++) {
				after.computeIfAbsent(ordered.get(i), (key) -> new LinkedHashSet<>()).add(ordered.get(i - 1));
			}
		}
		Set<String> told = new LinkedHashSet<>();
		for (String id : after.keySet()) {
			Set<String> before = reach(after, id);
			if (before.contains(id) && !told.contains(id)) {
				Set<String> ring = new TreeSet<>();
				before.stream().filter((other) -> reach(after, other).contains(id)).forEach(ring::add);
				told.addAll(ring);
				say(RING, id, "replaces, built_after and the order of the forms go round in a ring: "
						+ String.join(", ", ring));
			}
		}
	}

	/**
	 * The forms of one building, first form first: what {@code replaces} says, else by
	 * {@code valid_from.latest} (not written: last), {@code earliest} (not written:
	 * first) and the id.
	 */
	private List<String> inOrder(List<String> ids, Map<String, Set<String>> replaced) {
		List<String> left = new ArrayList<>(ids);
		left.sort(Comparator.<String>comparingLong((id) -> orElse(year(id, VALID_FROM, LATEST), Long.MAX_VALUE))
			.thenComparingLong((id) -> orElse(year(id, VALID_FROM, EARLIEST), Long.MIN_VALUE))
			.thenComparing(Comparator.naturalOrder()));
		List<String> ordered = new ArrayList<>();
		while (!left.isEmpty()) {
			String next = left.stream().filter((id) -> {
				Set<String> before = reach(replaced, id);
				return left.stream().noneMatch((other) -> !other.equals(id) && before.contains(other));
			}).findFirst().orElse(left.get(0));
			left.remove(next);
			ordered.add(next);
		}
		return ordered;
	}

	private static long orElse(Long year, long missing) {
		return (year != null) ? year : missing;
	}

	/**
	 * Every id reached over the edges; the start itself only when there is a ring.
	 */
	private static Set<String> reach(Map<String, Set<String>> edges, String start) {
		Set<String> reached = new LinkedHashSet<>();
		Deque<String> next = new ArrayDeque<>(edges.getOrDefault(start, Set.of()));
		while (!next.isEmpty()) {
			String id = next.remove();
			if (reached.add(id)) {
				next.addAll(edges.getOrDefault(id, Set.of()));
			}
		}
		return reached;
	}

	/**
	 * The names of the forms of each building, on any file. A form without a name is not
	 * compared.
	 * @param attributes object id to its attributes, with or without {@code +} names
	 * @param out where the findings go
	 */
	static void names(Map<String, JsonNode> attributes, List<RuleFinding> out) {
		Map<String, String> firsts = new LinkedHashMap<>();
		attributes.forEach((id, own) -> {
			String building = string(either(own, VERSION_OF));
			String name = string(either(own, "name"));
			if (building == null || name == null || id.indexOf(SEPARATOR) < 0 || either(own, VALID_FROM) == null) {
				return;
			}
			String first = firsts.putIfAbsent(building, id);
			String known = (first != null) ? string(either(attributes.get(first), "name")) : name;
			if (!name.equals(known)) {
				out.add(new RuleFinding(NAMES, id,
						"the name is '" + name + "', but " + first + ", a form of the same building, has '" + known
								+ "'; what sets a form apart goes in version_name"));
			}
		});
	}

	private static JsonNode either(JsonNode attributes, String name) {
		JsonNode value = attributes.get(name);
		return (value != null) ? value : attributes.get("+" + name);
	}

	private void shape(String id) {
		if (!isShape(id)) {
			return;
		}
		Set<String> with = new LinkedHashSet<>(drawn(id, WITH));
		Set<String> without = new LinkedHashSet<>(drawn(id, WITHOUT));
		if (with.isEmpty() && without.isEmpty()) {
			say(DRAWN_IDS, id, "drawn_with names no object: with and without are both empty");
		}
		for (String other : with) {
			sayNamed(id, WITH, other,
					without.contains(other) ? "which is in without too" : shapeProblem(id, WITH, other));
		}
		without.removeAll(with);
		for (String other : without) {
			sayNamed(id, WITHOUT, other, shapeProblem(id, WITHOUT, other));
		}
	}

	private void sayNamed(String id, String list, String other, String problem) {
		if (problem != null) {
			say(DRAWN_IDS, id, "drawn_with." + list + " names " + other + ", " + problem);
		}
	}

	/**
	 * Why an id cannot stand in a list of this shape, or null when it can.
	 */
	private String shapeProblem(String id, String list, String other) {
		String problem = notWhole(other);
		if (problem != null) {
			return problem;
		}
		if (isShape(other)) {
			return "which is a shape itself";
		}
		if (undated(other)) {
			return "which has no dates and so stands in every year";
		}
		if (TERRAIN.equals(type(other)) && (WITH.equals(list) || !building(other).equals(building(id)))) {
			return "a piece of the ground: one stands in without only, for a shape of the same place";
		}
		return null;
	}

	/**
	 * The plain object does not stand beside its shapes, and any two shapes exclude each
	 * other: some id stands in {@code with} of the one and in {@code without} of the
	 * other.
	 */
	private void shapesOfOnePiece(String piece, List<String> ids) {
		if (this.objects.has(piece) && !ids.contains(piece)) {
			say(BESIDE, piece,
					"the object stands beside its own shapes (" + String.join(", ", ids) + "), so it is there twice");
		}
		for (int i = 0; i < ids.size(); i++) {
			for (int j = 0; j < i; j++) {
				String one = ids.get(j);
				String two = ids.get(i);
				if (!excludes(one, two) && !excludes(two, one)) {
					say(EXCLUDE, two, one + " is a shape of the same object, and no id stands in with of the one and in"
							+ " without of the other, so both can be drawn at once");
				}
			}
		}
	}

	private boolean excludes(String one, String two) {
		List<String> without = drawn(two, WITHOUT);
		return drawn(one, WITH).stream().anyMatch(without::contains);
	}

	/**
	 * At most one terrain has a plain id, and a piece ({@code ~}) needs it. A file with
	 * no terrain is fine.
	 */
	private void terrain() {
		List<String> whole = new ArrayList<>();
		List<String> pieces = new ArrayList<>();
		for (String id : this.objects.propertyNames()) {
			if ("terrain".equals(text(id, "kind"))) {
				((id.indexOf(SEPARATOR) < 0) ? whole : pieces).add(id);
			}
		}
		for (String id : whole.subList(Math.min(1, whole.size()), whole.size())) {
			say(GROUND, id, "the file has another ground for all years already, " + whole.get(0)
					+ "; a piece of the ground has an id terrain-<place>~<word>");
		}
		if (whole.isEmpty() && !pieces.isEmpty()) {
			say(GROUND, pieces.get(0), "a piece of the ground, but the file has no ground for all years");
		}
		for (String id : pieces) {
			if (!PIECE.matcher(id).matches()) {
				say(GROUND, id, "a piece of the ground has an id terrain-<place>~<word>");
			}
		}
	}

	private boolean isTopLevel(String id) {
		for (JsonNode parent : this.objects.path(id).path("parents")) {
			if (!GROUP.equals(type(parent.asString("")))) {
				return false;
			}
		}
		return true;
	}

	private boolean isShape(String id) {
		return attribute(id, DRAWN_WITH) != null;
	}

	private boolean undated(String id) {
		return attribute(id, VERSION_OF) == null || attribute(id, VALID_FROM) == null
				|| attribute(id, VALID_TO) == null;
	}

	private String type(String id) {
		return this.objects.path(id).path("type").asString("");
	}

	private JsonNode attribute(String id, String name) {
		return this.objects.path(id).path("attributes").get(name);
	}

	private String text(String id, String name) {
		return string(attribute(id, name));
	}

	private static String string(JsonNode value) {
		return (value != null && value.isString()) ? value.asString() : null;
	}

	private Long year(String id, String window, String end) {
		JsonNode dates = attribute(id, window);
		JsonNode year = (dates != null) ? dates.get(end) : null;
		return (year != null && year.isIntegralNumber()) ? year.asLong() : null;
	}

	private List<String> drawn(String id, String list) {
		return ids(attribute(id, DRAWN_WITH).get(list));
	}

	private static List<String> ids(JsonNode list) {
		List<String> ids = new ArrayList<>();
		if (list != null && list.isArray()) {
			for (JsonNode id : list) {
				if (id.isString() && !id.asString().isEmpty()) {
					ids.add(id.asString());
				}
			}
		}
		return ids;
	}

	/**
	 * What an object is a form of: its {@code version_of}, else its own id before the
	 * {@code ~}.
	 */
	private String building(String id) {
		String building = text(id, VERSION_OF);
		int separator = id.indexOf(SEPARATOR);
		return (building != null) ? building : (separator < 0) ? id : id.substring(0, separator);
	}

}
