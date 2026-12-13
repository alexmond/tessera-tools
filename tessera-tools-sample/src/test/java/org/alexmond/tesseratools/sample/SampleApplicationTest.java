package org.alexmond.tesseratools.sample;

import org.alexmond.tesseratools.Greeter;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SampleApplicationTest {

	@Autowired
	Greeter greeter;

	@Test
	void starterWiresGreeter() {
		assertThat(this.greeter.greet("tessera-tools")).isEqualTo("Hello, tessera-tools!");
	}

}
