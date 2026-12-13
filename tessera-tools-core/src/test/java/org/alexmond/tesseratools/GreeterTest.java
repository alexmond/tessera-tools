package org.alexmond.tesseratools;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class GreeterTest {

	@Test
	void greetsByName() {
		assertThat(new Greeter("Hello").greet("tessera-tools")).isEqualTo("Hello, tessera-tools!");
	}

	@Test
	void rejectsNullGreeting() {
		assertThatNullPointerException().isThrownBy(() -> new Greeter(null));
	}

}
