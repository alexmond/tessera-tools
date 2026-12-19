package org.alexmond.tesseratools.cjval;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An extension whose schema points at another file cannot be checked: the run stops with
 * {@link ExtensionRefException}, naming the extension and the reference as written, and
 * nothing is fetched.
 */
class ExtensionRefTest {

	private static final String CITY = "f040/b2-refrel-ok.city.json";

	private static final String EVIDENCE = "f040/tessera-evidence.ext.json";

	@TempDir
	Path directory;

	@Test
	void aRelativeRefToAnotherExtensionStopsTheRun() {
		CjValidator validator = validator(Cases.text("f040/tessera-theatre-refrel.ext.json"));
		assertThatThrownBy(validator::validate).isInstanceOf(ExtensionRefException.class)
			.hasMessageContaining("tessera-theatre")
			.hasMessageContaining("tessera-evidence.ext.json#/$defs/assessment_facet")
			.satisfies((ex) -> {
				ExtensionRefException ref = (ExtensionRefException) ex;
				assertThat(ref.getExtension()).isEqualTo("tessera-theatre");
				assertThat(ref.getRef()).isEqualTo("tessera-evidence.ext.json#/$defs/assessment_facet");
			});
	}

	@Test
	void anAbsoluteRefStopsTheRunAndIsNeverFetched() throws IOException {
		AtomicInteger hits = new AtomicInteger();
		HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", (exchange) -> {
			hits.incrementAndGet();
			byte[] body = "{\"$defs\":{\"assessment_facet\":{}}}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		try {
			String ref = "http://127.0.0.1:" + server.getAddress().getPort()
					+ "/tessera-evidence.ext.json#/$defs/assessment_facet";
			CjValidator validator = validator(withRef(ref));
			assertThatThrownBy(validator::validate).isInstanceOf(ExtensionRefException.class)
				.hasMessageContaining("tessera-theatre")
				.hasMessageContaining(ref);
		}
		finally {
			server.stop(0);
		}
		assertThat(hits).as("requests to the referenced address").hasValue(0);
	}

	@Test
	void theAbsoluteRefOfTheCasesStopsTheRun() {
		CjValidator validator = validator(Cases.text("f040/tessera-theatre-refabs.ext.json"));
		assertThatThrownBy(validator::validate).isInstanceOf(ExtensionRefException.class)
			.hasMessageContaining(
					"https://formats.example.invalid/tessera-evidence/0.1.0/tessera-evidence.ext.json#/$defs/assessment_facet");
	}

	@Test
	void aFileRefToAnExistingFileStopsTheRun() throws IOException {
		Path evidence = this.directory.resolve("tessera-evidence.ext.json");
		Files.writeString(evidence, Cases.text(EVIDENCE));
		String ref = evidence.toUri() + "#/$defs/assessment_facet";
		CjValidator validator = validator(withRef(ref));
		assertThatThrownBy(validator::validate).isInstanceOf(ExtensionRefException.class).hasMessageContaining(ref);
	}

	@Test
	void aRefIntoTheCityJsonSchemasStillWorks() {
		refIntoCityJson("geomprimitives.schema.json#/Solid");
		refIntoCityJson("https://www.cityjson.org/schemas/2.0.2/geomprimitives.schema.json#/Solid");
		refIntoCityJson("https://www.cityjson.org/schemas/2.0.0/geomprimitives.schema.json#/Solid");
	}

	private static void refIntoCityJson(String ref) {
		ObjectNode extension = Cases.json("f040/tessera-theatre.ext.json");
		((ObjectNode) extension.at("/extraAttributes/Building/+theatre/properties")).putObject("solid")
			.put("$ref", ref);
		CjValidator validator = CjValidator.fromString(Cases.text("f040/b1-two-ext.city.json"));
		validator.addExtension(Cases.text(EVIDENCE));
		validator.addExtension(Cases.write(extension));
		Cases.valid(validator.validate(), "extensions");
	}

	private static CjValidator validator(String theatre) {
		CjValidator validator = CjValidator.fromString(Cases.text(CITY));
		validator.addExtension(Cases.text(EVIDENCE));
		validator.addExtension(theatre);
		return validator;
	}

	private static String withRef(String ref) {
		return Cases.text("f040/tessera-theatre-refrel.ext.json")
			.replace("\"tessera-evidence.ext.json#/$defs/assessment_facet\"", "\"" + ref + "\"");
	}

}
