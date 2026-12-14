package org.alexmond.tesseratools.geometry;

/**
 * Small CityJSON documents. The objects are plain buildings and surfaces, with no
 * extension attributes.
 */
final class Cities {

	static final String CUBE_VERTICES = "[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]";

	static final String CUBE_SHELL = "[[[0,3,2,1]],[[4,5,6,7]],[[0,1,5,4]],[[3,7,6,2]],[[0,4,7,3]],[[1,2,6,5]]]";

	static final String REVERSED_SHELL = "[[[0,1,2,3]],[[4,7,6,5]],[[0,4,5,1]],[[3,2,6,7]],[[0,3,7,4]],[[1,5,6,2]]]";

	private Cities() {
	}

	static String city(String objects, String vertices) {
		return city(objects, vertices, null);
	}

	static String city(String objects, String vertices, String transform) {
		String scale = (transform != null) ? ",\"transform\":" + transform : "";
		return "{\"type\":\"CityJSON\",\"version\":\"2.0\"" + scale + ",\"CityObjects\":{" + objects
				+ "},\"vertices\":[" + vertices + "]}";
	}

	static String geometry(String id, String type, String boundaries) {
		return "\"" + id + "\":{\"type\":\"Building\",\"geometry\":[{\"type\":\"" + type + "\",\"boundaries\":"
				+ boundaries + "}]}";
	}

	static String solid(String shell) {
		return city(geometry("b", "Solid", "[" + shell + "]"), CUBE_VERTICES);
	}

	static GeometryReport check(String json) {
		return GeometryValidator.validate(json);
	}

}
