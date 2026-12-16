package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Walks a CityJSON file and checks each surface or solid. Attributes are not read.
 * Points, lines, and geometry templates are left for the schema check.
 */
final class CityGeometry {

	private static final Set<String> SKIPPED = Set.of("GeometryInstance", "MultiPoint", "MultiLineString");

	private CityGeometry() {
	}

	static void check(JsonNode city, GeometryTolerances tolerances, List<GeometryIssue> issues) {
		check(city, tolerances, issues, false);
	}

	/**
	 * With {@code closure}, only solids are read, and each shell is checked for closure
	 * alone: no ring, planarity, self-intersection or interior-shell checks.
	 */
	static void check(JsonNode city, GeometryTolerances tolerances, List<GeometryIssue> issues, boolean closure) {
		if (city == null || !city.isObject() || !"CityJSON".equals(text(city.get("type")))) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "Not a CityJSON object"));
			return;
		}
		double[][] xyz = vertices(city, issues);
		if (xyz == null) {
			return;
		}
		JsonNode objects = city.get("CityObjects");
		if (!(objects instanceof ObjectNode cityObjects)) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "Missing CityObjects"));
			return;
		}
		double eps = Math3.eps(xyz);
		cityObjects.properties()
			.forEach((entry) -> object(entry.getKey(), entry.getValue(), xyz, eps, tolerances, issues, closure));
	}

	private static void object(String id, JsonNode object, double[][] xyz, double eps, GeometryTolerances tolerances,
			List<GeometryIssue> issues, boolean closure) {
		JsonNode geometries = object.get("geometry");
		if (geometries == null) {
			return;
		}
		if (!geometries.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "geometry is not an array"));
			return;
		}
		for (int i = 0; i < geometries.size(); i++) {
			geometry(id, geometries.get(i), xyz, eps, tolerances, issues, i, closure);
		}
	}

	private static void geometry(String id, JsonNode geometry, double[][] xyz, double eps,
			GeometryTolerances tolerances, List<GeometryIssue> issues, int index, boolean closure) {
		if (geometry == null || !geometry.isObject()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "geometry is not an object"));
			return;
		}
		String type = text(geometry.get("type"));
		if (SKIPPED.contains(type) || (closure && type.endsWith("Surface"))) {
			return;
		}
		JsonNode boundaries = geometry.get("boundaries");
		String where = "geometry " + index;
		if (boundaries == null || !boundaries.isArray() || boundaries.isEmpty()) {
			issues.add(GeometryIssue.of(GeometryCode.EMPTY_PRIMITIVE, id, where + " is empty"));
			return;
		}
		switch (type) {
			case "MultiSurface" -> surface(id, boundaries, xyz, eps, tolerances, issues, where, false);
			case "CompositeSurface" -> surface(id, boundaries, xyz, eps, tolerances, issues, where, true);
			case "Solid" ->
				solid(id, readShells(boundaries, xyz.length, issues, id), xyz, eps, tolerances, issues, where, closure);
			case "MultiSolid" -> multi(id, boundaries, xyz, eps, tolerances, issues, where, false, closure);
			case "CompositeSolid" -> multi(id, boundaries, xyz, eps, tolerances, issues, where, true, closure);
			default -> issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "unsupported geometry " + type));
		}
	}

	private static void surface(String id, JsonNode boundaries, double[][] xyz, double eps,
			GeometryTolerances tolerances, List<GeometryIssue> issues, String where, boolean composite) {
		Face[] faces = readFaces(boundaries, xyz.length, issues, id);
		if (faces == null) {
			return;
		}
		Faces.check(faces, xyz, tolerances, eps, issues, id, where);
		if (composite) {
			Shells.check(faces, xyz, eps, false, 0, issues, id, where, true);
		}
	}

	private static void solid(String id, List<Face[]> shells, double[][] xyz, double eps, GeometryTolerances tolerances,
			List<GeometryIssue> issues, String where, boolean closure) {
		if (shells == null) {
			return;
		}
		if (shells.isEmpty()) {
			issues.add(GeometryIssue.of(GeometryCode.EMPTY_PRIMITIVE, id, where + " is empty"));
			return;
		}
		boolean[] manifold = new boolean[shells.size()];
		for (int i = 0; i < shells.size(); i++) {
			String shellWhere = where + " shell " + i;
			if (!closure) {
				Faces.check(shells.get(i), xyz, tolerances, eps, issues, id, shellWhere);
			}
			manifold[i] = Shells.check(shells.get(i), xyz, eps, true, i, issues, id, shellWhere, !closure);
		}
		if (!closure) {
			Shells.relate(shells, manifold, xyz, eps, issues, id);
		}
	}

	private static void multi(String id, JsonNode boundaries, double[][] xyz, double eps, GeometryTolerances tolerances,
			List<GeometryIssue> issues, String where, boolean composite, boolean closure) {
		List<List<Face[]>> solids = readSolids(boundaries, xyz.length, issues, id);
		if (solids == null) {
			return;
		}
		if (solids.isEmpty()) {
			issues.add(GeometryIssue.of(GeometryCode.EMPTY_PRIMITIVE, id, where + " is empty"));
			return;
		}
		for (int i = 0; i < solids.size(); i++) {
			solid(id, solids.get(i), xyz, eps, tolerances, issues, where + " solid " + i, closure);
		}
		if (composite && !closure) {
			Shells.duplicateSolids(solids, issues, id);
		}
	}

	private static double[][] vertices(JsonNode city, List<GeometryIssue> issues) {
		JsonNode vertices = city.get("vertices");
		if (vertices == null || !vertices.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "Missing vertices"));
			return null;
		}
		double[] scale = vector(city.path("transform").path("scale"), 1, issues, "scale");
		double[] translate = vector(city.path("transform").path("translate"), 0, issues, "translate");
		if (scale == null || translate == null) {
			return null;
		}
		double[][] xyz = new double[vertices.size()][];
		for (int i = 0; i < vertices.size(); i++) {
			JsonNode vertex = vertices.get(i);
			if (vertex == null || !vertex.isArray() || vertex.size() < 3 || !vertex.get(0).isNumber()
					|| !vertex.get(1).isNumber() || !vertex.get(2).isNumber()) {
				issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "vertex " + i + " is not a point"));
				return null;
			}
			xyz[i] = new double[] { vertex.get(0).asDouble() * scale[0] + translate[0],
					vertex.get(1).asDouble() * scale[1] + translate[1],
					vertex.get(2).asDouble() * scale[2] + translate[2] };
		}
		return xyz;
	}

	private static double[] vector(JsonNode node, double fallback, List<GeometryIssue> issues, String name) {
		if (node == null || node.isMissingNode() || node.isNull()) {
			return new double[] { fallback, fallback, fallback };
		}
		if (!node.isArray() || node.size() != 3) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "transform " + name + " must have 3 numbers"));
			return null;
		}
		double[] value = new double[3];
		for (int i = 0; i < 3; i++) {
			value[i] = node.get(i).asDouble();
			if (name.equals("scale") && value[i] == 0) {
				issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "transform scale is 0"));
				return null;
			}
		}
		return value;
	}

	private static List<List<Face[]>> readSolids(JsonNode node, int count, List<GeometryIssue> issues, String id) {
		List<List<Face[]>> solids = new ArrayList<>();
		for (JsonNode solid : node) {
			List<Face[]> shells = readShells(solid, count, issues, id);
			if (shells == null) {
				return null;
			}
			solids.add(shells);
		}
		return solids;
	}

	private static List<Face[]> readShells(JsonNode node, int count, List<GeometryIssue> issues, String id) {
		if (node == null || !node.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "boundaries are not an array"));
			return null;
		}
		List<Face[]> shells = new ArrayList<>();
		for (JsonNode shell : node) {
			Face[] faces = readFaces(shell, count, issues, id);
			if (faces == null) {
				return null;
			}
			shells.add(faces);
		}
		return shells;
	}

	private static Face[] readFaces(JsonNode node, int count, List<GeometryIssue> issues, String id) {
		if (node == null || !node.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "boundaries are not an array"));
			return null;
		}
		List<Face> faces = new ArrayList<>();
		for (JsonNode surface : node) {
			Face face = readFace(surface, count, issues, id);
			if (face == null) {
				return null;
			}
			faces.add(face);
		}
		return faces.toArray(Face[]::new);
	}

	private static Face readFace(JsonNode node, int count, List<GeometryIssue> issues, String id) {
		if (node == null || !node.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "a surface is not an array of rings"));
			return null;
		}
		int[][] rings = new int[node.size()][];
		for (int i = 0; i < node.size(); i++) {
			rings[i] = readRing(node.get(i), count, issues, id);
			if (rings[i] == null) {
				return null;
			}
		}
		return new Face(rings);
	}

	private static int[] readRing(JsonNode node, int count, List<GeometryIssue> issues, String id) {
		if (node == null || !node.isArray()) {
			issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "a ring is not an array of indexes"));
			return null;
		}
		int[] ring = new int[node.size()];
		for (int i = 0; i < node.size(); i++) {
			Integer index = index(node.get(i));
			if (index == null || index < 0 || index >= count) {
				issues.add(GeometryIssue.of(GeometryCode.INVALID_INPUT, id, "vertex index is out of range"));
				return null;
			}
			ring[i] = index;
		}
		return ring;
	}

	private static Integer index(JsonNode node) {
		if (node == null || !node.isNumber()) {
			return null;
		}
		double value = node.asDouble();
		if (!Double.isFinite(value) || value != Math.rint(value) || value > Integer.MAX_VALUE
				|| value < Integer.MIN_VALUE) {
			return null;
		}
		return (int) value;
	}

	private static String text(JsonNode node) {
		return (node != null && node.isString()) ? node.asString() : "";
	}

}
