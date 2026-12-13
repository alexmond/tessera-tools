package org.alexmond.tesseratools.sample;

import org.alexmond.tesseratools.spring.Cjval;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SampleApplicationTest {

	@Autowired
	Cjval cjval;

	@Test
	void starterWiresCjval() {
		assertThat(this.cjval.validate(SampleApplication.MINIMAL).isValid()).isTrue();
		assertThat(this.cjval.accepts(this.cjval.validate(SampleApplication.MINIMAL))).isTrue();
	}

}
