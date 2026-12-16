package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.path.NodePath;

import org.alexmond.tesseratools.cjval.json.Jsons;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The rules of the Tessera format 0.3.0 that a JSON Schema or an extension cannot say. A
 * port of the core's {@code tessera.format.validator}; the rule ids (F1 to F7) are the
 * core's. Each map is object id to messages, in the order found; an empty map is clean.
 */
public final class FormatRules {

	private static final Pattern COMBINATOR = Pattern.compile("/(anyOf|oneOf)(?=/)");

	private static final String ROOT = "(root)";

	private static final String FALSE = "false";

	/**
	 * Numbers compare by value, so {@code 1} equals {@code 1.0} as in the core.
	 */
	private static final Comparator<JsonNode> SAME = (a, b) -> {
		if (a.isNumber() && b.isNumber()) {
			return a.decimalValue().compareTo(b.decimalValue());
		}
		return a.equals(b) ? 0 : 1;
	};

	private FormatRules() {
	}

	/**
	 * F1, F2: JSON Schema errors grouped by object: a CityJSON object id, a GeoJSON
	 * feature's {@code id} (else {@code feature N}), else the path.
	 * @param schema a compiled 0.3.0 encoding schema
	 * @param doc the document
	 * @return errors per object
	 */
	public static Map<String, List<String>> schemaErrors(Schema schema, JsonNode doc) {
		List<Error> errors = schema.validate(doc);
		Map<String, Set<String>> reasons = new LinkedHashMap<>();
		Map<String, Set<String>> extras = new LinkedHashMap<>();
		for (Error error : errors) {
			String key = combinatorKey(error);
			if (key != null) {
				reasons.computeIfAbsent(key, (k) -> new LinkedHashSet<>()).add(error.getMessage());
			}
			else if (extraKey(error) != null) {
				extras.computeIfAbsent(extraKey(error), (k) -> new LinkedHashSet<>()).add(extraName(error));
			}
		}
		Map<String, List<String>> out = new LinkedHashMap<>();
		Set<String> said = new HashSet<>();
		for (Error error : errors) {
			String key = combinatorKey(error);
			// A branch error is reported where its anyOf or oneOf is, as the core does.
			NodePath path = (key != null) ? combinatorLocation(error) : error.getInstanceLocation();
			if (key == null && FALSE.equals(error.getKeyword()) && path != null && path.getNameCount() > 0) {
				// A false schema refuses the member itself: the core's jsonschema reports
				// it
				// at the object that holds it (a plain root sources at (root)).
				path = path.getParent();
			}
			int n = (path != null) ? path.getNameCount() : 0;
			Object first = (n > 0) ? path.getElement(0) : null;
			String where;
			if ("CityObjects".equals(first) && n > 1) {
				where = String.valueOf(path.getElement(1));
			}
			else if ("features".equals(first) && n > 1 && path.getElement(1) instanceof Integer index) {
				where = featureName(doc.path("features").path(index), index);
			}
			else {
				where = (n > 0) ? join(path) : ROOT;
			}
			Object last = (n > 0) ? path.getElement(n - 1) : null;
			String prefix = (last instanceof String field) ? field + ": " : "";
			String extra = (key != null) ? null : extraKey(error);
			String message;
			if (extra != null) {
				if (!said.add(extra)) {
					continue;
				}
				// One message per object for its extra names, as the core's jsonschema
				// gives it; NetworkNT gives one per name.
				message = prefix + "additional properties are not allowed ("
						+ String.join(", ", extras.get(extra).stream().map((name) -> "'" + name + "'").toList())
						+ ((extras.get(extra).size() == 1) ? " was" : " were") + " unexpected)";
			}
			else if (key == null) {
				message = prefix + error.getMessage();
			}
			else if (said.add(key)) {
				// A failed anyOf or oneOf is one message, as the core's jsonschema gives
				// it; its branches' errors are the reasons, each said once.
				String which = key.endsWith("oneOf") ? "exactly one" : "any";
				message = prefix + "not valid under " + which + " of the given schemas ("
						+ String.join("; ", reasons.get(key)) + ")";
			}
			else {
				continue;
			}
			out.computeIfAbsent(where, (k) -> new ArrayList<>()).add(message);
		}
		return out;
	}

	/**
	 * The instance location and the schema path up to the outermost {@code anyOf} or
	 * {@code oneOf} this error is a branch of, or null when it is not under one.
	 */
	private static String combinatorKey(Error error) {
		String evaluation = String.valueOf(error.getEvaluationPath());
		Matcher matcher = COMBINATOR.matcher(evaluation);
		if (!matcher.find()) {
			return null;
		}
		return combinatorLocation(error) + " " + evaluation.substring(0, matcher.end());
	}

