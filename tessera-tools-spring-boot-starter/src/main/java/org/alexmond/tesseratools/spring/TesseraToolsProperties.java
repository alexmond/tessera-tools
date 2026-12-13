package org.alexmond.tesseratools.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code tessera-tools.*} properties.
 */
@ConfigurationProperties(prefix = "tessera-tools")
public class TesseraToolsProperties {

	/**
	 * Greeting used by the auto-configured Greeter.
	 */
	private String greeting = "Hello";

	public String getGreeting() {
		return this.greeting;
	}

	public void setGreeting(String greeting) {
		this.greeting = greeting;
	}

}
