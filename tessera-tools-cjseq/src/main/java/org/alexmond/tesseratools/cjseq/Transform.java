package org.alexmond.tesseratools.cjseq;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * CityJSON transform. A missing transform is the identity (scale 1, translate 0).
 */
final class Transform {

	final double[] scale;

	final double[] translate;

	private Transform(double[] scale, double[] translate) {
		this.scale = scale;
		this.translate = translate;
	}

	static Transform identity() {
		return new Transform(new double[] { 1.0, 1.0, 1.0 }, new double[] { 0.0, 0.0, 0.0 });
	}

	static Transform read(JsonNode city) {
		JsonNode transform = city.get(Names.TRANSFORM);
		if (transform == null || !transform.isObject()) {
			return identity();
		}
		return new Transform(vector(transform.get(Names.SCALE), 1.0), vector(transform.get(Names.TRANSLATE), 0.0));
	}

	static long correct(long value, int axis, Transform base, Transform correction) {
		if (correction == null) {
			return value;
		}
		if (base.scale[axis] == 0.0) {
			throw new IllegalArgumentException("Transform scale is 0");
		}
		double world = (value * correction.scale[axis]) + correction.translate[axis];
		return Math.round((world - base.translate[axis]) / base.scale[axis]);
	}

	static ObjectNode ensure(ObjectNode city) {
		JsonNode transform = city.get(Names.TRANSFORM);
		if (transform != null && transform.isObject()) {
			return (ObjectNode) transform;
		}
		ObjectNode created = Jsons.object();
		created.set(Names.SCALE, vectorNode(1.0, 1.0, 1.0));
		created.set(Names.TRANSLATE, vectorNode(0.0, 0.0, 0.0));
		city.set(Names.TRANSFORM, created);
		return created;
	}

	private static double[] vector(JsonNode node, double fallback) {
		double[] values = { fallback, fallback, fallback };
		if (node == null || !node.isArray()) {
			return values;
		}
		for (int axis = 0; axis < 3 && axis < node.size(); axis++) {
			if (node.get(axis).isNumber()) {
				values[axis] = node.get(axis).asDouble();
			}
		}
		return values;
	}

	private static ArrayNode vectorNode(double x, double y, double z) {
		ArrayNode array = Jsons.array();
		array.add(x);
		array.add(y);
		array.add(z);
		return array;
	}

}