	/**
	 * For an {@code additionalProperties} or {@code unevaluatedProperties} error: its
	 * instance location and schema path, the same for every extra name of one object at
	 * one schema site. Null for any other keyword.
	 */
	private static String extraKey(Error error) {
		String keyword = error.getKeyword();
		if (!"additionalProperties".equals(keyword) && !"unevaluatedProperties".equals(keyword)) {
			return null;
		}
		return "extra " + error.getInstanceLocation() + " " + error.getEvaluationPath();
	}

	private static String extraName(Error error) {
		String name = error.getProperty();
		return (name != null) ? name : error.getMessage();
	}

	/**
	 * The instance location of the outermost {@code anyOf} or {@code oneOf} an error is a
	 * branch of: the error's own location, less one step for each keyword after the
	 * combinator that moves into the instance ({@code properties/X},
	 * {@code patternProperties/P}, {@code additionalProperties}, {@code items},
	 * {@code prefixItems/N}, {@code contains}). The last keyword is the one that failed;
	 * it reports at the instance it was given, so it is not counted.
	 */
	private static NodePath combinatorLocation(Error error) {
		String evaluation = String.valueOf(error.getEvaluationPath());
		Matcher matcher = COMBINATOR.matcher(evaluation);
		NodePath location = error.getInstanceLocation();
		if (!matcher.find() || location == null) {
			return location;
		}
		String[] steps = evaluation.substring(matcher.end() + 1).split("/");
		int up = 0;
		// steps[0] is the branch index; the last step is the failing keyword.
		for (int i = 1; i < steps.length - 1; i++) {
			switch (steps[i]) {
				case "properties", "patternProperties", "prefixItems" -> {
					up++;
					i++;
				}
				case "additionalProperties", "items", "contains", "unevaluatedProperties", "unevaluatedItems" -> up++;
				case "allOf", "anyOf", "oneOf", "dependentSchemas", "$defs" -> i++;
				default -> {
					// $ref, if, then, else, not: the same instance
				}
			}
		}
		for (int i = 0; i < up && location.getNameCount() > 0; i++) {
			location = location.getParent();
		}
		return location;
	}

	/**
	 * F5, plan twins: a corridor or an outline is checked as its source. The feature its
	 * link names must be in the same file and of a kind the twin copies; the twin, with
	 * its source's kind and without its link, must pass the same schema.
	 * @param schema the compiled GeoJSON schema
	 * @param doc the GeoJSON document
	 * @param twins twin kind to its link field and the kinds it copies
	 * @return errors per twin id
	 */
	public static Map<String, List<String>> twinErrors(Schema schema, JsonNode doc, Map<String, Twin> twins) {
		Map<String, List<String>> out = new LinkedHashMap<>();
		JsonNode features = doc.path("features");
		if (!features.isArray()) {
			return out;
		}
		Map<String, JsonNode> byId = new LinkedHashMap<>();
		for (JsonNode feature : features) {
			JsonNode id = feature.path("properties").get("id");
			if (id != null && id.isTextual()) {
				byId.put(id.asText(), feature);
			}
		}
		ObjectNode shell = Jsons.mapper().createObjectNode();
		doc.properties().forEach((member) -> {
			if (!"features".equals(member.getKey())) {
				shell.set(member.getKey(), member.getValue());
			}
		});
		for (int i = 0; i < features.size(); i++) {
			JsonNode feature = features.get(i);
			JsonNode properties = feature.path("properties");
			String kind = Jsons.text(properties, "kind");
			Twin twin = (kind != null) ? twins.get(kind) : null;
			if (twin == null) {
				continue;
			}
			JsonNode id = properties.get("id");
			String where = (id != null && !id.isNull()) ? text(id) : "feature " + i;
			JsonNode link = properties.get(twin.field());
			JsonNode source = (link != null && link.isTextual() && byId.containsKey(link.asText()))
					? byId.get(link.asText()).get("properties") : null;
			if (source == null || !source.isObject()) {
				add(out, where, twin.field() + ": " + repr(link) + " names no feature in this file (kind " + kind
						+ " is checked as its source)");
				continue;
			}
			String sourceKind = Jsons.text(source, "kind");
			if (sourceKind == null || !twin.kinds().contains(sourceKind)) {
				add(out, where, twin.field() + ": its source " + link.asText() + " is kind " + repr(source.get("kind"))
						+ "; kind " + kind + " copies only " + String.join(", ", twin.kinds()));
				continue;
			}
			ObjectNode asSource = ((ObjectNode) properties).deepCopy();
			asSource.remove(twin.field());
			asSource.put("kind", sourceKind);
			ObjectNode one = shell.deepCopy();
			ObjectNode copy = ((ObjectNode) feature).deepCopy();
			copy.set("properties", asSource);
			one.putArray("features").add(copy);
			String prefix = "as its source (" + sourceKind + " " + link.asText() + "): ";
			for (List<String> messages : schemaErrors(schema, one).values()) {
				for (String message : messages) {
					add(out, where, prefix + message);
				}
			}
		}
		return out;
	}

