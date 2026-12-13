package org.alexmond.tesseratools.spring;

import org.alexmond.tesseratools.Greeter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configures a {@link Greeter} unless the application defines its own.
 */
@AutoConfiguration
@EnableConfigurationProperties(TesseraToolsProperties.class)
public class TesseraToolsAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean
	public Greeter greeter(TesseraToolsProperties properties) {
		return new Greeter(properties.getGreeting());
	}

}
