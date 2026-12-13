package org.alexmond.tesseratools.cjval.check;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.alexmond.tesseratools.cjval.json.Jsons;

/**
 * Texture indexes exist, and the value rings follow the boundary rings.
 */
public final class TextureCheck {

	private TextureCheck() {
	}

	public static List<String> check(JsonNode city) {
		List<String> errors = new ArrayList<>();
		ObjectNode appearance = Jsons.object(city, "appearance");
		int maxTexture = length(Jsons.array(appearance, "textures"));
		int maxVertex = length(Jsons.array(appearance, "vertices-texture"));
		ObjectNode objects = Jsons.object(city, "CityObjects");
		if (objects == null) {
			return errors;
		}
		objects.properties()
			.forEach((entry) -> oneObject(entry.getKey(), entry.getValue(), maxTexture, maxVertex, errors));
		return errors;
	}

	private static void oneObject(String id, JsonNode object, int maxTexture, int maxVertex, List<String> errors) {
		ArrayNode geometries = Jsons.array(object, "geometry");
		if (geometries == null) {
			return;
		}
		int index = 0;
		for (JsonNode geometry : geometries) {
			if (geometry.get("texture") != null) {
				oneGeometry(id, index, geometry, maxTexture, maxVertex, errors);
			}
			index++;
		}
	}

	private static void oneGeometry(String id, int geom, JsonNode geometry, int maxTexture, int maxVertex,
			List<String> errors) {
		String type = Jsons.text(geometry, "type");
		ObjectNode texture = Jsons.object(geometry, "texture");
		ArrayNode boundaries = Jsons.array(geometry, "boundaries");
		if (type == null || texture == null || boundaries == null) {
			return;
		}
		int depth = depth(type);
		if (depth < 0) {
			return;
		}
		List<List<Long>> boundaryShape = ringLengths(boundaries, depth);
		texture.properties().forEach((entry) -> {
			ArrayNode values = Jsons.array(entry.getValue(), "values");
			if (values == null) {
				return;
			}
			List<List<Long>> textureShape = textureRings(values, depth, maxTexture, maxVertex, id, geom, errors);
			compare(boundaryShape, textureShape, id, geom, errors);
		});
	}

	private static List<List<Long>> textureRings(ArrayNode node, int depth, int maxTexture, int maxVertex, String id,
			int geom, List<String> errors) {
		List<List<Long>> shape = new ArrayList<>();
		collectTextures(node, depth, maxTexture, maxVertex, id, geom, errors, shape);
		return shape;
	}

	private static void collectTextures(JsonNode node, int depth, int maxTexture, int maxVertex, String id, int geom,
			List<String> errors, List<List<Long>> shape) {
		if (depth == 0) {
			List<Long> rings = new ArrayList<>();
			if (node.isArray()) {
				for (JsonNode ring : node) {
					rings.add(ringShape(ring, maxTexture, maxVertex, id, geom, errors));
				}
			}
			shape.add(rings);
			return;
		}
		if (node != null && node.isArray()) {
			for (JsonNode child : node) {
				collectTextures(child, depth - 1, maxTexture, maxVertex, id, geom, errors, shape);
			}
		}
	}

	private static long ringShape(JsonNode ring, int maxTexture, int maxVertex, String id, int geom,
			List<String> errors) {
		if (!ring.isArray() || ring.isEmpty()) {
			return -1L;
		}
		JsonNode first = ring.get(0);
		long shape = first.isNull() ? -1L : ring.size() - 1L;
		Long texture = Jsons.longOrNull(first);
		if (ring.size() > 1 && texture != null) {
			if (overflows(texture, maxTexture)) {
				errors.add("/texture/values/ \"" + texture + "\" overflows for texture reference; #" + id
						+ " and geom-#" + geom);
			}
			for (int i = 1; i < ring.size(); i++) {
				vertex(ring.get(i), maxVertex, id, geom, errors);
			}
		}
		return shape;
	}

	private static void vertex(JsonNode value, int maxVertex, String id, int geom, List<String> errors) {
		if (value.isNull()) {
			errors.add("/texture/values/ null found in ring — expected integer index; #" + id + " and geom-#" + geom);
			return;
		}
		Long index = Jsons.longOrNull(value);
		if (index != null && overflows(index, maxVertex)) {
			errors.add("/texture/values/ \"" + index + "\" overflows for texture-vertices (max=" + (maxVertex - 1)
					+ "); #" + id + " and geom-#" + geom);
		}
	}

	/**
	 * Rust compares against a {@code usize}, so a max of 0 wraps and nothing overflows.
	 */
	private static boolean overflows(long index, int max) {
		return max > 0 && index > max - 1L;
	}

	private static void compare(List<List<Long>> boundaries, List<List<Long>> textures, String id, int geom,
			List<String> errors) {
		if (boundaries.equals(textures)) {
			return;
		}
		for (int i = 0; i < boundaries.size(); i++) {
			if (i >= textures.size()) {
				errors.add(structure(id, geom, i));
				continue;
			}
			List<Long> ring = textures.get(i);
			boolean wholeRingNull = !ring.isEmpty() && ring.get(0) == -1L;
			if (!boundaries.get(i).equals(ring) && !wholeRingNull) {
				errors.add(structure(id, geom, i));
			}
		}
	}

	private static List<List<Long>> ringLengths(ArrayNode node, int depth) {
		List<List<Long>> shape = new ArrayList<>();
		collectLengths(node, depth, shape);
		return shape;
	}

	private static void collectLengths(JsonNode node, int depth, List<List<Long>> shape) {
		if (depth == 0) {
			List<Long> rings = new ArrayList<>();
			if (node.isArray()) {
				for (JsonNode ring : node) {
					rings.add(ring.isArray() ? (long) ring.size() : 0L);
				}
			}
			shape.add(rings);
			return;
		}
		if (node != null && node.isArray()) {
			for (JsonNode child : node) {
				collectLengths(child, depth - 1, shape);
			}
		}
	}

	/**
	 * Arrays between the texture {@code values} node and a ring.
	 * <p>
	 * A MultiSurface ring is {@code values / surface / ring}. A Solid adds a shell, and a
	 * MultiSolid adds a solid. Depth 0 is the surface, whose children are the rings.
	 */
	private static int depth(String type) {
		if ("MultiSurface".equals(type) || "CompositeSurface".equals(type)) {
			return 1;
		}
		if ("Solid".equals(type)) {
			return 2;
		}
		if ("MultiSolid".equals(type) || "CompositeSolid".equals(type)) {
			return 3;
		}
		return -1;
	}

	private static String structure(String id, int geom, int surface) {
		return "/texture/values/ not same structure as /boundaries; #" + id + " and geom-#" + geom + " and surface-#"
				+ surface;
	}

	private static int length(ArrayNode array) {
		return (array != null) ? array.size() : 0;
	}

}
