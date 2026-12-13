package org.alexmond.tesseratools.sample;

import org.alexmond.tesseratools.spring.Cjval;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class SampleApplication {

	static final String MINIMAL = """
			{"type":"CityJSON","version":"1.1","transform":{"scale":[0.0,0.0,0.0],"translate":[1.0,1.0,1.0]},"CityObjects":{},"vertices":[]}
			""";

	public static void main(String[] args) {
		SpringApplication.run(SampleApplication.class, args);
	}

	@Bean
	CommandLineRunner check(Cjval cjval) {
		return (args) -> System.out.println(cjval.validate(MINIMAL).isValid());
	}

}
