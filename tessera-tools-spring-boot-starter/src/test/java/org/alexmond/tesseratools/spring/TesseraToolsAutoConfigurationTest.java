package org.alexmond.tesseratools.spring;

import org.alexmond.tesseratools.cjval.CjReport;
import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class TesseraToolsAutoConfigurationTest {

	private static final String MINIMAL = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[0.0,0.0,0.0],"translate":[1.0,1.0,1.0]},"CityObjects":{},"vertices":[]}
			""";

	private static final String DUPLICATE = """
			{"type":"CityJSON","version":"1.1","CityObjects":{"LondonTower":{"type":"Building"}},"vertices":[[0,0,0],[0,0,0]],"transform":{"scale":[0.001,0.001,0.001],"translate":[0.0,0.0,0.0]}}
			""";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(TesseraToolsAutoConfiguration.class));

	@Test
	void createsCjvalThatAcceptsAMinimalFile() {
		this.runner.run((context) -> {
			Cjval cjval = context.getBean(Cjval.class);
			assertThat(cjval.isFailOnWarning()).isFalse();
			CjReport report = cjval.validate(MINIMAL);
			assertThat(report.isValid()).isTrue();
			assertThat(cjval.accepts(report)).isTrue();
		});
	}

	@Test
	void bindsFailOnWarning() {
		this.runner.withPropertyValues("tessera.tools.fail-on-warning=true").run((context) -> {
			Cjval cjval = context.getBean(Cjval.class);
			assertThat(cjval.isFailOnWarning()).isTrue();
			CjReport report = cjval.validate(DUPLICATE);
			assertThat(report.isValid()).isTrue();
			assertThat(report.hasWarnings()).isTrue();
			assertThat(cjval.accepts(report)).isFalse();
		});
	}

	@Test
	void backsOffWhenApplicationDefinesCjval() {
		this.runner.withBean(Cjval.class, () -> new Cjval(true))
			.run((context) -> assertThat(context.getBean(Cjval.class).isFailOnWarning()).isTrue());
	}

	@Test
	void rejectsInvalidJson() {
		this.runner.run((context) -> {
			CjReport report = context.getBean(Cjval.class).validate("{");
			assertThat(report.isValid()).isFalse();
			assertThat(context.getBean(Cjval.class).accepts(report)).isFalse();
		});
	}

}
