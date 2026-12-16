package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;

/**
 * The CityJSON tree rule of format 0.3.0 (F4: the core's K2 and K7), a port of the core's
 * {@code tessera.format.tree}. Each object's type is checked against its kind, the
 * parent's type, a group mate for an outside mosaic, and a passage's parent kind. The
 * kinds come from the {@code tree} block of {@code format.json}; the messages are the
 * core's.
 */
final class FormatTree {

	static final String GROUP = "CityObjectGroup";

	static final String STOREY = "BuildingStorey";

	private static final String BY_PARENT = "by_parent";

	private final Map<String, Kind> kinds;

	private FormatTree(Map<String, Kind> kinds) {
		this.kinds = kinds;
	}

	/**
	 * Reads the {@code tree} block: kind name to {@code cityjson_type},
	 * {@code parent_types}, {@code group_with} and {@code parent_kinds}.
	 * @param block the block
	 * @return the rule
	 */
	static FormatTree of(JsonNode block) {
		Map<String, Kind> kinds = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> entry : block.properties()) {
			JsonNode kind = entry.getValue();
			kinds.put(entry.getKey(),
					new Kind(kind.path("cityjson_type").asString(""), lists(kind.path("parent_types")),
							lists(kind.path("group_with")), strings(kind.path("parent_kinds"))));
		}
		return new FormatTree(kinds);
	}

	/**
	 * K2 and K7 on a finished tree.
	 * @param city the CityJSON document
	 * @return one message per break, in object order; empty when every object keeps the
	 * rules
	 */
	List<String> problems(JsonNode city) {
		JsonNode co = city.path("CityObjects");
		List<String> out = new ArrayList<>();
		for (Map.Entry<String, JsonNode> entry : co.properties()) {
			String oid = entry.getKey();
			JsonNode o = entry.getValue();
			String kn = kindOf(o);
			Kind k = (kn != null) ? this.kinds.get(kn) : null;
			if (k == null || k.cityjsonType().isEmpty()) {
				continue;
			}
			String t = o.path("type").asString("");
			String host = hostOf(co, oid);
			String direct = null;
			for (String p : parents(o)) {
				if (!GROUP.equals(typeOf(co, p))) {
					direct = p;
					break;
				}
			}
			String ptype = (direct != null) ? typeOf(co, direct) : null;
			if (BY_PARENT.equals(k.cityjsonType())) {
				byParent(co, oid, o, kn, k, t, ptype, out);
			}
			else if (!t.equals(k.cityjsonType())) {
				out.add(oid + ": kind " + kn + " is " + k.cityjsonType() + ", not " + t);
			}
			else if (!k.parentKinds().isEmpty()) {
				String hk = (host != null) ? kindOf(co.path(host)) : null;
				if (!k.parentKinds().contains(hk)) {
					out.add(oid + ": a " + kn + " is a part of a " + String.join(" or ", k.parentKinds()) + ", not of "
							+ ((host != null) ? host : "nothing") + " (kind " + ((hk != null) ? hk : "None") + ")");
				}
			}
		}
		return out;
	}

	private static void byParent(JsonNode co, String oid, JsonNode o, String kn, Kind k, String t, String ptype,
			List<String> out) {
		Map<String, List<String>> pts = k.parentTypes();
		if (!pts.containsKey(t)) {
			out.add(oid + ": kind " + kn + " is " + String.join(" or ", pts.keySet()) + ", not " + t);
			return;
		}
		List<String> allowed = pts.get(t);
		if (!allowed.isEmpty() && !allowed.contains(ptype)) {
			out.add(oid + ": a " + t + " of kind " + kn + " is a part of a " + String.join(" or ", allowed)
					+ ", not of " + ((ptype != null) ? ptype : "nothing"));
		}
		else if (allowed.isEmpty() && ptype != null) {
			out.add(oid + ": a " + t + " of kind " + kn + " stands alone (or in a group), not under a " + ptype);
		}
		else if (!k.groupWith().getOrDefault(t, List.of()).isEmpty()) {
			List<String> wanted = k.groupWith().get(t);
			boolean mate = false;
			for (String g : parents(o)) {
				for (JsonNode child : co.path(g).path("children")) {
					if (wanted.contains(typeOf(co, child.asString("")))) {
						mate = true;
					}
				}
			}
			if (!mate) {
				out.add(oid + ": an outside " + kn + " is in one group with its " + String.join(" or ", wanted));
			}
		}
	}

	/**
	 * Top-level: no parents, or only CityObjectGroup parents.
	 */
	static boolean topLevel(JsonNode co, JsonNode o) {
		for (String p : parents(o)) {
			if (!GROUP.equals(typeOf(co, p))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The object an object is a part of, or null for a top-level one: its first parent
	 * that is not a group, climbing over a BuildingStorey to its building.
	 */
	static String hostOf(JsonNode co, String oid) {
		JsonNode o = co.path(oid);
		if (topLevel(co, o)) {
			return null;
		}
		String p = null;
		for (String parent : parents(o)) {
			if (!GROUP.equals(typeOf(co, parent))) {
				p = parent;
				break;
			}
		}
		Set<String> seen = new HashSet<>();
		while (STOREY.equals(typeOf(co, p)) && !parents(co.path(p)).isEmpty() && seen.add(p)) {
			p = parents(co.path(p)).get(0);
		}
		return p;
	}

	private static String kindOf(JsonNode o) {
		JsonNode kind = o.path("attributes").path("kind");
		return kind.isString() ? kind.asString() : null;
	}

	private static String typeOf(JsonNode co, String id) {
		if (id == null) {
			return null;
		}
		JsonNode type = co.path(id).path("type");
		return type.isString() ? type.asString() : null;
	}

	private static List<String> parents(JsonNode o) {
		List<String> out = new ArrayList<>();
		o.path("parents").forEach((p) -> out.add(p.asString("")));
		return out;
	}

	private static List<String> strings(JsonNode array) {
		List<String> out = new ArrayList<>();
		array.forEach((value) -> out.add(value.asString("")));
		// not List.copyOf: its contains(null) throws, and a missing parent type or host
		// kind is null
		return Collections.unmodifiableList(out);
	}

	private static Map<String, List<String>> lists(JsonNode object) {
		Map<String, List<String>> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> entry : object.properties()) {
			out.put(entry.getKey(), strings(entry.getValue()));
		}
		return out;
	}

	/**
	 * One kind's tree rule.
	 *
	 * @param cityjsonType one CityJSON type, or {@code by_parent}
	 * @param parentTypes for {@code by_parent}: type to the parent types it may have
	 * (empty: it stands alone)
	 * @param groupWith type to the types one of its group mates must have
	 * @param parentKinds the kinds its host may have
	 */
	record Kind(String cityjsonType, Map<String, List<String>> parentTypes, Map<String, List<String>> groupWith,
			List<String> parentKinds) {
	}

}
