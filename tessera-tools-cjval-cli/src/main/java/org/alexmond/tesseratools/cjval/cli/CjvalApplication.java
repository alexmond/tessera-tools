package org.alexmond.tesseratools.cjval.cli;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Spring Boot executable for the CityJSON validator. The library it calls has no Spring.
 */
@SpringBootApplication
public class CjvalApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(CjvalApplication.class);
		application.setBannerMode(Banner.Mode.OFF);
		application.setLogStartupInfo(false);
		int code;
		try (ConfigurableApplicationContext context = application.run(args)) {
			code = context.getBean(CjvalApplication.class).run(args);
		}
		System.exit(code);
	}

	int run(String[] args) {
		return new CjvalCommand().run(args, System.out, System.err);
	}

}
