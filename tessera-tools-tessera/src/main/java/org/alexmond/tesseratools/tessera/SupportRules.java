package org.alexmond.tesseratools.tessera;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleConsumer;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.operation.union.UnaryUnionOp;
import tools.jackson.databind.JsonNode;

/**
 * The format rules that read geometry: {@code rests-on-support} and
 * {@code within-support}, from the core's published rules ({@code rules.json}, class
 * format). They run on a main CityJSON file only: a publication copy's coordinates are in
 * another reference system. A vertex is read in the file's real coordinates, vertex times
 * {@code transform.scale} plus {@code transform.translate} (as it is when the file has no
 * transform), and heights are compared in IEEE double precision. {@code rests_on} is one
 * id up to format 0.4.0 and a list of ids from 0.5.0; in a list, an object with
 * {@code parents} rests on the nearest height of each support, any other on its highest.
 */
final class SupportRules {

	private static final double GAP = 0.05;

	private static final String RESTS_ON = "rests-on-support";

	private static final String WITHIN = "within-support";

	private static final double SHARE = 0.999;

	private static final double MIN_AREA = 0.000001;

	private static final GeometryFactory FACTORY = new GeometryFactory();

	private final JsonNode objects;

	private final JsonNode vertices;

	private final double[] scale = new double[3];

	private final double[] translate = new double[3];

	private SupportRules(JsonNode city) {
		this.objects = city.path("CityObjects");
		this.vertices = city.path("vertices");
		JsonNode transform = city.path("transform");
		for (int axis = 0; axis < 3; axis++) {
			this.scale[axis] = transform.path("scale").path(axis).asDouble(1);
			this.translate[axis] = transform.path("translate").path(axis).asDouble(0);
		}
	}

	/**
	 * Runs the rules on a main CityJSON file.
	 * @param city the CityJSON document
	 * @param out where the findings go
	 */
	static void check(JsonNode city, List<RuleFinding> out) {
		SupportRules rules = new SupportRules(city);
		for (Map.Entry<String, JsonNode> entry : rules.objects.properties()) {
			rules.restsOn(entry.getKey(), entry.getValue(), out);
			rules.within(entry.getKey(), entry.getValue(), out);
		}
	}

	private void restsOn(String id, JsonNode object, List<RuleFinding> out) {
		JsonNode named = object.path("attributes").path("rests_on");
		if (!hasGeometry(object)) {
			return;
		}
		if (named.isArray()) {
			// Format 0.5.0: a list of ids, and a part of a building may have it.
			boolean part = !object.path("parents").isEmpty();
			Set<String> supports = new LinkedHashSet<>();
			named.forEach((item) -> supports.add(text(item)));
			supports.forEach((support) -> restsOn(id, object, support, part, out));
		}
		else {
			restsOn(id, object, text(named), false, out);
		}
	}

	private void restsOn(String id, JsonNode object, String support, boolean part, List<RuleFinding> out) {
		if (support == null || support.isEmpty()) {
			return;
		}
		JsonNode other = this.objects.get(support);
		if (other == null || !hasGeometry(other)) {
			out.add(new RuleFinding(RESTS_ON, id, "rests_on names " + support + ", which is no object with geometry"));
			return;
		}
		double lowest = heights(object, Double.POSITIVE_INFINITY, Math::min);
		double meets = part
				? heights(other, Double.NEGATIVE_INFINITY,
						(best, height) -> (Math.abs(lowest - height) < Math.abs(lowest - best)) ? height : best)
				: heights(other, Double.NEGATIVE_INFINITY, Math::max);
		double gap = lowest - meets;
		if (Math.abs(gap) > GAP) {
			out.add(new RuleFinding(RESTS_ON, id, "the lowest point is " + gap + " m from the "
					+ (part ? "nearest height of " : "highest point of ") + support + ", more than 0.05 m either way"));
		}
	}

	private void within(String id, JsonNode object, List<RuleFinding> out) {
		String support = text(object.path("attributes").get("within"));
		if (support == null || support.isEmpty() || !hasGeometry(object)) {
			return;
		}
		JsonNode other = this.objects.get(support);
		if (other == null || !hasGeometry(other)) {
			out.add(new RuleFinding(WITHIN, id, "within names " + support + ", which is no object with geometry"));
			return;
		}
		Geometry plan = plan(object);
		double area = plan.getArea();
		double share = (area > 0) ? plan.intersection(plan(other)).getArea() / area : 0;
		double base = heights(object, Double.POSITIVE_INFINITY, Math::min);
		double top = heights(other, Double.NEGATIVE_INFINITY, Math::max);
		if (share < SHARE) {
			out.add(new RuleFinding(WITHIN, id,
					share + " of the plan lies inside the plan of " + support + ", less than 0.999"));
		}
		else if (top - base < -GAP) {
			out.add(new RuleFinding(WITHIN, id,
					"the base is " + (base - top) + " m above the top of " + support + ", more than 0.05 m"));
		}
	}

	/**
	 * The union of the horizontal projections of the rings of an object's first geometry:
	 * a ring counts when it has at least 3 vertices and its projection is a valid polygon
	 * of more than 0.000001 m².
	 */
	private Geometry plan(JsonNode object) {
		List<Geometry> parts = new ArrayList<>();
		rings(object.path("geometry").path(0).path("boundaries"), parts);
		return parts.isEmpty() ? FACTORY.createPolygon() : UnaryUnionOp.union(parts);
	}

	private void rings(JsonNode node, List<Geometry> parts) {
		if (!node.isArray() || node.isEmpty()) {
			return;
		}
		if (!node.get(0).isIntegralNumber()) {
			node.forEach((item) -> rings(item, parts));
			return;
		}
		if (node.size() < 3) {
			return;
		}
		Coordinate[] points = new Coordinate[node.size() + 1];
		for (int i = 0; i < node.size(); i++) {
			JsonNode vertex = this.vertices.path(node.get(i).asInt());
			points[i] = new Coordinate(real(vertex, 0), real(vertex, 1));
		}
		points[node.size()] = points[0];
		Polygon ring = FACTORY.createPolygon(points);
		if (ring.isValid() && ring.getArea() > MIN_AREA) {
			parts.add(ring);
		}
	}

	private double real(JsonNode vertex, int axis) {
		return vertex.path(axis).asDouble() * this.scale[axis] + this.translate[axis];
	}

	/**
	 * The lowest or highest height of the vertices of an object's first geometry.
	 */
	private double heights(JsonNode object, double start, DoubleBinaryOperator pick) {
		double[] result = { start };
		eachVertex(object.path("geometry").path(0).path("boundaries"), (index) -> {
			JsonNode vertex = this.vertices.path((int) index);
			if (vertex.isArray() && vertex.size() > 2) {
				result[0] = pick.applyAsDouble(result[0], real(vertex, 2));
			}
		});
		return result[0];
	}

	private static void eachVertex(JsonNode node, DoubleConsumer each) {
		if (node.isArray()) {
			node.forEach((item) -> eachVertex(item, each));
		}
		else if (node.isIntegralNumber()) {
			each.accept(node.asInt());
		}
	}

	private static boolean hasGeometry(JsonNode object) {
		JsonNode geometry = object.path("geometry");
		return geometry.isArray() && !geometry.isEmpty();
	}

	private static String text(JsonNode node) {
		return (node != null && node.isString()) ? node.asString() : null;
	}

}
