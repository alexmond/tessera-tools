package org.alexmond.tesseratools.cli;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Spring Boot executable that runs every check on a Tessera model. The library it calls
 * has no Spring.
 */
@SpringBootApplication
public class TesseraToolsApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(TesseraToolsApplication.class);
		application.setBannerMode(Banner.Mode.OFF);
		application.setLogStartupInfo(false);
		int code;
		try (ConfigurableApplicationContext context = application.run(args)) {
			code = context.getBean(TesseraToolsApplication.class).run(args);
		}
		System.exit(code);
	}

	int run(String[] args) {
		return new ValidateCommand().run(args, System.out, System.err);
	}

}
