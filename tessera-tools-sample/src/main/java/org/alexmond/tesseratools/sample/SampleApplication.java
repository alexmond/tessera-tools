package org.alexmond.tesseratools.sample;

import org.alexmond.tesseratools.Greeter;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class SampleApplication {

	public static void main(String[] args) {
		SpringApplication.run(SampleApplication.class, args);
	}

	@Bean
	CommandLineRunner hello(Greeter greeter) {
		return (args) -> System.out.println(greeter.greet("tessera-tools"));
	}

}
