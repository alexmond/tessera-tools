package org.alexmond.tesseratools.tessera.cli;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Spring Boot executable for the Tessera format 0.3.0 check. The library it calls has no
 * Spring.
 */
@SpringBootApplication
public class TesseraApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(TesseraApplication.class);
		application.setBannerMode(Banner.Mode.OFF);
		application.setLogStartupInfo(false);
		int code;
		try (ConfigurableApplicationContext context = application.run(args)) {
			code = context.getBean(TesseraApplication.class).run(args);
		}
		System.exit(code);
	}

	int run(String[] args) {
		return new TesseraCommand().run(args, System.out, System.err);
	}

}
