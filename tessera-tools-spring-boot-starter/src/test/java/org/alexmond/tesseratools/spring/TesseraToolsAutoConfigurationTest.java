package org.alexmond.tesseratools.spring;

import org.alexmond.tesseratools.Greeter;
import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class TesseraToolsAutoConfigurationTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(TesseraToolsAutoConfiguration.class));

	@Test
	void createsGreeterWithDefaultGreeting() {
		this.runner.run((context) -> assertThat(context.getBean(Greeter.class).greet("x")).isEqualTo("Hello, x!"));
	}

	@Test
	void bindsGreetingProperty() {
		this.runner.withPropertyValues("tessera-tools.greeting=Hi")
			.run((context) -> assertThat(context.getBean(Greeter.class).greet("x")).isEqualTo("Hi, x!"));
	}

	@Test
	void backsOffWhenApplicationDefinesGreeter() {
		this.runner.withBean(Greeter.class, () -> new Greeter("Yo"))
			.run((context) -> assertThat(context.getBean(Greeter.class).greet("x")).isEqualTo("Yo, x!"));
	}

}
