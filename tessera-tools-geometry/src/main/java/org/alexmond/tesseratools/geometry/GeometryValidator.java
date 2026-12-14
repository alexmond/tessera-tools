package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks the surface and solid primitives in one CityJSON file.
 * <p>
 * Each error number is the val3dity catalogue number for that failure. This class does
 * not call val3dity. CityJSON rings do not repeat the first vertex, so a ring that is not
 * closed (103) is not an error. Points, lines, and geometry templates are left to the
 * schema check. Attributes are ignored, so an extension rule such as evidence is not
 * checked here. Whether a point is inside a shell comes from an Apache Commons Geometry
 * volume.
 * <p>
 * Not checked yet, and listed by {@link GeometryReport#notChecked()}: a disconnected
 * polygon interior (205), a disconnected solid interior (404), composite solids that
 * overlap or fail to touch (501, 503), and BuildingPart interiors that overlap (601). No
 * Spring.
 */
public final class GeometryValidator {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private GeometryValidator() {
	}

	public static GeometryReport validate(String json) {
		try {
			JsonNode node = MAPPER.readTree(json);
			if (node == null || !node.isObject()) {
				return report(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", "Not a JSON object"));
			}
			return validate(node);
		}
		catch (JacksonException ex) {
			return report(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", ex.getMessage()));
		}
	}

	public static GeometryReport validate(JsonNode city) {
		return validate(city, GeometryTolerances.defaults());
	}

	public static GeometryReport validate(JsonNode city, GeometryTolerances tolerances) {
		if (tolerances == null) {
			throw new IllegalArgumentException("Tolerances are required");
		}
		List<GeometryIssue> issues = new ArrayList<>();
		CityGeometry.check(city, tolerances, issues);
		return new GeometryReport(issues);
	}

	private static GeometryReport report(GeometryIssue issue) {
		List<GeometryIssue> issues = new ArrayList<>();
		issues.add(issue);
		return new GeometryReport(issues);
	}

}
