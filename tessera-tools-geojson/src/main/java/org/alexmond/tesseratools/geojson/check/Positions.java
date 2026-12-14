package org.alexmond.tesseratools.geojson.check;

import tools.jackson.databind.JsonNode;

/**
 * Reads a GeoJSON position, which is {@code [longitude, latitude]} plus an optional
 * altitude.
 */
final class Positions {

	private Positions() {
	}

	static boolean isPosition(JsonNode node) {
		return node != null && node.isArray() && node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber();
	}

	static double longitude(JsonNode position) {
		return position.get(0).asDouble();
	}

	static double latitude(JsonNode position) {
		return position.get(1).asDouble();
	}

	static boolean hasAltitude(JsonNode position) {
		return position.size() >= 3 && position.get(2).isNumber();
	}

	static double altitude(JsonNode position) {
		return position.get(2).asDouble();
	}

	static boolean same(JsonNode left, JsonNode right) {
		if (longitude(left) != longitude(right) || latitude(left) != latitude(right)) {
			return false;
		}
		if (!hasAltitude(left) && !hasAltitude(right)) {
			return true;
		}
		return hasAltitude(left) && hasAltitude(right) && altitude(left) == altitude(right);
	}

}
