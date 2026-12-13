package org.alexmond.tesseratools;

import java.util.Objects;

/**
 * Spring-free example class. Replace with the real engine of the new project.
 */
public class Greeter {

	private final String greeting;

	public Greeter(String greeting) {
		this.greeting = Objects.requireNonNull(greeting, "greeting");
	}

	public String greet(String name) {
		return this.greeting + ", " + name + "!";
	}

}
