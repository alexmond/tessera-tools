package org.alexmond.tesseratools.cjval.schema;

import java.util.ArrayList;
import java.util.List;

import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.FailFastAssertionException;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.keyword.Keyword;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.keyword.OneOfValidator;
import com.networknt.schema.path.NodePath;

import tools.jackson.databind.JsonNode;

/**
 * {@code oneOf} that first tests each branch with fail-fast on.
 *
 * <p>
 * The stock validator runs every branch to the end and builds an error for each item a
 * branch rejects. A CityJSON geometry is tried against every geometry type, so a large
 * file spends almost all its time building errors it then drops. Here each branch stops
 * at its first error. When exactly one branch matches, the value is valid and nothing is
 * reported, the same as the stock validator. In any other case the stock validator runs
 * again, so the error messages do not change.
 */
final class VerdictFirstOneOf extends OneOfValidator {

	static final Keyword KEYWORD = new Keyword() {

		@Override
		public String getValue() {
			return "oneOf";
		}

		@Override
		public KeywordValidator newValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema,
				SchemaContext schemaContext) {
			return new VerdictFirstOneOf(schemaLocation, schemaNode, parentSchema, schemaContext);
		}

	};

	private final List<Schema> branches;

	private VerdictFirstOneOf(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema,
			SchemaContext schemaContext) {
		super(schemaLocation, schemaNode, parentSchema, schemaContext);
		this.branches = new ArrayList<>(schemaNode.size());
		for (int index = 0; index < schemaNode.size(); index++) {
			this.branches
				.add(schemaContext.newSchema(schemaLocation.append(index), schemaNode.get(index), parentSchema));
		}
	}

	@Override
	public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
			NodePath instanceLocation) {
		if (matches(executionContext, node, rootNode, instanceLocation) == 1) {
			return;
		}
		super.validate(executionContext, node, rootNode, instanceLocation);
	}

	/**
	 * Counts matching branches, stopping at two.
	 */
	private int matches(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
			NodePath instanceLocation) {
		List<Error> saved = executionContext.getErrors();
		boolean failFast = executionContext.isFailFast();
		List<Error> scratch = new ArrayList<>();
		int valid = 0;
		try {
			executionContext.setFailFast(true);
			executionContext.setErrors(scratch);
			for (Schema branch : this.branches) {
				scratch.clear();
				if (passes(branch, executionContext, node, rootNode, instanceLocation, scratch)) {
					valid++;
					if (valid > 1) {
						break;
					}
				}
			}
		}
		finally {
			executionContext.setFailFast(failFast);
			executionContext.setErrors(saved);
		}
		return valid;
	}

	private static boolean passes(Schema branch, ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
			NodePath instanceLocation, List<Error> scratch) {
		try {
			branch.validate(executionContext, node, rootNode, instanceLocation);
		}
		catch (FailFastAssertionException ex) {
			return false;
		}
		return scratch.isEmpty();
	}

}
