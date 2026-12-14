package org.alexmond.tesseratools.geojson.cli;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class GeoJsonApplicationTest {

	@Autowired
	private ApplicationContext context;

	@Test
	void contextStarts() {
		assertThat(context).isNotNull();
	}

	@Test
	void helpExitsZero() {
		assertThat(new GeoJsonApplication().run(new String[] { "--help" })).isZero();
	}

}
