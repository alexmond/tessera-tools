package org.alexmond.tesseratools.geometry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.alexmond.tesseratools.common.Check;
import org.alexmond.tesseratools.common.CheckReportLlm;
import org.alexmond.tesseratools.common.CheckResult;
import org.alexmond.tesseratools.common.Finding;

/**
 * The surface and solid check, as one step in a {@code CheckSequence}. No Spring.
 */
public final class GeometryChecks {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	/**
	 * Listed in {@code not_checked} when the closure profile ran.
	 */
	public static final String CLOSURE_ONLY = "profile closure: only 301, 302, 303, 305, 307 and 405 on solids";

	private GeometryChecks() {
	}

	private static GeometryReport closureReport(String text) {
		try {
			JsonNode node = MAPPER.readTree(text);
			return GeometryValidator.closure(node);
		}
		catch (JacksonException ex) {
			return new GeometryReport(List.of(GeometryIssue.of(GeometryCode.INVALID_INPUT, "", ex.getMessage())));
		}
	}

	/**
	 * Checks surfaces and solids with the default tolerances.
	 * @return the check
	 */
	/**
	 * Plain names for the geometry codes, from the val3dity catalogue names: {@code 405}
	 * is {@code wrong orientation shell}.
	 * @return the labels for the {@code geometry} validator
	 */
	public static CheckReportLlm.Labels labels() {
		Map<String, String> names = new LinkedHashMap<>();
		for (GeometryCode code : GeometryCode.values()) {
			names.put(Integer.toString(code.getNumber()), code.name().toLowerCase(Locale.ROOT).replace('_', ' '));
		}
		return CheckReportLlm.Labels.of("geometry", names);
	}

	public static Check file() {
		return new GeometryFile();
	}

	/**
	 * The closure profile only: see {@link GeometryValidator#closure}. Named
	 * {@code geometry}, like the full check; {@code not_checked} says which profile ran.
	 * @return the check
	 */
	public static Check closure() {
		return new GeometryFile(true);
	}

	private static final class GeometryFile implements Check {

		private final boolean closure;

		GeometryFile() {
			this(false);
		}

		GeometryFile(boolean closure) {
			this.closure = closure;
		}

		@Override
		public String name() {
			return "geometry";
		}

		@Override
		public CheckResult check(String text) {
			GeometryReport report = this.closure ? closureReport(text) : GeometryValidator.validate(text);
			List<Finding> findings = new ArrayList<>();
			for (GeometryIssue issue : report.getIssues()) {
				findings.add(Finding.error(Integer.toString(issue.getCode().getNumber()), issue.getObjectId(),
						issue.getMessage()));
			}
			List<String> skipped = new ArrayList<>();
			if (this.closure) {
				skipped.add(CLOSURE_ONLY);
			}
			else {
				for (int code : report.notChecked()) {
					skipped.add(Integer.toString(code));
				}
			}
			return CheckResult.of("geometry", findings, skipped);
		}

	}

}