	/**
	 * F6: both files carry the stamp: GeoJSON root {@code tessera_format}, CityJSON
	 * {@code metadata.tessera_format}. The root member {@code +tessera_format} is the
	 * retired form; one stamp only.
	 * @param geo the GeoJSON document, or null
	 * @param city the CityJSON document
	 * @param want the stamp, {@code {name, version}}
	 * @return the problems
	 */
	public static List<String> stampProblems(JsonNode geo, JsonNode city, JsonNode want) {
		List<String> out = new ArrayList<>();
		if (geo != null) {
			JsonNode got = geo.get("tessera_format");
			if (!want.equals(got)) {
				out.add("GeoJSON root 'tessera_format' is " + repr(got) + ", the format stamps " + want + old(got));
			}
		}
		JsonNode root = city.get("+tessera_format");
		JsonNode metadata = city.path("metadata").isObject() ? city.path("metadata").get("tessera_format") : null;
		root = (root != null && !root.isNull()) ? root : null;
		metadata = (metadata != null && !metadata.isNull()) ? metadata : null;
		if (root != null && metadata != null) {
			out.add("CityJSON carries the stamp twice (root '+tessera_format' and metadata 'tessera_format'): one only");
		}
		else if (root == null && metadata == null) {
			out.add("CityJSON has no stamp (neither root '+tessera_format' nor metadata 'tessera_format'), the format "
					+ "stamps " + want);
		}
		else if (root != null) {
			out.add("CityJSON carries the stamp at root '+tessera_format', the retired form (extension 0.2.0): "
					+ "write it as metadata 'tessera_format'");
		}
		else if (!want.equals(metadata)) {
			out.add("CityJSON metadata 'tessera_format' is " + repr(metadata) + ", the format stamps " + want
					+ old(metadata));
		}
		return out;
	}

	/**
	 * F7: the {@code +} form of a main CityJSON file. Every attribute but CityJSON's own
	 * is prefixed, the root members are kept as they are (the register is
	 * {@code +sources} in the main file already), and {@code extensions} names the
	 * extensions given.
	 * @param city the main CityJSON document
	 * @param cityJsonOwn attribute names CityJSON itself defines
	 * @param extensions extension name to its {@code {url, version}}
	 * @return the copy
	 */
	public static ObjectNode plusCopy(JsonNode city, Set<String> cityJsonOwn, Map<String, JsonNode> extensions) {
		ObjectNode out = Jsons.mapper().createObjectNode();
		for (Map.Entry<String, JsonNode> member : city.properties()) {
			if (!"CityObjects".equals(member.getKey())) {
				out.set(member.getKey(), member.getValue().deepCopy());
			}
		}
		ObjectNode named = out.putObject("extensions");
		extensions.forEach((name, value) -> named.set(name, value.deepCopy()));
		ObjectNode objects = out.putObject("CityObjects");
		for (Map.Entry<String, JsonNode> entry : city.path("CityObjects").properties()) {
			ObjectNode object = (ObjectNode) entry.getValue().deepCopy();
			JsonNode attributes = object.get("attributes");
			if (attributes != null && attributes.isObject()) {
				ObjectNode plus = Jsons.mapper().createObjectNode();
				for (Map.Entry<String, JsonNode> attribute : attributes.properties()) {
					plus.set(plus(attribute.getKey(), cityJsonOwn), attribute.getValue());
				}
				object.set("attributes", plus);
			}
			objects.set(entry.getKey(), object);
		}
		return out;
	}

	/**
	 * The extensions a file uses: the first one always, any other when an object carries
	 * one of its attributes.
	 * @param city the CityJSON document
	 * @param fields extension name to the attribute names it declares, without {@code +},
	 * in order
	 * @return the names, in the order given
	 */
	public static List<String> extensionsUsed(JsonNode city, Map<String, Set<String>> fields) {
		Set<String> used = new TreeSet<>();
		for (JsonNode object : city.path("CityObjects")) {
			for (String name : object.path("attributes").propertyNames()) {
				used.add(name.startsWith("+") ? name.substring(1) : name);
			}
		}
		List<String> out = new ArrayList<>();
		int i = 0;
		for (Map.Entry<String, Set<String>> entry : fields.entrySet()) {
			if (i++ == 0 || entry.getValue().stream().anyMatch(used::contains)) {
				out.add(entry.getKey());
			}
		}
		return out;
	}

	/**
	 * F3: a {@code +} copy says what the main file says. Each object's attributes, with
	 * {@code +} removed, equal the main file's; the root members an extension declares
	 * (the register {@code +sources}) are the main file's, unchanged.
	 * @param main the main CityJSON document
	 * @param copy the publication copy
	 * @param rootNames the declared root members, as the extension names them
	 * @param cityJsonOwn attribute names CityJSON itself defines
	 * @return problems per object id, {@code (root)} for root members
	 */
	public static Map<String, List<String>> copyProblems(JsonNode main, JsonNode copy, Collection<String> rootNames,
			Set<String> cityJsonOwn) {
		Map<String, List<String>> out = new LinkedHashMap<>();
		JsonNode mainObjects = main.path("CityObjects");
		JsonNode copyObjects = copy.path("CityObjects");
		Set<String> either = new TreeSet<>();
		mainObjects.propertyNames().forEach(either::add);
		copyObjects.propertyNames().forEach(either::add);
		for (String id : either) {
			boolean inMain = mainObjects.has(id);
			if (inMain != copyObjects.has(id)) {
				add(out, id, inMain ? "in the main file only" : "in the copy only");
			}
		}
		for (String id : copyObjects.propertyNames()) {
			if (mainObjects.has(id)) {
				objectProblems(id, mainObjects.get(id), copyObjects.get(id), cityJsonOwn, out);
			}
		}
		for (String name : rootNames) {
			if (!same(copy.get(name), main.get(name))) {
				add(out, ROOT, name + ": the copy's root member differs from the main file's");
			}
		}
		return out;
	}

	private static void objectProblems(String id, JsonNode mainObject, JsonNode copyObject, Set<String> cityJsonOwn,
			Map<String, List<String>> out) {
		JsonNode got = copyObject.path("attributes");
		Set<String> bare = new TreeSet<>();
		Map<String, JsonNode> plain = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> attribute : got.properties()) {
			String name = attribute.getKey();
			if (!cityJsonOwn.contains(name) && !name.startsWith("+")) {
				bare.add(name);
			}
			plain.put(name.startsWith("+") ? name.substring(1) : name, attribute.getValue());
		}
		if (!bare.isEmpty()) {
			add(out, id, "attributes without '+': " + String.join(", ", bare));
		}
		JsonNode want = mainObject.path("attributes");
		Set<String> names = new TreeSet<>(plain.keySet());
		want.propertyNames().forEach(names::add);
		for (String name : names) {
			boolean inMain = want.has(name);
			boolean inCopy = plain.containsKey(name);
			if (inMain && inCopy && same(plain.get(name), want.get(name))) {
				continue;
			}
			String what = !inMain ? "not in the main file" : !inCopy ? "missing" : "differs from the main file";
			add(out, id, plus(name, cityJsonOwn) + ": " + what);
		}
	}

	private static boolean same(JsonNode a, JsonNode b) {
		if (a == null || b == null) {
			return a == null && b == null;
		}
		return a.equals(SAME, b);
	}

	private static String plus(String name, Set<String> cityJsonOwn) {
		return cityJsonOwn.contains(name) ? name : "+" + name;
	}

	private static String old(JsonNode got) {
		return (got != null && got.isObject() && got.has("format"))
				? " (the old stamp {format, modules}: the file was built before format 0.3.0; rebuild it)" : "";
	}

	private static void add(Map<String, List<String>> out, String where, String message) {
		out.computeIfAbsent(where, (k) -> new ArrayList<>()).add(message);
	}

	private static String join(NodePath path) {
		List<String> parts = new ArrayList<>();
		for (int i = 0; i < path.getNameCount(); i++) {
			parts.add(String.valueOf(path.getElement(i)));
		}
		return String.join("/", parts);
	}

	/**
	 * The name of a GeoJSON feature in a finding: its properties' {@code id}, or
	 * {@code feature N} (its index in {@code features}) when it has none.
	 * @param feature the feature
	 * @param index its index in {@code features}
	 * @return the name
	 */
	static String featureName(JsonNode feature, int index) {
		JsonNode id = feature.path("properties").get("id");
		return (id != null && !id.isNull()) ? text(id) : "feature " + index;
	}

	private static String text(JsonNode node) {
		return node.isTextual() ? node.asText() : node.toString();
	}

	private static String repr(JsonNode node) {
		return (node != null) ? node.toString() : "None";
	}

	/**
	 * A plan twin kind: the field that names its source and the kinds it copies.
	 *
	 * @param field the link field
	 * @param kinds the source kinds
	 */
	public record Twin(String field, List<String> kinds) {

		public Twin {
			kinds = List.copyOf(kinds);
		}

	}

}
